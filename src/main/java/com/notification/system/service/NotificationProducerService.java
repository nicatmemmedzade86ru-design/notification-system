package com.notification.system.service;

import com.notification.system.config.KafkaConfig;
import com.notification.system.dto.NotificationEvent;
import com.notification.system.dto.NotificationRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Service;

import java.util.concurrent.CompletableFuture;

/**
 * Producer Layer: отправляет события уведомлений в Kafka.
 * <p>
 * Особенности:
 * - KafkaTemplate.send() возвращает CompletableFuture (асинхронно)
 * - Callback onSuccess/onFailure логирует результат и может триггерить метрики
 * - idempotence enabled — дубликаты не запишутся в брокер
 * <p>
 * Security: сообщения попадают в Kafka только после валидации DTO.
 * Контроллер не вызывает продюсера напрямую с невалидными данными.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationProducerService {

    private final KafkaTemplate<String, NotificationEvent> kafkaTemplate;

    /**
     * Отправить уведомление в очередь.
     *
     * @param request валидированный DTO (прошёл {@code @Valid} в контролере)
     * @return CompletableFuture — caller может заблокироваться или
     *         зарегистрировать callback
     */
    public CompletableFuture<SendResult<String, NotificationEvent>> send(NotificationRequest request) {
        NotificationEvent event = NotificationEvent.fromRequest(request);

        // Ключ — userId (все сообщения одного user попадают в одну партицию,
        // сохраняя порядок отправки для одного пользователя)
        CompletableFuture<SendResult<String, NotificationEvent>> future =
                kafkaTemplate.send(KafkaConfig.TOPIC_NOTIFICATIONS, event.userId().toString(), event);

        future.whenComplete((result, ex) -> {
            if (ex == null) {
                log.info("✓ Produced event {} → topic {} [partition {} | offset {}]",
                        event.eventId(),
                        KafkaConfig.TOPIC_NOTIFICATIONS,
                        result.getRecordMetadata().partition(),
                        result.getRecordMetadata().offset());
            } else {
                log.error("✗ Failed to produce event {}: {}", event.eventId(), ex.getMessage());
            }
        });

        return future;
    }
}
