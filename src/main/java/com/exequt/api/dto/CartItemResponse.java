package com.exequt.api.dto;

import com.exequt.domain.model.CartItem;

import java.math.BigDecimal;

public record CartItemResponse(String productId, int quantity, BigDecimal unitPrice) {

    public static CartItemResponse from(CartItem item) {
        return new CartItemResponse(item.getProductId(), item.getQuantity(), item.getUnitPrice());
    }
}
