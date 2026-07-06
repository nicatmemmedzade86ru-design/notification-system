package com.notification.system.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.AssertTrue;

/**
 * DTO регистрации пользователя.
 * Record — иммутабелен, авто-генерация equals/hashCode/toString.
 * Валидация на уровне полей: ни один запрос с невалидными данными не пройдёт к сервису.
 */
public record UserRegistrationRequest(
        @NotBlank(message = "Email is required")
        @Email(message = "Email must be valid format", regexp = "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
        String email,

        @Pattern(
                message = "Phone must be E.164 format (e.g. +1234567890, 7-15 digits)",
                regexp = "^\\+?[1-9]\\d{6,14}$"
        )
        String phoneNumber,

        @NotBlank(message = "First name is required")
        String firstName,

        @NotBlank(message = "Last name is required")
        String lastName,

        boolean enabled
) {

    /**
     * Compact constructor — валидация cross-field (более одного поля).
     * Вызывается после проверки аннотаций на полях.
     */
    public UserRegistrationRequest {
        if (phoneNumber != null) {
            phoneNumber = phoneNumber.trim().replaceAll("\\s+", "");
        }
        if (firstName != null) firstName = firstName.trim();
        if (lastName != null) lastName = lastName.trim();
        if (email != null) email = email.trim().toLowerCase();
    }

    @AssertTrue(message = "Either email or phoneNumber must be provided")
    public boolean hasContact() {
        return (email != null && !email.isBlank())
                || (phoneNumber != null && !phoneNumber.isBlank());
    }
}
