package com.exequt.application;

import com.exequt.domain.exception.OrderNotFoundException;
import com.exequt.domain.exception.PaymentAttemptNotFoundException;
import com.exequt.domain.model.*;
import com.exequt.domain.statemachine.OrderEvent;
import com.exequt.domain.statemachine.OrderStateMachine;
import com.exequt.infrastructure.repository.OrderRepository;
import com.exequt.infrastructure.repository.PaymentAttemptRepository;
import com.exequt.infrastructure.repository.ProcessedWebhookEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
     * Uses a pessimistic write-lock on the order row so that concurrent calls
     * for the same order are serialised. The state machine rejects the event
     * if the order is not in CREATED or PAYMENT_FAILED (i.e. already in flight
     * or already paid).
     */
    @Transactional
    public PaymentAttempt startPayment(UUID orderId) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new OrderNotFoundException(orderId));

        stateMachine.transition(order, OrderEvent.PAYMENT_STARTED);

        PaymentAttempt attempt = new PaymentAttempt(
                UUID.randomUUID(),
                orderId,
                UUID.randomUUID().toString()
        );

        paymentAttemptRepository.save(attempt);
        orderRepository.save(order);
        return attempt;
    }

    /**
     * Processes an incoming webhook from the payment provider.
     * <p>
     * Idempotency strategy:
     * 1. Acquire a pessimistic lock on the order row — serialises concurrent
     *    webhooks that target the same order.
     * 2. Check the {@code ProcessedWebhookEvent} table for the provider's
     *    eventId. If it already exists, return silently (safe replay).
     * 3. Apply the state-machine transition and persist the event record
     *    atomically within the same transaction.
     * 4. The unique constraint on {@code providerEventId} acts as a final
     *    DB-level safety net.
     */
    @Transactional
    public void handleWebhook(String eventId, UUID paymentAttemptId, String status) {
        PaymentAttempt attempt = paymentAttemptRepository.findById(paymentAttemptId)
                .orElseThrow(() -> new PaymentAttemptNotFoundException(paymentAttemptId));

        Order order = orderRepository.findByIdForUpdate(attempt.getOrderId())
                .orElseThrow(() -> new OrderNotFoundException(attempt.getOrderId()));

        if (webhookEventRepository.existsByProviderEventId(eventId)) {
            return;
        }

        OrderEvent event = mapToOrderEvent(status);
        PaymentAttemptStatus attemptStatus = mapToAttemptStatus(status);

        attempt.setStatus(attemptStatus);
        stateMachine.transition(order, event);

        webhookEventRepository.save(
                new ProcessedWebhookEvent(eventId, paymentAttemptId, status));
        paymentAttemptRepository.save(attempt);
        orderRepository.save(order);
    }

    @Transactional(readOnly = true)
    public Order getOrder(UUID orderId) {
        return orderRepository.findById(orderId)
                .orElseThrow(() -> new OrderNotFoundException(orderId));
    }

    private OrderEvent mapToOrderEvent(String status) {
        return switch (status) {
            case "CONFIRMED" -> OrderEvent.PAYMENT_CONFIRMED;
            case "FAILED" -> OrderEvent.PAYMENT_FAILED;
            default -> throw new IllegalArgumentException("Unknown payment status: " + status);
        };
    }

    private PaymentAttemptStatus mapToAttemptStatus(String status) {
        return switch (status) {
            case "CONFIRMED" -> PaymentAttemptStatus.CONFIRMED;
            case "FAILED" -> PaymentAttemptStatus.FAILED;
            default -> throw new IllegalArgumentException("Unknown payment status: " + status);
        };
    }
}
