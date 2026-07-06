package com.notification.system.service;

import com.notification.system.dto.NotificationEvent;
import com.notification.system.entity.NotificationLog;
import com.notification.system.entity.NotificationTemplate;
import com.notification.system.entity.User;
import com.notification.system.exception.EntityNotFoundException;
import com.notification.system.repository.NotificationLogRepository;
import com.notification.system.repository.NotificationTemplateRepository;
import com.notification.system.repository.UserRepository;
import com.notification.system.service.delivery.DeliveryException;
import com.notification.system.service.delivery.DeliveryService;
import com.notification.system.service.delivery.NotificationDto;
import com.notification.system.service.delivery.NotificationType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * Business Logic: обработка уведомления после получения из Kafka.
 * <p>
 * Flow: Consumer → Processor (этот класс) → DeliveryService (Resilience4j) → Sender
 * <p>
 * Transactional: статус PENDING создаётся в БД, SENT/FAILED — обновляется.
 * Если процесс падает между PENDING и отправкой, Kafka rebalance перечитает сообщение
 * (manual ack не был вызван), и consumer увидит уже существующий PENDING лог.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationProcessorService {

    private final UserRepository userRepository;
    private final NotificationTemplateRepository templateRepository;
    private final NotificationLogRepository logRepository;
    private final DeliveryService deliveryService;

    @Transactional
    public void process(NotificationEvent event) {
        // 1. Resolve entities
        User user = userRepository.findById(event.userId())
                .orElseThrow(() -> EntityNotFoundException.user(event.userId()));

        if (!user.isEnabled()) {
            log.warn("User {} is disabled — notification skipped", user.getId());
            return;
        }

        NotificationTemplate template = templateRepository
                .findByCodeAndChannelAndActiveTrue(event.templateCode(), event.channel())
                .orElseThrow(() -> EntityNotFoundException.template(event.templateCode(), event.channel()));

        // 2. Create PENDING log
        NotificationLog logEntry = NotificationLog.builder()
                .user(user)
                .template(template)
                .templateCode(template.getCode())
                .channel(template.getChannel())
                .status(NotificationLog.NotificationStatusEnum.PENDING)
                .build();

        logEntry = logRepository.save(logEntry);

        // 3. Build delivery DTO
        NotificationType type = resolveNotificationType(template.getChannel());
        String recipient = resolveRecipient(user, type);
        String body = resolveTemplate(template.getBodyTemplate(), event.templateContext());

        NotificationDto notificationDto = new NotificationDto(
                logEntry.getId(),
                user.getId(),
                recipient,
                template.getTitle(),
                body,
                type,
                event.templateContext() != null ? event.templateContext() : Map.of()
        );

        // 4. Deliver via Resilience4j-wrapped sender
        try {
            deliveryService.deliver(notificationDto);

            logEntry.setStatus(NotificationLog.NotificationStatusEnum.SENT);
            logEntry.setProviderResponse("DELIVERED");
            log.info("✓ Notification {} → SENT to user {} via {}",
                    logEntry.getId(), user.getId(), type);

        } catch (DeliveryException e) {
            logEntry.setStatus(NotificationLog.NotificationStatusEnum.FAILED);
            logEntry.setErrorMessage(e.getMessage());
            log.error("✗ Notification {} → FAILED via {}: {}",
                    logEntry.getId(), type, e.getMessage());

            // Don't re-throw DeliveryException — processor handles the DB update
            // and the consumer will commit the offset (no infinite retry loop).

        } catch (Exception e) {
            logEntry.setStatus(NotificationLog.NotificationStatusEnum.FAILED);
            logEntry.setErrorMessage(e.getMessage());
            log.error("✗ Notification {} → FAILED via {}: {}",
                    logEntry.getId(), type, e.getMessage());

            // Re-throw non-delivery exceptions so Kafka error handler sends to DLT
            throw new RuntimeException("Unexpected delivery error: " + logEntry.getId(), e);

        } finally {
            logRepository.save(logEntry);
        }
    }

    /**
     * Map DB channel string to delivery-layer NotificationType.
     */
    private NotificationType resolveNotificationType(String dbChannel) {
        return switch (dbChannel.toUpperCase()) {
            case "EMAIL" -> NotificationType.EMAIL;
            case "TELEGRAM" -> NotificationType.TELEGRAM;
            case "SMS" -> NotificationType.SMS;
            default -> throw new IllegalArgumentException("Unsupported channel: " + dbChannel);
        };
    }

    private String resolveRecipient(User user, NotificationType type) {
        return switch (type) {
            case EMAIL -> user.getEmail();
            case TELEGRAM -> user.getPhoneNumber();
            case SMS -> user.getPhoneNumber();
        };
    }

    private String resolveTemplate(String body, Map<String, String> context) {
        if (context == null || context.isEmpty()) return body;
        String result = body;
        for (Map.Entry<String, String> entry : context.entrySet()) {
            result = result.replace("{{" + entry.getKey() + "}}", entry.getValue());
        }
        return result;
    }
}
