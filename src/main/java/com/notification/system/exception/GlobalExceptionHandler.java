package com.notification.system.exception;

import com.notification.system.dto.ErrorResponse;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.HashMap;
import java.util.Map;

/**
 * Global Exception Handler.
 * <p>
 * Security: НИКОГДА не возвращает stacktrace.
 * Все исключения логируются на уровне warn/error,
 * клиент получает безопасный структурированный JSON.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationErrors(
            MethodArgumentNotValidException ex, WebRequest request
    ) {
        Map<String, String> fieldErrors = new HashMap<>();
        for (FieldError fe : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.put(fe.getField(), fe.getDefaultMessage());
        }

        log.warn("Validation failed [{} fields]: {}", fieldErrors.size(), request.getDescription(false));

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.withFieldErrors(
                        400, "Validation Failed",
                        "Request contains invalid fields",
                        request.getDescription(false),
                        fieldErrors
                ));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraintViolation(
            ConstraintViolationException ex, WebRequest request
    ) {
        log.warn("Constraint violation: {}", ex.getMessage());

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.of(
                        400, "Constraint Violation",
                        ex.getMessage(),
                        request.getDescription(false)
                ));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex, WebRequest request
    ) {
        log.warn("Type mismatch: field '{}' with value '{}'", ex.getName(), ex.getValue());

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.of(
                        400, "Invalid Argument",
                        "Argument '%s' has invalid value: '%s'".formatted(ex.getName(), ex.getValue()),
                        request.getDescription(false)
                ));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParam(
            MissingServletRequestParameterException ex, WebRequest request
    ) {
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.of(
                        400, "Missing Parameter",
                        "Required parameter '%s' is missing".formatted(ex.getParameterName()),
                        request.getDescription(false)
                ));
    }

    /**
     * Ловушка для некорректного JSON / невалидного enum в запросе.
     * Jackson бросает {@link HttpMessageNotReadableException} при:
     * - плохом JSON-синтаксисе
     * - передаче "INVALID_CHANNEL" в поле, ожидающем enum
     * <p>
     * Наша кастомная {@code @ValidChannel} аннотация перехватывает
     * эту ошибку на уровне бизнес-валидации, НО если аннотация
     * не стоит — этот хендлер — последняя линия обороны.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleMessageNotReadable(
            HttpMessageNotReadableException ex, WebRequest request
    ) {
        log.warn("Message not readable: {}", ex.getMostSpecificCause().getMessage());

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.of(
                        400, "Malformed Request",
                        "Request body is malformed or contains invalid values",
                        request.getDescription(false)
                ));
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(
            ResourceNotFoundException ex, WebRequest request
    ) {
        log.info("Resource not found: {}", ex.getMessage());

        return ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(ErrorResponse.of(
                        404, "Not Found",
                        ex.getMessage(),
                        request.getDescription(false)
                ));
    }

    @ExceptionHandler(NotificationSendException.class)
    public ResponseEntity<ErrorResponse> handleNotificationSendError(
            NotificationSendException ex, WebRequest request
    ) {
        log.error("Notification send failed: {}", ex.getMessage());

        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ErrorResponse.of(
                        502, "Delivery Failed",
                        "Notification could not be delivered. Retry scheduled.",
                        request.getDescription(false)
                ));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUncaught(
            Exception ex, WebRequest request
    ) {
        log.error("Unhandled exception: ", ex);

        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ErrorResponse.of(
                        500, "Internal Server Error",
                        "An unexpected error occurred. Please try again later.",
                        request.getDescription(false)
                ));
    }
}
