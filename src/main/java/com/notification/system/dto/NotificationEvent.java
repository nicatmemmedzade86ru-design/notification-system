package com.notification.system.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Kafka Event — конверт для отправки в топик.
 * <p>
 * {@code Instant timestamp} фиксируется на продюсере, чтобы consumer
 * мог вычислить end-to-end latency (мониторинг SLA).
 */
public record NotificationEvent(
        UUID eventId,
        UUID userId,
        String templateCode,
        String channel,
        Map<String, String> templateContext,
        Instant timestamp
) {

    public static NotificationEvent fromRequest(NotificationRequest request) {
        return new NotificationEvent(
                UUID.randomUUID(),
                request.userId(),
                request.templateCode(),
                request.channel(),
                request.templateContext(),
                Instant.now()
        );
    }
}
