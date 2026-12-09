package com.estatevista.common.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.estatevista.admin.dto.CreateManagedAccountRequest;
import com.estatevista.admin.dto.UpdateManagedAccountRequest;
import com.estatevista.auth.dto.RegisterRequest;
import com.estatevista.common.exception.ApiException;
import com.estatevista.common.exception.ErrorCode;
import com.estatevista.user.dto.UpdateProfileRequest;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class PhoneNumberPolicyTest {

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "020 1234-5678", "+1 (202) 555-0123", " 0123 ", "12345678901234567890"})
    void optionalLocalInternationalAndBoundaryValuesAreAccepted(String phone) {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            assertThat(factory.getValidator().validateValue(RegisterRequest.class, "phone", phone)).isEmpty();
        }
        assertThat(PhoneNumberPolicy.normalize(phone))
                .isEqualTo(phone == null || phone.isBlank() ? null : phone.strip());
    }

    @ParameterizedTest
    @ValueSource(strings = {"1-800-FLOWERS", "++1234", "(123", "123/456", "123\t456",
            "---", "１２３", "123456789012345678901"})
    void allPhoneDtosAndTheServicePolicyRejectTheSameInvalidValues(String phone) {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            for (Class<?> requestType : new Class<?>[] {
                    RegisterRequest.class, CreateManagedAccountRequest.class,
                    UpdateManagedAccountRequest.class, UpdateProfileRequest.class
            }) {
                assertThat(factory.getValidator().validateValue(requestType, "phone", phone)).hasSize(1);
            }
        }
        assertThatExceptionOfType(ApiException.class)
                .isThrownBy(() -> PhoneNumberPolicy.normalize(phone))
                .satisfies(error -> {
                    assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                    assertThat(error.getDetails()).anyMatch(detail -> detail.field().equals("phone"));
                });
    }
}
