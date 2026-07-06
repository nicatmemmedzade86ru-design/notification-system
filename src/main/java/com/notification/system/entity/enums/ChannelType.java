package com.notification.system.entity.enums;

public enum ChannelType {
    EMAIL,
    SMS,
    PUSH;

    public static final String ALLOWED_VALUES = "EMAIL, SMS, PUSH";

    public static boolean isValid(String value) {
        if (value == null) return false;
        try {
            ChannelType.valueOf(value.toUpperCase());
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
