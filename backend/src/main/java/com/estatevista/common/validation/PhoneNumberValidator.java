package com.estatevista.common.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public final class PhoneNumberValidator implements ConstraintValidator<ValidPhoneNumber, String> {
    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        // The request's @Size constraint provides the length error.
        return value != null && value.length() > PhoneNumberPolicy.MAX_LENGTH
                || PhoneNumberPolicy.hasValidFormat(value);
    }
}
