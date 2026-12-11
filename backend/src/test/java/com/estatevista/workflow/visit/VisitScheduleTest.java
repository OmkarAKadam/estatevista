package com.estatevista.workflow.visit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import com.estatevista.common.exception.ApiException;
import org.junit.jupiter.api.Test;

class VisitScheduleTest {
    private final Instant now = Instant.parse("2026-12-11T03:30:00Z");
    private final LocalDate today = LocalDate.of(2026, 12, 11);

    @Test
    void checksExactAdvanceNoticeAndMaximum() {
        assertThat(VisitService.schedule(today, LocalTime.of(11, 0), now))
                .isEqualTo(now.plusSeconds(7200));
        assertThat(VisitService.schedule(today.plusDays(30), LocalTime.of(9, 0), now))
                .isEqualTo(now.plusSeconds(30 * 86400));
        assertRejected(today, LocalTime.of(10, 59));
        assertRejected(today.minusDays(1), LocalTime.NOON);
        assertRejected(today.plusDays(30), LocalTime.of(9, 1));
    }

    @Test
    void fullVisitFitsWithinVisitingHoursAndUsesMinutePrecision() {
        LocalDate tomorrow = today.plusDays(1);
        assertThat(VisitService.schedule(tomorrow, LocalTime.of(18, 30), now))
                .isEqualTo(Instant.parse("2026-12-12T13:00:00Z"));
        assertRejected(tomorrow, LocalTime.of(8, 59));
        assertRejected(tomorrow, LocalTime.of(18, 31));
        assertRejected(tomorrow, LocalTime.of(9, 0, 1));
    }

    private void assertRejected(LocalDate date, LocalTime time) {
        assertThatThrownBy(() -> VisitService.schedule(date, time, now)).isInstanceOf(ApiException.class);
    }
}
