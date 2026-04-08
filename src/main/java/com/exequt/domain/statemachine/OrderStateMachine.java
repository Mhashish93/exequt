package com.exequt.domain.statemachine;

import com.exequt.domain.exception.IllegalStateTransitionException;
import com.exequt.domain.model.OrderStatus;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Centralised, table-driven transition table for Order lifecycle.
 * <p>
 * This class is a pure lookup: given a current state and an event it returns the
 * target state or throws. It never mutates an entity directly — that responsibility
 * belongs to {@code Order} itself (Rich Domain Model).
 */
@Component
public class OrderStateMachine {

    private static final Map<OrderStatus, Map<OrderEvent, OrderStatus>> TRANSITIONS = Map.of(
            OrderStatus.CREATED, Map.of(
                    OrderEvent.PAYMENT_STARTED, OrderStatus.PENDING_PAYMENT,
                    OrderEvent.CANCEL, OrderStatus.CANCELLED
            ),
            OrderStatus.PENDING_PAYMENT, Map.of(
                    OrderEvent.PAYMENT_CONFIRMED, OrderStatus.PAID,
                    OrderEvent.PAYMENT_FAILED, OrderStatus.PAYMENT_FAILED
            ),
            OrderStatus.PAYMENT_FAILED, Map.of(
                    OrderEvent.PAYMENT_STARTED, OrderStatus.PENDING_PAYMENT,
                    OrderEvent.CANCEL, OrderStatus.CANCELLED
            )
            // PAID and CANCELLED are terminal — no outgoing transitions
    );

    public OrderStatus resolve(OrderStatus from, OrderEvent event) {
        Map<OrderEvent, OrderStatus> allowed = TRANSITIONS.get(from);
        if (allowed == null || !allowed.containsKey(event)) {
            throw new IllegalStateTransitionException(from, event);
        }
        return allowed.get(event);
    }

    public boolean canTransition(OrderStatus from, OrderEvent event) {
        Map<OrderEvent, OrderStatus> allowed = TRANSITIONS.get(from);
        return allowed != null && allowed.containsKey(event);
    }
}
