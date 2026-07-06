package com.notification.system.service.delivery;

public enum NotificationType {
    EMAIL,
    TELEGRAM,
    SMS;

    public static final String ALLOWED = "EMAIL, TELEGRAM, SMS";
}
