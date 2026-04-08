package com.exequt.infrastructure.repository;

import com.exequt.domain.model.PaymentAttempt;
import com.exequt.domain.model.PaymentAttemptStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PaymentAttemptRepository extends JpaRepository<PaymentAttempt, UUID> {

    boolean existsByOrderIdAndStatus(UUID orderId, PaymentAttemptStatus status);

    Optional<PaymentAttempt> findByIdempotencyKey(String idempotencyKey);
}
