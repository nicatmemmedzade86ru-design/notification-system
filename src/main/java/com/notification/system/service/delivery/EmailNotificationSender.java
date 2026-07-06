package com.notification.system.service.delivery;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.util.Map;

/**
 * EMAIL delivery strategy — simulates call to an external SMTP-compatible REST API.
 * <p>
 * Uses RestClient to POST to the configured email provider endpoint.
 * R4J annotations: retry 3× on transient errors, CB trips after 50% failures in 10-call window.
 * <p>
 * Security: API key in config, never in code. Recipient masked in logs.
 */
@Slf4j
@Component
public class EmailNotificationSender implements NotificationSender {

    private final RestClient restClient;
    private final String apiKey;

    public EmailNotificationSender(
            @Value("${notification.email.api-url}") String apiUrl,
            @Value("${notification.email.api-key}") String apiKey,
            RestClient.Builder restClientBuilder
    ) {
        this.apiKey = apiKey;
        this.restClient = restClientBuilder
                .baseUrl(apiUrl)
                .defaultHeader("Authorization", "Bearer " + apiKey)
                .defaultHeader("Content-Type", "application/json")
                .build();
    }

    @Override
    public NotificationType supportedType() {
        return NotificationType.EMAIL;
    }

    @Retry(name = "notification-delivery", fallbackMethod = "fallback")
    @CircuitBreaker(name = "notification-delivery")
    @Override
    public void send(NotificationDto notification) throws Exception {
        Map<String, Object> payload = Map.of(
                "to", notification.recipientAddress(),
                "subject", notification.subject(),
                "body", notification.body()
        );

        log.info("[EMAIL] Sending to {} (subject=\"{}\", body={} chars, logId={})",
                mask(notification.recipientAddress()),
                notification.subject(),
                notification.body().length(),
                notification.notificationLogId());

        restClient.post()
                .body(payload)
                .retrieve()
                .toBodilessEntity();

        log.info("[EMAIL] ✓ Delivered to {}", mask(notification.recipientAddress()));
    }

    /**
     * Fallback: invoked after all retries exhausted or CB OPEN.
     * Logs error and throws DeliveryException so caller updates DB to FAILED.
     */
    @SuppressWarnings("unused")
    public void fallback(NotificationDto notification, Throwable cause) throws DeliveryException {
        log.error("[EMAIL] ✗ Fallback triggered for logId={}, recipient={}: {}",
                notification.notificationLogId(),
                mask(notification.recipientAddress()),
                cause.getMessage());

        throw new DeliveryException(NotificationType.EMAIL, notification.recipientAddress(),
                "Email delivery failed after retries/CB: " + cause.getMessage(), cause);
    }

    private static String mask(String email) {
        if (email == null) return "null";
        int at = email.indexOf('@');
        if (at > 1) return email.charAt(0) + "***" + email.substring(at);
        return email.length() > 4 ? email.substring(0, 2) + "***" : email;
    }
}
