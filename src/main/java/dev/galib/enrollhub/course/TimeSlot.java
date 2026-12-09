package dev.galib.enrollhub.course;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Collections;
import java.util.Set;

/** Weekly meeting pattern of a course, e.g. MON+WED 10:00-11:30. */
public record TimeSlot(Set<DayOfWeek> days, LocalTime start, LocalTime end) {

    public TimeSlot {
        if (days == null || days.isEmpty()) {
            throw new IllegalArgumentException("A course needs at least one meeting day");
        }
        if (start == null || end == null || !end.isAfter(start)) {
            throw new IllegalArgumentException("End time must be after start time");
        }
    }

    /** Two slots clash when they share a day and their times overlap (touching end-to-start is fine). */
    public boolean clashesWith(TimeSlot other) {
        boolean sharedDay = !Collections.disjoint(days, other.days);
        return sharedDay && start.isBefore(other.end) && other.start.isBefore(end);
    }
}
