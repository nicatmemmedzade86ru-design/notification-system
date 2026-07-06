package com.notification.system.service.delivery;

import com.notification.system.service.monitoring.NotificationMetrics;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * Decorator: wraps any NotificationSender with Micrometer metric recording.
 * <p>
 * Uses composition — does not modify sender implementations (Decorator pattern).
 * Records counter + timer around the delegate's send() method.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MetricsDecorator {

    private final NotificationMetrics metrics;

    /**
     * Execute send() with metrics recording.
     *
     * @param sender       the delegate sender
     * @param notification the delivery payload
     * @throws Exception if the delegate throws
     */
    public void execute(NotificationSender sender, NotificationDto notification) throws Exception {
        Instant start = Instant.now();
        String channel = sender.supportedType().name();

        try {
            sender.send(notification);

            Duration duration = Duration.between(start, Instant.now());
            metrics.recordSent(channel, true);
            metrics.recordDeliveryDuration(channel, duration);

        } catch (Exception e) {
            Duration duration = Duration.between(start, Instant.now());
            metrics.recordSent(channel, false);
            metrics.recordDeliveryDuration(channel, duration);
            throw e;
        }
    }
}
