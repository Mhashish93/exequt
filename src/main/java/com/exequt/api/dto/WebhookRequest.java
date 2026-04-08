package com.exequt.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record WebhookRequest(
        @NotBlank String eventId,
        @NotNull UUID paymentAttemptId,
        @NotBlank String status
) {}
