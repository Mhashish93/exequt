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
}
