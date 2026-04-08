package com.exequt.api.controller;

import com.exequt.api.dto.AddItemRequest;
import com.exequt.api.dto.CartResponse;
import com.exequt.api.dto.OrderResponse;
import com.exequt.application.CartService;
import com.exequt.application.CheckoutService;
import com.exequt.domain.model.Cart;
import com.exequt.domain.model.Order;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/carts")
public class CartController {

    private final CartService cartService;
    private final CheckoutService checkoutService;

    public CartController(CartService cartService, CheckoutService checkoutService) {
        this.cartService = cartService;
        this.checkoutService = checkoutService;
    }

    @PostMapping
    public ResponseEntity<CartResponse> createCart() {
        Cart cart = cartService.createCart();
        return ResponseEntity.status(HttpStatus.CREATED).body(CartResponse.from(cart));
    }

    @PostMapping("/{cartId}/items")
    public ResponseEntity<CartResponse> addItem(@PathVariable UUID cartId,
                                                @Valid @RequestBody AddItemRequest request) {
        Cart cart = cartService.addItem(cartId, request.productId(), request.quantity(), request.price());
        return ResponseEntity.ok(CartResponse.from(cart));
    }

    @PostMapping("/{cartId}/checkout")
    public ResponseEntity<OrderResponse> checkout(@PathVariable UUID cartId) {
        Order order = checkoutService.checkout(cartId);
        return ResponseEntity.status(HttpStatus.CREATED).body(OrderResponse.from(order));
    }
}
