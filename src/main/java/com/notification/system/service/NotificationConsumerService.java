package com.notification.system.service;

import com.notification.system.config.KafkaConfig;
import com.notification.system.dto.NotificationEvent;
import com.notification.system.service.monitoring.NotificationMetrics;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

/**
 * Consumer Layer: асинхронно читает события из Kafka и передаёт в процессор.
 * <p>
 * Concurrency = 3: 3 параллельных потока consumer'а.
 * Каждый поток читает из своей партиции (всего партиций 6,
 * на 3 consumers = 2 партиции на consumer).
 * <p>
 * Manual ack: сообщение коммитится ТОЛЬКО после успешной обработки.
 * Если process() кидает исключение — ErrorHandler перехватывает, ретраит, DLT.
 * <p>
 * Метрики: end-to-end processing time записывается в Micrometer Timer
 * {@code notification.processing.time} с тегом channel.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationConsumerService {

    private final NotificationProcessorService processor;
    private final NotificationMetrics metrics;

    @KafkaListener(
            topics = KafkaConfig.TOPIC_NOTIFICATIONS,
            groupId = "${kafka.consumer.group-id}",
            containerFactory = "kafkaListenerContainerFactory",
            concurrency = "3"
    )
    public void consume(
            @Payload NotificationEvent event,
            @Header(KafkaHeaders.RECEIVED_KEY) String key,
            @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
            @Header(KafkaHeaders.OFFSET) long offset,
            Acknowledgment ack
    ) {
        log.debug("← Consumed event {} [key={} | partition={} | offset={}]",
                event.eventId(), key, partition, offset);

        Instant start = Instant.now();

        try {
            processor.process(event);
            ack.acknowledge();

            Duration elapsed = Duration.between(start, Instant.now());
            metrics.recordProcessingTime(event.channel(), elapsed);

            long latency = elapsed.toMillis();
            log.info("✓ Processed event {} via {} in {}ms", event.eventId(), event.channel(), latency);

        } catch (Exception e) {
            Duration elapsed = Duration.between(start, Instant.now());
            metrics.recordProcessingTime(event.channel(), elapsed);

            // ErrorHandler (DefaultErrorHandler из KafkaConfig) перехватит это:
            // retry 3 раза → DLT
            log.warn("⚠ Consumer error for event {}: {} after {}ms — retry/DLT decision delegated",
                    event.eventId(), e.getMessage(), elapsed.toMillis());
            throw e;
        }
    }
}
