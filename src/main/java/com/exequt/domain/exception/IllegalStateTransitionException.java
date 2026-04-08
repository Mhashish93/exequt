package com.exequt.domain.exception;

import com.exequt.domain.model.OrderStatus;
import com.exequt.domain.statemachine.OrderEvent;

public class IllegalStateTransitionException extends RuntimeException {

    private final OrderStatus from;
    private final OrderEvent event;

    public IllegalStateTransitionException(OrderStatus from, OrderEvent event) {
        super("Cannot apply event " + event + " to order in state " + from);
        this.from = from;
        this.event = event;
    }

    public OrderStatus getFrom() { return from; }
    public OrderEvent getEvent() { return event; }
}
