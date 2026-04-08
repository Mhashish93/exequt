package com.exequt.api.dto;

import com.exequt.domain.model.Cart;

import java.util.List;
import java.util.UUID;

public record CartResponse(UUID id, boolean locked, List<CartItemResponse> items) {

    public static CartResponse from(Cart cart) {
        return new CartResponse(
                cart.getId(),
                cart.isLocked(),
                cart.getItems().stream().map(CartItemResponse::from).toList()
        );
    }
}
