package dev.galib.enrollhub.course;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.EnumSet;
import org.junit.jupiter.api.Test;

class TimeSlotTest {

    private static TimeSlot slot(EnumSet<DayOfWeek> days, String start, String end) {
        return new TimeSlot(days, LocalTime.parse(start), LocalTime.parse(end));
    }

    @Test
    void overlappingTimesOnASharedDayClash() {
        TimeSlot a = slot(EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), "10:00", "11:30");
        TimeSlot b = slot(EnumSet.of(DayOfWeek.WEDNESDAY), "11:00", "12:00");
        assertThat(a.clashesWith(b)).isTrue();
        assertThat(b.clashesWith(a)).isTrue();
    }

    @Test
    void sameTimeOnDifferentDaysDoesNotClash() {
        TimeSlot a = slot(EnumSet.of(DayOfWeek.MONDAY), "10:00", "11:30");
        TimeSlot b = slot(EnumSet.of(DayOfWeek.TUESDAY), "10:00", "11:30");
        assertThat(a.clashesWith(b)).isFalse();
    }

    @Test
    void backToBackClassesDoNotClash() {
        TimeSlot a = slot(EnumSet.of(DayOfWeek.MONDAY), "10:00", "11:30");
        TimeSlot b = slot(EnumSet.of(DayOfWeek.MONDAY), "11:30", "13:00");
        assertThat(a.clashesWith(b)).isFalse();
    }

    @Test
    void invalidSlotsAreRejected() {
        assertThatThrownBy(() -> slot(EnumSet.noneOf(DayOfWeek.class), "10:00", "11:00"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> slot(EnumSet.of(DayOfWeek.MONDAY), "11:00", "10:00"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
