package com.exequt.domain.statemachine;

import com.exequt.domain.exception.IllegalStateTransitionException;
import com.exequt.domain.model.Order;
import com.exequt.domain.model.OrderStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class OrderStateMachineTest {

    private OrderStateMachine stateMachine;

    @BeforeEach
    void setUp() {
        stateMachine = new OrderStateMachine();
    }

    // ── Valid transitions via Order's rich domain methods ──

    @Test
    void startPayment_fromCreated() {
        Order order = orderInState(OrderStatus.CREATED);
        order.startPayment(stateMachine);
        assertEquals(OrderStatus.PENDING_PAYMENT, order.getStatus());
    }

    @Test
    void confirmPayment_fromPendingPayment() {
        Order order = orderInState(OrderStatus.PENDING_PAYMENT);
        order.confirmPayment(stateMachine);
        assertEquals(OrderStatus.PAID, order.getStatus());
    }

    @Test
    void failPayment_fromPendingPayment() {
        Order order = orderInState(OrderStatus.PENDING_PAYMENT);
        order.failPayment(stateMachine);
        assertEquals(OrderStatus.PAYMENT_FAILED, order.getStatus());
    }

    @Test
    void startPayment_retryAfterFailure() {
        Order order = orderInState(OrderStatus.PAYMENT_FAILED);
        order.startPayment(stateMachine);
        assertEquals(OrderStatus.PENDING_PAYMENT, order.getStatus());
    }

    @Test
    void cancel_fromCreated() {
        Order order = orderInState(OrderStatus.CREATED);
        order.cancel(stateMachine);
        assertEquals(OrderStatus.CANCELLED, order.getStatus());
    }

    @Test
    void cancel_fromPaymentFailed() {
        Order order = orderInState(OrderStatus.PAYMENT_FAILED);
        order.cancel(stateMachine);
        assertEquals(OrderStatus.CANCELLED, order.getStatus());
    }

    // ── Valid transitions via resolve (table-driven) ──

    static Stream<Arguments> validTransitions() {
        return Stream.of(
                Arguments.of(OrderStatus.CREATED, OrderEvent.PAYMENT_STARTED, OrderStatus.PENDING_PAYMENT),
                Arguments.of(OrderStatus.CREATED, OrderEvent.CANCEL, OrderStatus.CANCELLED),
                Arguments.of(OrderStatus.PENDING_PAYMENT, OrderEvent.PAYMENT_CONFIRMED, OrderStatus.PAID),
                Arguments.of(OrderStatus.PENDING_PAYMENT, OrderEvent.PAYMENT_FAILED, OrderStatus.PAYMENT_FAILED),
                Arguments.of(OrderStatus.PAYMENT_FAILED, OrderEvent.PAYMENT_STARTED, OrderStatus.PENDING_PAYMENT),
                Arguments.of(OrderStatus.PAYMENT_FAILED, OrderEvent.CANCEL, OrderStatus.CANCELLED)
        );
    }

    @ParameterizedTest(name = "{0} + {1} -> {2}")
    @MethodSource("validTransitions")
    void resolve_shouldReturnExpectedTarget(OrderStatus from, OrderEvent event, OrderStatus expected) {
        assertEquals(expected, stateMachine.resolve(from, event));
    }

    // ── Invalid transitions (terminal states + disallowed events) ──

    static Stream<Arguments> invalidTransitions() {
        return Stream.of(
                // PAID is terminal
                Arguments.of(OrderStatus.PAID, OrderEvent.PAYMENT_STARTED),
                Arguments.of(OrderStatus.PAID, OrderEvent.PAYMENT_CONFIRMED),
                Arguments.of(OrderStatus.PAID, OrderEvent.PAYMENT_FAILED),
                Arguments.of(OrderStatus.PAID, OrderEvent.CANCEL),

                // CANCELLED is terminal
                Arguments.of(OrderStatus.CANCELLED, OrderEvent.PAYMENT_STARTED),
                Arguments.of(OrderStatus.CANCELLED, OrderEvent.CANCEL),

                // CREATED cannot receive payment results
                Arguments.of(OrderStatus.CREATED, OrderEvent.PAYMENT_CONFIRMED),
                Arguments.of(OrderStatus.CREATED, OrderEvent.PAYMENT_FAILED),

                // PENDING_PAYMENT cannot start another payment or cancel
                Arguments.of(OrderStatus.PENDING_PAYMENT, OrderEvent.PAYMENT_STARTED),
                Arguments.of(OrderStatus.PENDING_PAYMENT, OrderEvent.CANCEL)
        );
    }

    @ParameterizedTest(name = "{0} + {1} -> REJECTED")
    @MethodSource("invalidTransitions")
    void resolve_shouldRejectInvalidTransition(OrderStatus from, OrderEvent event) {
        assertThrows(IllegalStateTransitionException.class,
                () -> stateMachine.resolve(from, event));
    }

    @ParameterizedTest(name = "{0} + {1} -> REJECTED (via Order)")
    @MethodSource("invalidTransitions")
    void order_shouldRejectInvalidTransitionAndPreserveState(OrderStatus from, OrderEvent event) {
        Order order = orderInState(from);

        assertThrows(IllegalStateTransitionException.class,
                () -> applyEvent(order, event));
        assertEquals(from, order.getStatus(), "state must remain unchanged after a rejected transition");
    }

    // ── canTransition helper ──

    @Test
    void canTransition_shouldReturnTrueForValidEvent() {
        assertTrue(stateMachine.canTransition(OrderStatus.CREATED, OrderEvent.PAYMENT_STARTED));
    }

    @Test
    void canTransition_shouldReturnFalseForInvalidEvent() {
        assertFalse(stateMachine.canTransition(OrderStatus.PAID, OrderEvent.PAYMENT_STARTED));
    }

    // ── helpers ──

    private static Order orderInState(OrderStatus status) {
        Order order = new Order(UUID.randomUUID(), UUID.randomUUID(), OrderStatus.CREATED, BigDecimal.TEN);
        if (status != OrderStatus.CREATED) {
            // bootstrap to the desired state via valid transitions
            OrderStateMachine sm = new OrderStateMachine();
            switch (status) {
                case PENDING_PAYMENT -> order.startPayment(sm);
                case PAYMENT_FAILED -> { order.startPayment(sm); order.failPayment(sm); }
                case PAID -> { order.startPayment(sm); order.confirmPayment(sm); }
                case CANCELLED -> order.cancel(sm);
                default -> throw new IllegalArgumentException("Unsupported test state: " + status);
            }
        }
        return order;
    }

    private void applyEvent(Order order, OrderEvent event) {
        switch (event) {
            case PAYMENT_STARTED -> order.startPayment(stateMachine);
            case PAYMENT_CONFIRMED -> order.confirmPayment(stateMachine);
            case PAYMENT_FAILED -> order.failPayment(stateMachine);
            case CANCEL -> order.cancel(stateMachine);
        }
    }
}
