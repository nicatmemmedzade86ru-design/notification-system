package com.notification.system.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Entity: NotificationLog
 * <p>
 * Аудит-логи отправки. Каждая запись — одна попытка отправки уведомления.
 * Партиционируется в БД по created_at (месячно).
 * <p>
 * Связь с User — {@code @ManyToOne(fetch = LAZY)} — не загружать User
 * при чтении логов. Связь с Template — по коду (денормализовано),
 * чтобы лог пережил мягкое удаление шаблона.
 * <p>
 * Security: error_message хранит только текст ошибки внешнего API,
 * НИКОГДА — стектрейс или внутренние данные инфраструктуры.
 */
@Entity
@Table(name = "notification_logs", schema = "notification_service")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class NotificationLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, foreignKey = @ForeignKey(name = "fk_logs_user"))
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "template_id", nullable = false, foreignKey = @ForeignKey(name = "fk_logs_template"))
    private NotificationTemplate template;

    /**
     * Денормализованное поле: code шаблона на момент отправки.
     * Позволяет идентифицировать шаблон даже после его удаления.
     */
    @Column(name = "template_code", nullable = false, length = 64)
    private String templateCode;

    @Column(name = "channel", nullable = false, length = 16)
    private String channel;

    /**
     * ENUM хранится как VARCHAR в БД (совместимость с нашей DDL).
     * Hibernate {@code @Enumerated(STRING)} — стандартный подход.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private NotificationStatusEnum status;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "provider_response", columnDefinition = "TEXT")
    private String providerResponse;

    @Column(name = "retry_count", nullable = false)
    @Builder.Default
    private int retryCount = 0;

    @Column(name = "priority", nullable = false)
    @Builder.Default
    private int priority = 5;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /**
     * Внутренний enum уровня приложения.
     * Маппится в VARCHAR в БД — не native pg_enum (гибкость миграций).
     */
    public enum NotificationStatusEnum {
        PENDING,
        IN_PROGRESS,
        SENT,
        FAILED
    }

    @PrePersist
    @PreUpdate
    public void normalize() {
        if (templateCode != null) templateCode = templateCode.toUpperCase();
        if (template != null && templateCode == null) {
            templateCode = template.getCode();
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        NotificationLog that = (NotificationLog) o;
        return id != null && Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
