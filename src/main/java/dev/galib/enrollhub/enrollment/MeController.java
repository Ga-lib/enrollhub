package dev.galib.enrollhub.enrollment;

import dev.galib.enrollhub.enrollment.EnrollmentDtos.EnrollmentResponse;
import dev.galib.enrollhub.enrollment.EnrollmentDtos.TermSchedule;
import dev.galib.enrollhub.enrollment.EnrollmentDtos.Transcript;
import dev.galib.enrollhub.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/me")
@Tag(name = "Me", description = "The signed-in student's enrollments, timetable and transcript")
@PreAuthorize("hasRole('STUDENT')")
public class MeController {
    private final EnrollmentService enrollments;

    public MeController(EnrollmentService enrollments) {
        this.enrollments = enrollments;
    }

    @GetMapping("/enrollments")
    @Operation(summary = "All my enrollments, newest term first")
    public List<EnrollmentResponse> myEnrollments(@AuthenticationPrincipal Jwt jwt) {
        return enrollments.forStudent(CurrentUser.from(jwt).id());
    }

    @GetMapping("/schedule")
    @Operation(summary = "My weekly timetable for a term")
    public TermSchedule schedule(@Parameter(example = "2027-SPRING") @RequestParam String term,
                                 @AuthenticationPrincipal Jwt jwt) {
        return enrollments.schedule(CurrentUser.from(jwt).id(), term);
    }

    @GetMapping("/transcript")
    @Operation(summary = "Completed courses, credits earned and GPA")
    public Transcript transcript(@AuthenticationPrincipal Jwt jwt) {
        return enrollments.transcript(CurrentUser.from(jwt).id());
    }
}
