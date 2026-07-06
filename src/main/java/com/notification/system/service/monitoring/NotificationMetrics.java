package com.notification.system.service.monitoring;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * Custom Micrometer metrics for notification delivery observability.
 * <p>
 * Exposes:
 * - {@code notification.sent.total}            — Counter by channel + status
 * - {@code notification.delivery.duration}     — Timer for external API call duration
 * - {@code notification.processing.time}       — Timer for end-to-end processing (Kafka → DB → delivery)
 * <p>
 * All metrics are scraped by Prometheus via {@code /actuator/prometheus}.
 * Grafana dashboards consume these for real-time monitoring and SLA tracking.
 */
@Slf4j
@Component
public class NotificationMetrics {

    private static final String TAG_CHANNEL = "channel";
    private static final String TAG_STATUS = "status";

    private final MeterRegistry meterRegistry;

    public NotificationMetrics(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    /**
     * Increment the notification counter with channel and status tags.
     * <p>
     * Prometheus query: {@code notification_sent_total{channel="email", status="success"}}
     */
    public void recordSent(String channel, boolean success) {
        String status = success ? "success" : "failed";
        Counter.builder("notification.sent.total")
                .tag(TAG_CHANNEL, channel.toLowerCase())
                .tag(TAG_STATUS, status)
                .description("Total number of sent notifications by channel and status")
                .register(meterRegistry)
                .increment();

        log.debug("Metric: notification.sent.total [channel={}, status={}]", channel, status);
    }

    /**
     * Record the duration of an external delivery API call (sender.send()).
     * <p>
     * Prometheus query: {@code notification_delivery_duration_seconds_sum{channel="telegram"}}
     */
    public void recordDeliveryDuration(String channel, Duration duration) {
        Timer.builder("notification.delivery.duration")
                .tag(TAG_CHANNEL, channel.toLowerCase())
                .description("Duration of external delivery API calls")
                .publishPercentiles(0.5, 0.95, 0.99)
                .publishPercentileHistogram()
                .register(meterRegistry)
                .record(duration.toNanos(), TimeUnit.NANOSECONDS);

        log.debug("Metric: notification.delivery.duration [channel={}, duration={}ms]",
                channel, duration.toMillis());
    }

    /**
     * Record end-to-end processing time: from Kafka consumption through
     * DB writes, delivery, and final DB status update.
     * <p>
     * Prometheus query: {@code notification_processing_time_seconds_sum{channel="email"}}
     */
    public void recordProcessingTime(String channel, Duration duration) {
        Timer.builder("notification.processing.time")
                .tag(TAG_CHANNEL, channel.toLowerCase())
                .description("End-to-end processing time per notification")
                .publishPercentiles(0.5, 0.95, 0.99)
                .publishPercentileHistogram()
                .register(meterRegistry)
                .record(duration.toNanos(), TimeUnit.NANOSECONDS);

        log.debug("Metric: notification.processing.time [channel={}, duration={}ms]",
                channel, duration.toMillis());
    }
}
