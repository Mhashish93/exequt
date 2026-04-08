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

    // --- Valid transitions (table-driven) ---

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
    void shouldPerformValidTransition(OrderStatus from, OrderEvent event, OrderStatus expected) {
        Order order = orderInState(from);

        OrderStatus result = stateMachine.transition(order, event);

        assertEquals(expected, result);
        assertEquals(expected, order.getStatus());
    }

    // --- Invalid transitions (terminal states + disallowed events) ---

    static Stream<Arguments> invalidTransitions() {
        return Stream.of(
                // PAID is terminal — nothing should be allowed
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

                // PENDING_PAYMENT cannot start another payment
                Arguments.of(OrderStatus.PENDING_PAYMENT, OrderEvent.PAYMENT_STARTED),
                Arguments.of(OrderStatus.PENDING_PAYMENT, OrderEvent.CANCEL)
        );
    }

    @ParameterizedTest(name = "{0} + {1} -> REJECTED")
    @MethodSource("invalidTransitions")
    void shouldRejectInvalidTransition(OrderStatus from, OrderEvent event) {
        Order order = orderInState(from);

        assertThrows(IllegalStateTransitionException.class,
                () -> stateMachine.transition(order, event));
        assertEquals(from, order.getStatus(), "state must remain unchanged after a rejected transition");
    }

    // --- resolve / canTransition helpers ---

    @Test
    void resolveShouldReturnTargetWithoutMutatingOrder() {
        OrderStatus target = stateMachine.resolve(OrderStatus.CREATED, OrderEvent.PAYMENT_STARTED);
        assertEquals(OrderStatus.PENDING_PAYMENT, target);
    }

    @Test
    void canTransitionShouldReturnTrueForValidEvent() {
        assertTrue(stateMachine.canTransition(OrderStatus.CREATED, OrderEvent.PAYMENT_STARTED));
    }

    @Test
    void canTransitionShouldReturnFalseForInvalidEvent() {
        assertFalse(stateMachine.canTransition(OrderStatus.PAID, OrderEvent.PAYMENT_STARTED));
    }

    private static Order orderInState(OrderStatus status) {
        Order order = new Order(UUID.randomUUID(), UUID.randomUUID(), OrderStatus.CREATED, BigDecimal.TEN);
        if (status != OrderStatus.CREATED) {
            order.setStatus(status);
        }
        return order;
    }
}
