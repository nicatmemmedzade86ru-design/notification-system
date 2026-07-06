package com.notification.system.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Entity: NotificationTemplate
 * <p>
 * Хранит шаблоны уведомлений с поддержкой placeholder-подстановки
 * (например, "Hello {{name}}, your balance is {{amount}}").
 * <p>
 * Все шаблоны кэшируются в Redis при старте (load-on-startup).
 * Активность шаблона проверяется в сервисе перед отправкой.
 */
@Entity
@Table(name = "notification_templates", schema = "notification_service",
       uniqueConstraints = {
           @UniqueConstraint(name = "uq_templates_code_channel", columnNames = {"code", "channel"})
       })
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class NotificationTemplate {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "code", nullable = false, length = 64)
    private String code;

    @Column(name = "title", length = 255)
    private String title;

    @Column(name = "body_template", nullable = false, columnDefinition = "TEXT")
    private String bodyTemplate;

    @Column(name = "channel", nullable = false, length = 16)
    private String channel;

    @Column(name = "active", nullable = false)
    @Builder.Default
    private boolean active = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    public void normalize() {
        if (code != null) code = code.trim().toUpperCase();
        if (channel != null) channel = channel.toUpperCase();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        NotificationTemplate that = (NotificationTemplate) o;
        return id != null && Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
