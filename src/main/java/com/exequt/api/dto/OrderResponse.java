package com.exequt.api.dto;

import com.exequt.domain.model.Order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderResponse(
        UUID id,
        UUID cartId,
        String status,
        BigDecimal totalAmount,
        List<OrderLineResponse> lineItems,
        Instant createdAt
) {
    public static OrderResponse from(Order order) {
        return new OrderResponse(
                order.getId(),
                order.getCartId(),
                order.getStatus().name(),
                order.getTotalAmount(),
                order.getLineItems().stream().map(OrderLineResponse::from).toList(),
                order.getCreatedAt()
        );
    }
}
