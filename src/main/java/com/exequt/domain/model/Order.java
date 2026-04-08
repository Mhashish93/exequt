package com.exequt.domain.model;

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

    public void addLineItem(String productId, int quantity, BigDecimal unitPrice) {
        lineItems.add(new OrderLine(this, productId, quantity, unitPrice));
    }

    public UUID getId() { return id; }
    public UUID getCartId() { return cartId; }
    public List<OrderLine> getLineItems() { return Collections.unmodifiableList(lineItems); }
    public OrderStatus getStatus() { return status; }

    public void setStatus(OrderStatus status) {
        this.status = status;
        this.updatedAt = Instant.now();
    }

    public Long getVersion() { return version; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
