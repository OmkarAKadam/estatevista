package com.estatevista.workflow;

import java.time.Instant;

import com.estatevista.common.exception.ApiException;
import com.estatevista.common.exception.ErrorCode;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

public final class WorkflowSupport {
    private WorkflowSupport() {}

    public static PageRequest page(int page, int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "Invalid page or page size (maximum 100)");
        }
        return PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
    }

    public static void dates(Instant from, Instant to) {
        if (from != null && to != null && !from.isBefore(to)) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "The end date must follow the start date");
        }
    }

    public static String text(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
