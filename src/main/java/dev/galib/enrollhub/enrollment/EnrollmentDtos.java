package dev.galib.enrollhub.enrollment;

import jakarta.validation.constraints.NotNull;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

public final class EnrollmentDtos {

    private EnrollmentDtos() {
    }

    public record EnrollmentResponse(Long id, Long courseId, String courseCode, String courseTitle, String term,
                                     int credits, EnrollmentStatus status, Grade grade, Integer waitlistPosition,
                                     Instant createdAt) {
    }

    public record GradeRequest(@NotNull Grade grade) {
    }

    public record ScheduleEntry(String courseCode, String courseTitle, Set<DayOfWeek> days, LocalTime start,
                                LocalTime end, String instructor) {
    }

    public record TermSchedule(String term, int credits, List<ScheduleEntry> courses) {
    }

    public record TranscriptLine(String term, String courseCode, String courseTitle, int credits, Grade grade) {
    }

    /** GPA is credit-weighted over completed courses (F counts as 0.0). */
    public record Transcript(Long studentId, String studentName, int creditsEarned, double gpa,
                             List<TranscriptLine> courses) {
    }
}
