package com.notification.system.service.delivery;

/**
 * Strategy interface for delivering notifications via third-party channels.
 * <p>
 * Each implementation encapsulates one delivery channel (OCP).
 * DI injects all implementations into {@link NotificationProviderRegistry}.
 */
public interface NotificationSender {

    void send(NotificationDto notification) throws Exception;

    NotificationType supportedType();
}
