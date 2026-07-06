package com.notification.system.exception;

/**
 * Domain exception: запрашиваемая сущность не найдена.
 * <p>
 * Отдельный класс от ResourceNotFoundException для того, чтобы
 * в ErrorHandler Kafka можно было различать retryable vs not-retryable.
 */
public class EntityNotFoundException extends RuntimeException {

    public EntityNotFoundException(String entityType, Object id) {
        super("%s not found: %s".formatted(entityType, id));
    }

    public static EntityNotFoundException user(Object id) {
        return new EntityNotFoundException("User", id);
    }

    public static EntityNotFoundException template(String code, String channel) {
        return new EntityNotFoundException("NotificationTemplate", code + "@" + channel);
    }
}
