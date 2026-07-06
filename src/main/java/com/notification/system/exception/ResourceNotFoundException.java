package com.notification.system.exception;

import java.util.UUID;

public class ResourceNotFoundException extends RuntimeException {

    private ResourceNotFoundException(String message) {
        super(message);
    }

    public static ResourceNotFoundException forUser(UUID userId) {
        return new ResourceNotFoundException("User not found: " + userId);
    }

    public static ResourceNotFoundException forTemplate(String code) {
        return new ResourceNotFoundException("Template not found: " + code);
    }

    public static ResourceNotFoundException forLog(UUID logId) {
        return new ResourceNotFoundException("Notification log not found: " + logId);
    }
}
