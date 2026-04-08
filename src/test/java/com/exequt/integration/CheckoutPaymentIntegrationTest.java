package com.exequt.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class CheckoutPaymentIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    // --- Flow 1: Happy Path ---

    @Test
    void happyPath_cartToCheckoutToPaymentToPaid() throws Exception {
        String cartId = createCartWithItem();
        String orderId = checkout(cartId);
        String attemptId = startPayment(orderId);

        sendWebhook(UUID.randomUUID().toString(), attemptId, "CONFIRMED");

        mockMvc.perform(get("/orders/{orderId}", orderId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"));
    }

    // --- Flow 2: Payment Failure + Retry ---

    @Test
    void paymentFailure_thenRetry_shouldBecomePaid() throws Exception {
        String cartId = createCartWithItem();
        String orderId = checkout(cartId);
        String firstAttemptId = startPayment(orderId);

        sendWebhook(UUID.randomUUID().toString(), firstAttemptId, "FAILED");

        mockMvc.perform(get("/orders/{orderId}", orderId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAYMENT_FAILED"));

        String secondAttemptId = startPayment(orderId);

        sendWebhook(UUID.randomUUID().toString(), secondAttemptId, "CONFIRMED");

        mockMvc.perform(get("/orders/{orderId}", orderId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"));
    }

    // --- Flow 3: Duplicate Webhook ---

    @Test
    void duplicateWebhook_secondCallIsIdempotent() throws Exception {
        String cartId = createCartWithItem();
        String orderId = checkout(cartId);
        String attemptId = startPayment(orderId);

        String eventId = UUID.randomUUID().toString();
        sendWebhook(eventId, attemptId, "CONFIRMED");
        sendWebhook(eventId, attemptId, "CONFIRMED");

        mockMvc.perform(get("/orders/{orderId}", orderId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"));
    }

    // --- Stale webhook from old attempt must NOT change order state ---

    @Test
    void staleWebhook_fromOldAttempt_shouldBeIgnored() throws Exception {
        String cartId = createCartWithItem();
        String orderId = checkout(cartId);

        // Attempt 1 — provider reports FAILED
        String attempt1 = startPayment(orderId);
        sendWebhook(UUID.randomUUID().toString(), attempt1, "FAILED");

        mockMvc.perform(get("/orders/{orderId}", orderId))
                .andExpect(jsonPath("$.status").value("PAYMENT_FAILED"));

        // Attempt 2 — new payment in flight
        String attempt2 = startPayment(orderId);

        mockMvc.perform(get("/orders/{orderId}", orderId))
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"));

        // Late CONFIRMED webhook from attempt 1 arrives — must be ignored
        sendWebhook(UUID.randomUUID().toString(), attempt1, "CONFIRMED");

        // Order must still be PENDING_PAYMENT, not PAID
        mockMvc.perform(get("/orders/{orderId}", orderId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"));

        // Attempt 2 confirms — now order becomes PAID
        sendWebhook(UUID.randomUUID().toString(), attempt2, "CONFIRMED");

        mockMvc.perform(get("/orders/{orderId}", orderId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"));
    }

    // --- Client idempotency key: same key returns same attempt ---

    @Test
    void startPayment_withSameIdempotencyKey_returnsSameAttempt() throws Exception {
        String cartId = createCartWithItem();
        String orderId = checkout(cartId);
        String key = UUID.randomUUID().toString();

        String attempt1 = startPaymentWithKey(orderId, key);
        String attempt2 = startPaymentWithKey(orderId, key);

        assertEquals(attempt1, attempt2, "same idempotency key must return the same attempt");
    }

    // --- Edge case: cannot start payment on already-PENDING order ---

    @Test
    void startPayment_whileAlreadyPending_shouldBeRejected() throws Exception {
        String cartId = createCartWithItem();
        String orderId = checkout(cartId);
        startPayment(orderId);

        mockMvc.perform(post("/orders/{orderId}/payment/start", orderId))
                .andExpect(status().isConflict());
    }

    // --- Edge case: cannot start payment on PAID order ---

    @Test
    void startPayment_onPaidOrder_shouldBeRejected() throws Exception {
        String cartId = createCartWithItem();
        String orderId = checkout(cartId);
        String attemptId = startPayment(orderId);
        sendWebhook(UUID.randomUUID().toString(), attemptId, "CONFIRMED");

        mockMvc.perform(post("/orders/{orderId}/payment/start", orderId))
                .andExpect(status().isConflict());
    }

    // --- Edge case: double checkout should fail ---

    @Test
    void doubleCheckout_shouldBeRejected() throws Exception {
        String cartId = createCartWithItem();
        checkout(cartId);

        mockMvc.perform(post("/carts/{cartId}/checkout", cartId))
                .andExpect(status().isConflict());
    }

    // ---- helpers ----

    private String createCartWithItem() throws Exception {
        MvcResult cartResult = mockMvc.perform(post("/carts"))
                .andExpect(status().isCreated())
                .andReturn();
        String cartId = field(cartResult, "id");

        mockMvc.perform(post("/carts/{cartId}/items", cartId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId":"PROD-001","quantity":2,"price":29.99}
                                """))
                .andExpect(status().isOk());

        return cartId;
    }

    private String checkout(String cartId) throws Exception {
        MvcResult result = mockMvc.perform(post("/carts/{cartId}/checkout", cartId))
                .andExpect(status().isCreated())
                .andReturn();
        return field(result, "id");
    }

    private String startPayment(String orderId) throws Exception {
        MvcResult result = mockMvc.perform(post("/orders/{orderId}/payment/start", orderId))
                .andExpect(status().isOk())
                .andReturn();
        return field(result, "paymentAttemptId");
    }

    private String startPaymentWithKey(String orderId, String idempotencyKey) throws Exception {
        MvcResult result = mockMvc.perform(post("/orders/{orderId}/payment/start", orderId)
                        .header("Idempotency-Key", idempotencyKey))
                .andExpect(status().isOk())
                .andReturn();
        return field(result, "paymentAttemptId");
    }

    private void sendWebhook(String eventId, String attemptId, String status) throws Exception {
        mockMvc.perform(post("/payments/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId":"%s","paymentAttemptId":"%s","status":"%s"}
                                """.formatted(eventId, attemptId, status)))
                .andExpect(status().isOk());
    }

    private String field(MvcResult result, String name) throws Exception {
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get(name).asText();
    }

    private static void assertEquals(String expected, String actual, String message) {
        org.junit.jupiter.api.Assertions.assertEquals(expected, actual, message);
    }
}
