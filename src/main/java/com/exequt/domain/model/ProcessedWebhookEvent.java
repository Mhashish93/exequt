package com.exequt.domain.model;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Append-only idempotency log for incoming webhook events.
 * The unique constraint on providerEventId prevents any event
 * from being processed more than once.
 */
@Entity
@Table(name = "processed_webhook_events")
public class ProcessedWebhookEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String providerEventId;

    @Column(nullable = false)
    private UUID paymentAttemptId;

    @Column(nullable = false)
    private String outcome;

    @Column(nullable = false)
    private Instant processedAt;

    protected ProcessedWebhookEvent() {}

    public ProcessedWebhookEvent(String providerEventId, UUID paymentAttemptId, String outcome) {
        this.providerEventId = providerEventId;
        this.paymentAttemptId = paymentAttemptId;
        this.outcome = outcome;
        this.processedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getProviderEventId() { return providerEventId; }
    public UUID getPaymentAttemptId() { return paymentAttemptId; }
    public String getOutcome() { return outcome; }
    public Instant getProcessedAt() { return processedAt; }
}
