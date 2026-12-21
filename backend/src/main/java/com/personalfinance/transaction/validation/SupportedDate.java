package com.personalfinance.transaction.validation;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.time.LocalDate;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.ElementType.PARAMETER;
import static java.lang.annotation.ElementType.RECORD_COMPONENT;

/** The date is within {@link SupportedDates}. Null is valid; combine with {@code @NotNull} when required. */
@Documented
@Constraint(validatedBy = SupportedDate.Validator.class)
@Target({ FIELD, PARAMETER, RECORD_COMPONENT })
@Retention(RetentionPolicy.RUNTIME)
public @interface SupportedDate {

    String message() default "Informe uma data válida.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<SupportedDate, LocalDate> {

        @Override
        public boolean isValid(LocalDate value, ConstraintValidatorContext context) {
            return value == null || SupportedDates.contains(value);
        }
    }
}
