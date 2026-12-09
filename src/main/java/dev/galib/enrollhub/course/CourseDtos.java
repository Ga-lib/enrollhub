package dev.galib.enrollhub.course;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

public final class CourseDtos {

    private CourseDtos() {
    }

    public record CourseRequest(
            @NotBlank @Pattern(regexp = "^[A-Z]{2,5}\\d{3}[A-Z]?$", message = "must look like CSE215 or MAT120L")
            @Schema(example = "CSE311") String code,
            @NotBlank @Size(max = 150) @Schema(example = "Database Systems") String title,
            @Size(max = 2000) String description,
            @Min(1) @Max(6) @Schema(example = "3") int credits,
            @Min(1) @Max(500) @Schema(example = "40") int capacity,
            @NotBlank @Pattern(regexp = "^\\d{4}-(SPRING|SUMMER|FALL)$", message = "must look like 2027-SPRING")
            @Schema(example = "2027-SPRING") String term,
            @NotNull @Schema(example = "2") Long instructorId,
            @NotEmpty @Schema(example = "[\"MONDAY\", \"WEDNESDAY\"]") Set<DayOfWeek> days,
            @NotNull @Schema(type = "string", example = "10:00") LocalTime startTime,
            @NotNull @Schema(type = "string", example = "11:30") LocalTime endTime,
            Set<Long> prerequisiteIds) {
    }

    public record StatusRequest(@NotNull CourseStatus status) {
    }

    public record Schedule(Set<DayOfWeek> days, LocalTime start, LocalTime end) {
    }

    public record InstructorRef(Long id, String name) {
    }

    public record PrerequisiteRef(Long id, String code, String title) {
    }

    public record CourseResponse(Long id, String code, String title, String description, int credits, String term,
                                 CourseStatus status, InstructorRef instructor, Schedule schedule, int capacity,
                                 long enrolled, long waitlisted, long seatsLeft, List<PrerequisiteRef> prerequisites) {
    }

    public record RosterEntry(Long enrollmentId, Long studentId, String studentName, String email, String status,
                              String grade, Integer waitlistPosition) {
    }
}
