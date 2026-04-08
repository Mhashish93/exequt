package com.exequt.application;

import com.exequt.domain.exception.CartNotFoundException;
import com.exequt.domain.model.*;
import com.exequt.infrastructure.repository.CartRepository;
import com.exequt.infrastructure.repository.OrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class CheckoutService {

    private final CartRepository cartRepository;
    private final OrderRepository orderRepository;

    public CheckoutService(CartRepository cartRepository, OrderRepository orderRepository) {
        this.cartRepository = cartRepository;
        this.orderRepository = orderRepository;
    }

    /**
     * Atomically locks the cart and creates an order with a snapshot of the cart's items.
     * Uses a pessimistic write-lock on the cart row to prevent concurrent checkouts.
     */
    @Transactional
    public Order checkout(UUID cartId) {
        Cart cart = cartRepository.findByIdForUpdate(cartId)
                .orElseThrow(() -> new CartNotFoundException(cartId));

        if (cart.getItems().isEmpty()) {
            throw new IllegalStateException("Cannot checkout an empty cart");
        }

        cart.lock();

        BigDecimal totalAmount = cart.getItems().stream()
                .map(item -> item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        Order order = new Order(UUID.randomUUID(), cartId, OrderStatus.CREATED, totalAmount);

        for (CartItem item : cart.getItems()) {
            order.addLineItem(item.getProductId(), item.getQuantity(), item.getUnitPrice());
        }

        cartRepository.save(cart);
        return orderRepository.save(order);
    }
}
