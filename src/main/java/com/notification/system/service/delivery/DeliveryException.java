package com.notification.system.service.delivery;

/**
 * Fatal delivery exception — thrown when the external provider is unreachable
 * or returns a non-recoverable error after all Resilience4j retries are exhausted.
 * <p>
 * Triggers: CircuitBreaker OPEN state, 3× retry exhaustion.
 */
public class DeliveryException extends RuntimeException {

    public DeliveryException(NotificationType type, String recipient, String message, Throwable cause) {
        super("Delivery failed [%s → %s]: %s".formatted(type, recipient, message), cause);
    }

    public DeliveryException(NotificationType type, String recipient, String message) {
        super("Delivery failed [%s → %s]: %s".formatted(type, recipient, message));
    }
}
