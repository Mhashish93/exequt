# ExeQut — Cart Checkout + Mock Payment System

A single Spring Boot service implementing cart management, order checkout, and payment processing with an emphasis on **state correctness**, **idempotent webhook handling**, and **preventing double charges**.

---

## Quick Start

**Prerequisites:** Java 17+, Maven 3.9+

```bash
mvn spring-boot:run
```

The service starts on `http://localhost:8080`. An H2 console is available at `http://localhost:8080/h2-console` (JDBC URL: `jdbc:h2:mem:exequt`, username `sa`, no password).

### Running tests

```bash
mvn test
```

---

## Architecture

```
com.exequt
├── domain            # Pure business logic — no Spring dependency in model/exceptions
│   ├── model         # Entities, enums, value objects (Cart, Order, PaymentAttempt …)
│   ├── statemachine  # OrderStateMachine — table-driven, single source of truth
│   └── exception     # Domain exceptions (CartLocked, IllegalStateTransition …)
├── application       # Use-case orchestration (CartService, CheckoutService, PaymentService)
├── api
│   ├── controller    # REST endpoints + mock provider controller
│   ├── dto           # Request/response records
│   └── exception     # GlobalExceptionHandler
└── infrastructure
    ├── repository    # Spring Data JPA repositories
    └── mock          # MockPaymentProvider (RestTemplate callback)
```

Layers follow a hexagonal intent: **domain** has zero framework imports (aside from JPA annotations); **application** services hold transaction boundaries; **api** maps HTTP ↔ domain; **infrastructure** contains adapters.

---

## Order State Machine

```
             ┌──────────────────────────────────────────────────┐
             │                                                  │
[checkout]──►│ CREATED ──paymentStart──► PENDING_PAYMENT        │
             │   │                       │            │         │
             │   │cancel             confirmed     failed       │
             │   ▼                       │            │         │
             │ CANCELLED ◄──cancel──PAYMENT_FAILED◄───┘         │
             │                       │                          │
             │                  paymentStart (retry)            │
             │                       │                          │
             │               PENDING_PAYMENT ──confirmed──► PAID│
             └──────────────────────────────────────────────────┘
```

- **PAID** and **CANCELLED** are terminal — no outgoing transitions.
- Every transition goes through `OrderStateMachine.transition()`, which rejects invalid events with `IllegalStateTransitionException` (mapped to HTTP 409).

---

## Key Design Decisions

### 1. Pessimistic Locking on Order

`payment/start` and the webhook handler both acquire a `SELECT … FOR UPDATE` lock on the Order row. This serialises concurrent requests targeting the same order, making it impossible for two threads to start duplicate payments or process the same webhook simultaneously.

The `@Version` field on Order provides an additional optimistic-lock safety net.

### 2. Idempotent Webhook Processing

Each webhook carries a stable `eventId` from the provider. On receipt:

1. Lock the Order row (serialises concurrent calls).
2. Check the `processed_webhook_events` table for the `eventId`.
3. If already present → return 200 immediately (safe replay).
4. Otherwise, transition the order + persist the event **atomically** in one transaction.
5. A **unique constraint** on `provider_event_id` acts as the final DB-level safety net.

### 3. Payment Attempts as an Audit Trail

Each call to `payment/start` creates a new `PaymentAttempt` row. After a failure, a retry creates a **separate** attempt rather than reusing the old one. This gives a complete history and supports future features like partial payments or refund tracking.

### 4. Cart Lock on Checkout

`checkout` acquires a pessimistic lock on the Cart row, sets `locked = true`, and snapshots the items into the Order's line items. A locked cart rejects further modifications, preventing item changes after an order is created.

---

## Assumptions

- **Single instance** — no distributed locking or event bus needed; DB-level locking is sufficient.
- **H2 in-memory** — swap to PostgreSQL by changing `spring.datasource.*`; the domain and locking strategy remain identical.
- **No real PCI / payment provider** — the mock provider lives inside the same service and posts back to `/payments/webhook` over localhost.
- **No authentication** — endpoints are unprotected. In production, the webhook endpoint would verify a signature header.

---

## API Reference

### Cart

| Method | Path | Description |
|--------|------|-------------|
| POST | `/carts` | Create a new cart |
| POST | `/carts/{cartId}/items` | Add an item to the cart |
| POST | `/carts/{cartId}/checkout` | Lock cart and create an order |

### Payment

| Method | Path | Description |
|--------|------|-------------|
| POST | `/orders/{orderId}/payment/start` | Initiate a payment attempt |
| POST | `/payments/webhook` | Receive payment result from provider |
| GET | `/orders/{orderId}` | Retrieve order details |

### Mock Provider (dev-only)

| Method | Path | Description |
|--------|------|-------------|
| POST | `/internal/mock/payments/{attemptId}/confirm` | Simulate CONFIRMED webhook |
| POST | `/internal/mock/payments/{attemptId}/fail` | Simulate FAILED webhook |

---

## cURL Examples

### Happy Path

```bash
# 1. Create cart
CART=$(curl -s -X POST http://localhost:8080/carts | jq -r '.id')

# 2. Add item
curl -s -X POST "http://localhost:8080/carts/$CART/items" \
  -H 'Content-Type: application/json' \
  -d '{"productId":"PROD-001","quantity":2,"price":49.99}'

# 3. Checkout
ORDER=$(curl -s -X POST "http://localhost:8080/carts/$CART/checkout" | jq -r '.id')

# 4. Start payment
ATTEMPT=$(curl -s -X POST "http://localhost:8080/orders/$ORDER/payment/start" | jq -r '.paymentAttemptId')

# 5. Mock provider confirms payment
curl -s -X POST "http://localhost:8080/internal/mock/payments/$ATTEMPT/confirm"

# 6. Verify order is PAID
curl -s "http://localhost:8080/orders/$ORDER" | jq '.status'
# → "PAID"
```

### Payment Failure + Retry

```bash
# … (after step 4 above)
curl -s -X POST "http://localhost:8080/internal/mock/payments/$ATTEMPT/fail"
curl -s "http://localhost:8080/orders/$ORDER" | jq '.status'
# → "PAYMENT_FAILED"

ATTEMPT2=$(curl -s -X POST "http://localhost:8080/orders/$ORDER/payment/start" | jq -r '.paymentAttemptId')
curl -s -X POST "http://localhost:8080/internal/mock/payments/$ATTEMPT2/confirm"
curl -s "http://localhost:8080/orders/$ORDER" | jq '.status'
# → "PAID"
```

### Duplicate Webhook (manual)

```bash
# Send the same webhook payload twice
EVENT_ID=$(uuidgen)
BODY="{\"eventId\":\"$EVENT_ID\",\"paymentAttemptId\":\"$ATTEMPT\",\"status\":\"CONFIRMED\"}"

curl -s -X POST http://localhost:8080/payments/webhook -H 'Content-Type: application/json' -d "$BODY"
curl -s -X POST http://localhost:8080/payments/webhook -H 'Content-Type: application/json' -d "$BODY"
# Both return 200; order state remains PAID, no duplicate processing
```

---

## Trade-offs & Future Improvements

| Area | Current | Production Improvement |
|------|---------|----------------------|
| Database | H2 in-memory | PostgreSQL with partial unique indexes |
| Concurrency | Pessimistic row lock | Consider advisory locks or outbox pattern at scale |
| Webhook security | No verification | HMAC signature header validation |
| Mock provider | In-process REST call | External mock service or test-container |
| Observability | Logging only | Structured logging, metrics, distributed tracing |
| Refunds | Not implemented | Add REFUND_REQUESTED / REFUNDED states to state machine |
| Partial payments | Not implemented | Model as multiple PaymentAttempts with amounts |
