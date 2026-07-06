package com.notification.system.service.delivery;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;

/**
 * TELEGRAM delivery strategy — simulates Telegram Bot API call.
 * <p>
 * Bot token externalized. chatId comes from notification context.
 */
@Slf4j
@Component
public class TelegramNotificationSender implements NotificationSender {

    private final RestClient restClient;

    public TelegramNotificationSender(
            @Value("${notification.telegram.api-url}") String apiUrl,
            @Value("${notification.telegram.bot-token}") String botToken,
            RestClient.Builder restClientBuilder
    ) {
        this.restClient = restClientBuilder
                .baseUrl(apiUrl + "/bot" + botToken)
                .defaultHeader("Content-Type", "application/json")
                .build();
    }

    @Override
    public NotificationType supportedType() {
        return NotificationType.TELEGRAM;
    }

    @Retry(name = "notification-delivery", fallbackMethod = "fallback")
    @CircuitBreaker(name = "notification-delivery")
    @Override
    public void send(NotificationDto notification) throws Exception {
        String chatId = notification.context() != null
                ? notification.context().get("chatId")
                : null;
        if (chatId == null || chatId.isBlank()) {
            throw new DeliveryException(NotificationType.TELEGRAM, notification.userId().toString(),
                    "chatId missing in notification context");
        }

        Map<String, Object> payload = Map.of(
                "chat_id", chatId,
                "text", formatMessage(notification),
                "parse_mode", "HTML"
        );

        log.info("[TELEGRAM] Sending to chatId={} (logId={})",
                mask(chatId), notification.notificationLogId());

        restClient.post()
                .uri("/sendMessage")
                .body(payload)
                .retrieve()
                .toBodilessEntity();

        log.info("[TELEGRAM] ✓ Delivered to chatId={}", mask(chatId));
    }

    @SuppressWarnings("unused")
    public void fallback(NotificationDto notification, Throwable cause) throws DeliveryException {
        log.error("[TELEGRAM] ✗ Fallback for logId={}: {}",
                notification.notificationLogId(), cause.getMessage());
        throw new DeliveryException(NotificationType.TELEGRAM, notification.userId().toString(),
                "Telegram delivery failed: " + cause.getMessage(), cause);
    }

    private static String formatMessage(NotificationDto n) {
        return "<b>" + escape(n.subject()) + "</b>\n\n" + escape(n.body());
    }

    private static String escape(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static String mask(String s) {
        if (s == null || s.length() < 4) return "***";
        return s.substring(0, 2) + "***" + s.substring(s.length() - 2);
    }
}
