package com.personalfinance.auth.dto;

import static java.lang.annotation.ElementType.TYPE;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import com.personalfinance.user.model.Emails;

/**
 * The password is not only whitespace and is not the e-mail, ignoring case. The message goes on the
 * {@code password} field. Put it in {@link AfterFields}, so a password that already breaks a field rule gets that
 * one message only.
 */
@Documented
@Constraint(validatedBy = NonTrivialPassword.Validator.class)
@Target(TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface NonTrivialPassword {

    String message() default "";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    /** Validated after the field constraints, and only when they pass. */
    interface AfterFields {
    }

    class Validator implements ConstraintValidator<NonTrivialPassword, RegisterRequest> {

        static final String ONLY_SPACES = "A senha não pode ter só espaços.";
        static final String SAME_AS_EMAIL = "A senha não pode ser igual ao e-mail.";

        @Override
        public boolean isValid(RegisterRequest request, ConstraintValidatorContext context) {
            var password = request.password();
            if (password == null) {
                return true;
            }
            String message = null;
            if (!password.isEmpty() && password.isBlank()) {
                message = ONLY_SPACES;
            } else if (Emails.normalize(password).equals(request.email())) {
                message = SAME_AS_EMAIL;
            }
            if (message == null) {
                return true;
            }
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(message).addPropertyNode("password").addConstraintViolation();
            return false;
        }
    }
}
