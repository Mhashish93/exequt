package com.exequt.api.dto;

import com.exequt.domain.model.OrderLine;

import java.math.BigDecimal;

public record OrderLineResponse(String productId, int quantity, BigDecimal unitPrice) {

    public static OrderLineResponse from(OrderLine line) {
        return new OrderLineResponse(line.getProductId(), line.getQuantity(), line.getUnitPrice());
    }
}
