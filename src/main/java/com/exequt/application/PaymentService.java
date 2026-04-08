package com.exequt.application;

import com.exequt.domain.exception.OrderNotFoundException;
import com.exequt.domain.exception.PaymentAttemptNotFoundException;
import com.exequt.domain.model.*;
import com.exequt.domain.statemachine.OrderStateMachine;
import com.exequt.infrastructure.repository.OrderRepository;
import com.exequt.infrastructure.repository.PaymentAttemptRepository;
import com.exequt.infrastructure.repository.ProcessedWebhookEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
public class PaymentService {

    private final OrderRepository orderRepository;
    private final PaymentAttemptRepository paymentAttemptRepository;
    private final ProcessedWebhookEventRepository webhookEventRepository;
    private final OrderStateMachine stateMachine;

    public PaymentService(OrderRepository orderRepository,
                          PaymentAttemptRepository paymentAttemptRepository,
                          ProcessedWebhookEventRepository webhookEventRepository,
                          OrderStateMachine stateMachine) {
        this.orderRepository = orderRepository;
        this.paymentAttemptRepository = paymentAttemptRepository;
        this.webhookEventRepository = webhookEventRepository;
        this.stateMachine = stateMachine;
    }

    /**
     * Initiates a new payment attempt for the given order.
     * <p>
     * Safety strategy (belt-and-suspenders):
     * <ol>
     *   <li>Pessimistic write-lock on the order row serialises concurrent calls.</li>
     *   <li>Explicit guard rejects if an INITIATED attempt already exists.</li>
     *   <li>State machine rejects if the order is not in CREATED / PAYMENT_FAILED.</li>
     *   <li>Client-supplied idempotency key enables safe retries — if the same key
     *       is sent again the original attempt is returned instead of creating a duplicate.</li>
     * </ol>
     *
     * @param orderId        the order to pay for
     * @param idempotencyKey optional client-supplied key; {@code null} triggers a server-generated one
     */
    @Transactional
    public PaymentAttempt startPayment(UUID orderId, String idempotencyKey) {
        String effectiveKey = idempotencyKey != null ? idempotencyKey : UUID.randomUUID().toString();

        Optional<PaymentAttempt> existing = paymentAttemptRepository.findByIdempotencyKey(effectiveKey);
        if (existing.isPresent()) {
            return existing.get();
        }

        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new OrderNotFoundException(orderId));

        if (paymentAttemptRepository.existsByOrderIdAndStatus(orderId, PaymentAttemptStatus.INITIATED)) {
            throw new IllegalStateException("Active payment already exists for order " + orderId);
        }

        order.startPayment(stateMachine);

        PaymentAttempt attempt = new PaymentAttempt(UUID.randomUUID(), orderId, effectiveKey);

        paymentAttemptRepository.save(attempt);
        orderRepository.save(order);
        return attempt;
    }

    /**
     * Processes an incoming webhook from the payment provider.
     * <p>
     * Idempotency / staleness strategy:
     * <ol>
     *   <li>Reject webhooks for already-resolved attempts (status != INITIATED).
     *       This prevents a late webhook from attempt-1 from corrupting the order
     *       after attempt-2 has taken over.</li>
     *   <li>Pessimistic lock on the order row serialises concurrent webhooks.</li>
     *   <li>EventId lookup in {@code ProcessedWebhookEvent} catches exact-duplicate replays.</li>
     *   <li>Unique DB constraint on {@code providerEventId} is the final safety net.</li>
     * </ol>
     */
    @Transactional
    public void handleWebhook(String eventId, UUID paymentAttemptId, String status) {
        PaymentAttempt attempt = paymentAttemptRepository.findById(paymentAttemptId)
                .orElseThrow(() -> new PaymentAttemptNotFoundException(paymentAttemptId));

        if (attempt.getStatus() != PaymentAttemptStatus.INITIATED) {
            return;
        }

        Order order = orderRepository.findByIdForUpdate(attempt.getOrderId())
                .orElseThrow(() -> new OrderNotFoundException(attempt.getOrderId()));

        if (webhookEventRepository.existsByProviderEventId(eventId)) {
            return;
        }

        PaymentAttemptStatus attemptStatus = mapToAttemptStatus(status);
        attempt.setStatus(attemptStatus);

        switch (status) {
            case "CONFIRMED" -> order.confirmPayment(stateMachine);
            case "FAILED" -> order.failPayment(stateMachine);
            default -> throw new IllegalArgumentException("Unknown payment status: " + status);
        }

        webhookEventRepository.save(new ProcessedWebhookEvent(eventId, paymentAttemptId, status));
        paymentAttemptRepository.save(attempt);
        orderRepository.save(order);
    }

    @Transactional(readOnly = true)
    public Order getOrder(UUID orderId) {
        return orderRepository.findById(orderId)
                .orElseThrow(() -> new OrderNotFoundException(orderId));
    }

    private PaymentAttemptStatus mapToAttemptStatus(String status) {
        return switch (status) {
            case "CONFIRMED" -> PaymentAttemptStatus.CONFIRMED;
            case "FAILED" -> PaymentAttemptStatus.FAILED;
            default -> throw new IllegalArgumentException("Unknown payment status: " + status);
        };
    }
}
