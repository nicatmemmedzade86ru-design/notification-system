package com.notification.system.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * DTO для ответа клиенту о статусе удостоверения.
 * Никогда не маппится напрямую на Entity — только через DTO.
 */
public record NotificationStatusResponse(
        UUID id,
        String templateCode,
        String status,
        int retryCount,
        Instant createdAt,
        Instant updatedAt
) {}
