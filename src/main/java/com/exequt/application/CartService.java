package com.exequt.application;

import com.exequt.domain.exception.CartNotFoundException;
import com.exequt.domain.model.Cart;
import com.exequt.infrastructure.repository.CartRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class CartService {

    private final CartRepository cartRepository;

    public CartService(CartRepository cartRepository) {
        this.cartRepository = cartRepository;
    }

    @Transactional
    public Cart createCart() {
        Cart cart = new Cart(UUID.randomUUID());
        return cartRepository.save(cart);
    }

    @Transactional
    public Cart addItem(UUID cartId, String productId, int quantity, BigDecimal price) {
        Cart cart = cartRepository.findById(cartId)
                .orElseThrow(() -> new CartNotFoundException(cartId));
        cart.addItem(productId, quantity, price);
        return cartRepository.save(cart);
    }

    @Transactional(readOnly = true)
    public Cart getCart(UUID cartId) {
        return cartRepository.findById(cartId)
                .orElseThrow(() -> new CartNotFoundException(cartId));
    }
}
