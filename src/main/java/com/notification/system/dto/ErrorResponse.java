package com.notification.system.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Стандартизированный ответ об ошибке.
 * Security: никогда не содержит stacktrace.
 * {@code @JsonInclude(Include.NON_NULL)} — не выдавать null-поля.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(
        int status,
        String error,
        String message,
        Instant timestamp,
        String path,
        List<FieldError> fieldErrors
) {

    public static ErrorResponse of(int status, String error, String message, String path) {
        return new ErrorResponse(status, error, message, Instant.now(), path, null);
    }

    public static ErrorResponse withFieldErrors(
            int status, String error, String message, String path,
            Map<String, String> fields
    ) {
        var fieldErrors = fields.entrySet().stream()
                .map(e -> new FieldError(e.getKey(), e.getValue()))
                .toList();
        return new ErrorResponse(status, error, message, Instant.now(), path, fieldErrors);
    }

    public record FieldError(String field, String message) {}
}
