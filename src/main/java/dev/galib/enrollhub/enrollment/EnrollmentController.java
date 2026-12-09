package dev.galib.enrollhub.enrollment;

import dev.galib.enrollhub.enrollment.EnrollmentDtos.EnrollmentResponse;
import dev.galib.enrollhub.enrollment.EnrollmentDtos.GradeRequest;
import dev.galib.enrollhub.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/enrollments")
@Tag(name = "Enrollments", description = "Drop courses and record grades")
public class EnrollmentController {
    private final EnrollmentService enrollments;

    public EnrollmentController(EnrollmentService enrollments) {
        this.enrollments = enrollments;
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Drop a course (the student, or an admin). The next waitlisted student gets the seat.")
    public EnrollmentResponse drop(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return enrollments.drop(id, CurrentUser.from(jwt));
    }

    @PutMapping("/{id}/grade")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTRUCTOR')")
    @Operation(summary = "Record a final grade (the course's instructor, or an admin)")
    public EnrollmentResponse grade(@PathVariable Long id, @Valid @RequestBody GradeRequest request,
                                    @AuthenticationPrincipal Jwt jwt) {
        return enrollments.grade(id, request.grade(), CurrentUser.from(jwt));
    }
}
