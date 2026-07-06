package com.notification.system.validation;

import com.notification.system.entity.enums.ChannelType;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.Collection;

public class ChannelListValidator implements ConstraintValidator<ValidChannelList, Collection<String>> {

    @Override
    public boolean isValid(Collection<String> values, ConstraintValidatorContext context) {
        if (values == null || values.isEmpty()) {
            return true;
        }

        for (String value : values) {
            if (!ChannelType.isValid(value)) {
                context.disableDefaultConstraintViolation();
                context.buildConstraintViolationWithTemplate(
                        "'%s' is not a valid channel. Allowed: %s"
                                .formatted(value, ChannelType.ALLOWED_VALUES)
                ).addConstraintViolation();
                return false;
            }
        }
        return true;
    }
}
