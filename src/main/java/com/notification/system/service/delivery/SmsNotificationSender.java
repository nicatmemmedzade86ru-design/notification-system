package com.notification.system.service.delivery;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;

/**
 * SMS delivery strategy — simulates SMS gateway REST API.
 * <p>
 * Uses external config for API URL, sender name, and API key.
 * Message segments calculated for GSM-7 encoding (153 chars/segment).
 */
@Slf4j
@Component
public class SmsNotificationSender implements NotificationSender {

    private final RestClient restClient;
    private final String senderName;

    public SmsNotificationSender(
            @Value("${notification.sms.api-url}") String apiUrl,
            @Value("${notification.sms.sender-name}") String senderName,
            @Value("${notification.sms.api-key}") String apiKey,
            RestClient.Builder restClientBuilder
    ) {
        this.senderName = senderName;
        this.restClient = restClientBuilder
                .baseUrl(apiUrl)
                .defaultHeader("X-API-Key", apiKey)
                .defaultHeader("Content-Type", "application/json")
                .build();
    }

    @Override
    public NotificationType supportedType() {
        return NotificationType.SMS;
    }

    @Retry(name = "notification-delivery", fallbackMethod = "fallback")
    @CircuitBreaker(name = "notification-delivery")
    @Override
    public void send(NotificationDto notification) throws Exception {
        String phone = notification.recipientAddress();
        if (phone == null || phone.isBlank()) {
            throw new DeliveryException(NotificationType.SMS, notification.userId().toString(),
                    "No phone number for SMS delivery");
        }

        int segments = (int) Math.ceil(notification.body().length() / 153.0);

        Map<String, Object> payload = Map.of(
                "to", phone,
                "from", senderName,
                "text", notification.body(),
                "segments", segments
        );

        log.info("[SMS] Sending to {} (segments={}, logId={})",
                mask(phone), segments, notification.notificationLogId());

        restClient.post()
                .body(payload)
                .retrieve()
                .toBodilessEntity();

        log.info("[SMS] ✓ Delivered to {}", mask(phone));
    }

    @SuppressWarnings("unused")
    public void fallback(NotificationDto notification, Throwable cause) throws DeliveryException {
        log.error("[SMS] ✗ Fallback for logId={}, phone={}: {}",
                notification.notificationLogId(),
                mask(notification.recipientAddress()),
                cause.getMessage());
        throw new DeliveryException(NotificationType.SMS, notification.recipientAddress(),
                "SMS delivery failed: " + cause.getMessage(), cause);
    }

    private static String mask(String phone) {
        if (phone == null) return "null";
        int len = phone.length();
        return len > 6 ? phone.substring(0, 3) + "***" + phone.substring(len - 2) : "***";
    }
}
