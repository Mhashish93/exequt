package com.exequt.infrastructure.mock;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.Map;
import java.util.UUID;

/**
 * In-process mock payment provider. Simulates an external payment gateway
 * by posting webhook events back to the application's own webhook endpoint.
 * <p>
 * Usage: call {@link #simulateWebhook} from the internal mock controller
 * to trigger either a CONFIRMED or FAILED callback.
 */
@Service
public class MockPaymentProvider {

    private final RestTemplate restTemplate;
    private final String webhookUrl;

    public MockPaymentProvider(@Value("${mock.payment.webhook-url}") String webhookUrl) {
        this.restTemplate = new RestTemplate();
        this.webhookUrl = webhookUrl;
    }

    public void simulateWebhook(UUID paymentAttemptId, String status) {
        Map<String, Object> payload = Map.of(
                "eventId", UUID.randomUUID().toString(),
                "paymentAttemptId", paymentAttemptId,
                "status", status
        );
        restTemplate.postForEntity(webhookUrl, payload, Void.class);
    }
}
