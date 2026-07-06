package com.notification.system.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.*;

/**
 * Кастомная аннотация для валидации канала уведомления.
 * <p>
 * Почему не @Enumerated(EnumType.STRING) + десериализация enum?
 * Стандартная десериализация Jackson в enum бросает
 * {@link org.springframework.http.converter.HttpMessageNotReadableException}
 * с неинформативным сообщением и HTTP 400 без body.
 * Кастомный валидатор даёт:
 * - человекочитаемое сообщение
 * - контролируемый HTTP 400 с JSON-телом ошибки
 * - единый формат ошибок валидации (fieldErrors в ErrorResponse)
 */
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Constraint(validatedBy = ChannelValidator.class)
public @interface ValidChannel {

    String message() default "Invalid channel. Allowed values: EMAIL, SMS, PUSH";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
