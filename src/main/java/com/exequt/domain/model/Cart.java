package com.exequt.domain.model;

import com.exequt.domain.exception.CartLockedException;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "carts")
public class Cart {

    @Id
    private UUID id;

    private boolean locked;

    @OneToMany(mappedBy = "cart", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<CartItem> items = new ArrayList<>();

    private Instant createdAt;

    protected Cart() {}

    public Cart(UUID id) {
        this.id = id;
        this.locked = false;
        this.createdAt = Instant.now();
    }

    public void addItem(String productId, int quantity, BigDecimal unitPrice) {
        if (locked) {
            throw new CartLockedException(id);
        }
        items.add(new CartItem(this, productId, quantity, unitPrice));
    }

    public void lock() {
        if (locked) {
            throw new CartLockedException(id);
        }
        this.locked = true;
    }

    public UUID getId() { return id; }
    public boolean isLocked() { return locked; }
    public List<CartItem> getItems() { return Collections.unmodifiableList(items); }
    public Instant getCreatedAt() { return createdAt; }
}
