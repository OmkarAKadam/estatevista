package com.estatevista.common.validation;

import java.util.List;
import java.util.regex.Pattern;

import com.estatevista.common.exception.ApiException;
import com.estatevista.common.exception.ErrorCode;
import com.estatevista.common.response.ApiErrorResponse.FieldErrorDetail;

/** Format validation for optional contact numbers, independent of country. */
public final class PhoneNumberPolicy {

    public static final int MAX_LENGTH = 20;
    static final String FORMAT_MESSAGE =
            "must contain digits with optional spaces, hyphens, parentheses, and a leading +";

    private static final String DIGIT_GROUP = "(?:[0-9]|\\([0-9]+\\))";
    private static final Pattern FORMAT =
            Pattern.compile("\\+?" + DIGIT_GROUP + "(?:[ -]*" + DIGIT_GROUP + ")*");

    private PhoneNumberPolicy() {
    }

    static boolean hasValidFormat(String value) {
        return value == null || value.isBlank()
                || (value.length() <= MAX_LENGTH && FORMAT.matcher(value.strip()).matches());
    }

    public static String normalize(String value) {
        if (value != null && value.length() > MAX_LENGTH) {
            throw invalid("must be at most " + MAX_LENGTH + " characters");
        }
        if (!hasValidFormat(value)) {
            throw invalid(FORMAT_MESSAGE);
        }
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static ApiException invalid(String message) {
        return new ApiException(ErrorCode.VALIDATION_ERROR, ErrorCode.VALIDATION_ERROR.defaultMessage(),
                List.of(new FieldErrorDetail("phone", message)));
    }
}
