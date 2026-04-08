package com.exequt.infrastructure.repository;

import com.exequt.domain.model.ProcessedWebhookEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedWebhookEventRepository extends JpaRepository<ProcessedWebhookEvent, Long> {

    boolean existsByProviderEventId(String providerEventId);
}
