package com.notification.system.service.delivery;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Orchestrates delivery: resolves the correct sender and delegates.
 * <p>
 * Resilience4j retry + circuit breaker is applied via annotations on each
 * {@link NotificationSender} implementation ({@code @Retry}, {@code @CircuitBreaker}).
 * The annotation-based AOP proxies handle retry attempts, exponential backoff,
 * circuit breaker state transitions, and fallback invocation transparently.
 * <p>
 * Execution flow: DeliveryService → MetricsDecorator → {@code @Retry} → {@code @CircuitBreaker} → Sender.send()
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeliveryService {

    private final NotificationProviderRegistry registry;
    private final MetricsDecorator metricsDecorator;

    /**
     * Deliver a notification with full resilience chain.
     * <p>
     * Flow:
     * <ol>
     *   <li>Resolve sender by {@link NotificationType} from registry</li>
     *   <li>Wrap in {@link MetricsDecorator} (counter + timer)</li>
     *   <li>Spring AOP applies {@code @Retry} (3 attempts, exponential backoff)</li>
     *   <li>Spring AOP applies {@code @CircuitBreaker} (50% failure → OPEN)</li>
     *   <li>If all exhausted → fallback throws {@link DeliveryException}</li>
     * </ol>
     *
     * @param notification the delivery payload
     * @throws DeliveryException when delivery is impossible
     */
    public void deliver(NotificationDto notification) {
        NotificationSender sender = registry.getSender(notification.type());

        try {
            metricsDecorator.execute(sender, notification);
            log.info("✓ Delivered [{}] → {}", notification.type(), maskRecipient(notification));

        } catch (DeliveryException e) {
            // Fallback already logged; rethrow for transaction rollback
            throw e;

        } catch (CallNotPermittedException e) {
            log.error("🔥 CircuitBreaker OPEN — rejecting {} to {} immediately",
                    notification.type(), maskRecipient(notification));
            throw new DeliveryException(
                    notification.type(),
                    notification.recipientAddress(),
                    "Circuit breaker is OPEN — service unavailable");

        } catch (Exception e) {
            log.error("✗ Delivery failed after retries [{}] → {}: {}",
                    notification.type(), maskRecipient(notification), e.getMessage());
            throw new DeliveryException(
                    notification.type(),
                    notification.recipientAddress(),
                    "All retries exhausted: " + e.getMessage(),
                    e);
        }
    }

    /**
     * Mask recipient for logging: "john@example.com" → "j***@example.com"
     */
    private String maskRecipient(NotificationDto n) {
        String addr = n.recipientAddress();
        if (addr == null || addr.isBlank()) return n.userId().toString();
        int at = addr.indexOf('@');
        if (at > 0) return addr.charAt(0) + "***" + addr.substring(at);
        return addr.length() > 4 ? addr.substring(0, 2) + "***" : addr;
    }
}
