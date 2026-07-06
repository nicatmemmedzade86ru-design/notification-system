package com.notification.system.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.*;

/**
 * Валидация списка каналов (коллекция строк)
 * для массовой отправки уведомлений по нескольким каналам сразу.
 */
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Constraint(validatedBy = ChannelListValidator.class)
public @interface ValidChannelList {

    String message() default "One or more channels are invalid. Allowed: EMAIL, SMS, PUSH";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
