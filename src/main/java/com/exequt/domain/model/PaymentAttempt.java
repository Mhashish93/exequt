package com.exequt.domain.model;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_attempts")
public class PaymentAttempt {

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID orderId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentAttemptStatus status;

    @Column(nullable = false, unique = true)
    private String idempotencyKey;

    private String providerReference;

    private Instant createdAt;

    protected PaymentAttempt() {}

    public PaymentAttempt(UUID id, UUID orderId, String idempotencyKey) {
        this.id = id;
        this.orderId = orderId;
        this.status = PaymentAttemptStatus.INITIATED;
        this.idempotencyKey = idempotencyKey;
        this.providerReference = UUID.randomUUID().toString();
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getOrderId() { return orderId; }
    public PaymentAttemptStatus getStatus() { return status; }
    public void setStatus(PaymentAttemptStatus status) { this.status = status; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getProviderReference() { return providerReference; }
    public Instant getCreatedAt() { return createdAt; }
}
