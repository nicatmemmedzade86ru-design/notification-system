package com.notification.system.dto;

import com.notification.system.validation.ValidChannel;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.Map;
import java.util.UUID;

/**
 * DTO запроса на отправку уведомления.
 * Все поля проходят валидацию на уровне Jackson до вызова контроллера.
 */
public record NotificationRequest(
        @NotNull(message = "User ID is required")
        UUID userId,

        @NotBlank(message = "Template code is required")
        String templateCode,

        @ValidChannel
        String channel,

        /**
         * Динамические переменные для подстановки в шаблон.
         * Пример: {"name": "John", "amount": "150.00"}
         */
        Map<String, String> templateContext
) {

    public NotificationRequest {
        if (templateCode != null) templateCode = templateCode.trim().toUpperCase();
        if (templateContext == null) templateContext = Map.of();
    }
}
