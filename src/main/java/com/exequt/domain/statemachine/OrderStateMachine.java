package com.exequt.domain.statemachine;

import com.exequt.domain.exception.IllegalStateTransitionException;
import com.exequt.domain.model.Order;
import com.exequt.domain.model.OrderStatus;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Centralised, table-driven state machine for Order lifecycle.
 * Every state change in the system — whether from a REST call or a webhook —
 * goes through this single class, guaranteeing that only valid transitions
 * are ever applied.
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

    public OrderStatus transition(Order order, OrderEvent event) {
        OrderStatus next = resolve(order.getStatus(), event);
        order.setStatus(next);
        return next;
    }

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
