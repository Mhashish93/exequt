package com.exequt.api.controller;

import com.exequt.api.dto.OrderResponse;
import com.exequt.api.dto.PaymentStartResponse;
import com.exequt.api.dto.WebhookRequest;
import com.exequt.application.PaymentService;
import com.exequt.domain.model.Order;
import com.exequt.domain.model.OrderStatus;
import com.exequt.domain.model.PaymentAttempt;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/orders/{orderId}/payment/start")
    public ResponseEntity<PaymentStartResponse> startPayment(
            @PathVariable UUID orderId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        PaymentAttempt attempt = paymentService.startPayment(orderId, idempotencyKey);
        return ResponseEntity.ok(new PaymentStartResponse(
                attempt.getId(),
                attempt.getOrderId(),
                OrderStatus.PENDING_PAYMENT.name()
        ));
    }

    @PostMapping("/payments/webhook")
    public ResponseEntity<Void> handleWebhook(@Valid @RequestBody WebhookRequest request) {
        paymentService.handleWebhook(request.eventId(), request.paymentAttemptId(), request.status());
        return ResponseEntity.ok().build();
    }

    @GetMapping("/orders/{orderId}")
    public ResponseEntity<OrderResponse> getOrder(@PathVariable UUID orderId) {
        Order order = paymentService.getOrder(orderId);
        return ResponseEntity.ok(OrderResponse.from(order));
    }
}
