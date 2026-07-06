package com.notification.system.service.delivery;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Resolves the correct {@link NotificationSender} by {@link NotificationType}.
 * <p>
 * Auto-discovers all Spring-managed {@link NotificationSender} beans
 * via constructor {@link List} injection and registers them in an {@link EnumMap}.
 * <p>
 * SOLID:
 * - OCP: new channel = new {@code @Component} implementing {@link NotificationSender};
 *   registry auto-registers it without any code change.
 * - SRP: registry only resolves; it does not send.
 * - DIP: registry depends on interface, not implementations.
 */
@Slf4j
@Component
public class NotificationProviderRegistry {

    private final List<NotificationSender> senders;
    private final Map<NotificationType, NotificationSender> senderMap =
            new EnumMap<>(NotificationType.class);

    public NotificationProviderRegistry(List<NotificationSender> senders) {
        this.senders = senders;
    }

    @PostConstruct
    public void init() {
        for (NotificationSender sender : senders) {
            NotificationType type = sender.supportedType();
            NotificationSender previous = senderMap.put(type, sender);

            if (previous != null) {
                throw new IllegalStateException(
                        "Duplicate NotificationSender for type: " + type +
                        " [" + previous.getClass().getSimpleName() + " vs " +
                        sender.getClass().getSimpleName() + "]");
            }

            log.info("Registered {} for {}", sender.getClass().getSimpleName(), type);
        }
    }

    /**
     * @param type target notification type
     * @return the sender implementation
     * @throws IllegalArgumentException if no sender is registered for the type
     */
    public NotificationSender getSender(NotificationType type) {
        NotificationSender sender = senderMap.get(type);
        if (sender == null) {
            throw new IllegalArgumentException("No sender registered for type: " + type);
        }
        return sender;
    }
}
