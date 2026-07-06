package com.notification.system.service.delivery;

import java.util.Map;
import java.util.UUID;

/**
 * Delivery payload — immutable record.
 * <p>
 * Separated from Kafka event: delivery layer must not depend on Kafka internals.
 */
public record NotificationDto(
        UUID notificationLogId,
        UUID userId,
        String recipientAddress,
        String subject,
        String body,
        NotificationType type,
        Map<String, String> context
) {

    public NotificationDto {
        if (recipientAddress != null) recipientAddress = recipientAddress.trim();
        if (subject == null || subject.isBlank()) subject = "Notification";
        if (body == null || body.isBlank()) throw new IllegalArgumentException("body must not be blank");
        if (type == null) throw new IllegalArgumentException("type must not be null");
    }
}
