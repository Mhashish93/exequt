package com.exequt.domain.model;

import com.exequt.domain.statemachine.OrderEvent;
import com.exequt.domain.statemachine.OrderStateMachine;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "orders")
public class Order {

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID cartId;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<OrderLine> lineItems = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status;

    @Version
    private Long version;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    private Instant createdAt;

    private Instant updatedAt;

    protected Order() {}

    public Order(UUID id, UUID cartId, OrderStatus status, BigDecimal totalAmount) {
        this.id = id;
        this.cartId = cartId;
        this.status = status;
        this.totalAmount = totalAmount;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    // --- Rich domain behaviour: the entity owns its own lifecycle ---

    public void startPayment(OrderStateMachine sm) {
        applyEvent(sm, OrderEvent.PAYMENT_STARTED);
    }

    public void confirmPayment(OrderStateMachine sm) {
        applyEvent(sm, OrderEvent.PAYMENT_CONFIRMED);
    }

    public void failPayment(OrderStateMachine sm) {
        applyEvent(sm, OrderEvent.PAYMENT_FAILED);
    }

    public void cancel(OrderStateMachine sm) {
        applyEvent(sm, OrderEvent.CANCEL);
    }

    private void applyEvent(OrderStateMachine sm, OrderEvent event) {
        OrderStatus next = sm.resolve(this.status, event);
        this.status = next;
        this.updatedAt = Instant.now();
    }

    // --- Collection management ---

    public void addLineItem(String productId, int quantity, BigDecimal unitPrice) {
        lineItems.add(new OrderLine(this, productId, quantity, unitPrice));
    }

    // --- Accessors ---

    public UUID getId() { return id; }
    public UUID getCartId() { return cartId; }
    public List<OrderLine> getLineItems() { return Collections.unmodifiableList(lineItems); }
    public OrderStatus getStatus() { return status; }
    public Long getVersion() { return version; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
