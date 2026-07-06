package com.notification.system.validation;

import com.notification.system.entity.enums.ChannelType;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/**
 * Валидатор для {@link ValidChannel}.
 * <p>
 * Принимает null — null считаем валидным (для опциональных полей).
 * Ответственность за обязательность — на @NotNull.
 */
public class ChannelValidator implements ConstraintValidator<ValidChannel, String> {

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        // null — допустим (используй @NotNull если поле обязательно)
        if (value == null) {
            return true;
        }

        boolean valid = ChannelType.isValid(value);

        if (!valid) {
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(
                    "Invalid channel '%s'. Allowed values: %s"
                            .formatted(value, ChannelType.ALLOWED_VALUES)
            ).addConstraintViolation();
        }

        return valid;
    }
}
