package dev.galib.enrollhub.course;

import dev.galib.enrollhub.common.PageResponse;
import dev.galib.enrollhub.course.CourseDtos.CourseRequest;
import dev.galib.enrollhub.course.CourseDtos.CourseResponse;
import dev.galib.enrollhub.course.CourseDtos.RosterEntry;
import dev.galib.enrollhub.course.CourseDtos.StatusRequest;
import dev.galib.enrollhub.enrollment.EnrollmentDtos.EnrollmentResponse;
import dev.galib.enrollhub.enrollment.EnrollmentService;
import dev.galib.enrollhub.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/courses")
@Tag(name = "Courses", description = "Catalogue (public) and course management (admin)")
public class CourseController {
    private final CourseService courses;
    private final EnrollmentService enrollments;

    public CourseController(CourseService courses, EnrollmentService enrollments) {
        this.courses = courses;
        this.enrollments = enrollments;
    }

    @GetMapping
    @SecurityRequirements
    @Operation(summary = "Search the course catalogue (no login needed)")
    public PageResponse<CourseResponse> search(
            @Parameter(example = "2027-SPRING") @RequestParam(required = false) String term,
            @RequestParam(required = false) CourseStatus status,
            @Parameter(description = "Matches code or title") @RequestParam(required = false) String q,
            @ParameterObject @PageableDefault(size = 20, sort = "code", direction = Sort.Direction.ASC) Pageable pageable) {
        return courses.search(term, status, q, pageable);
    }

    @GetMapping("/{id}")
    @SecurityRequirements
    @Operation(summary = "Course details with live seat counts")
    public CourseResponse get(@PathVariable Long id) {
        return courses.get(id);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Create a course (admin)")
    public ResponseEntity<CourseResponse> create(@Valid @RequestBody CourseRequest request) {
        CourseResponse created = courses.create(request);
        return ResponseEntity.created(URI.create("/api/courses/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update a course (admin). Raising capacity promotes waitlisted students.")
    public CourseResponse update(@PathVariable Long id, @Valid @RequestBody CourseRequest request) {
        return courses.update(id, request);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Open, close or archive a course (admin)")
    public CourseResponse changeStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest request) {
        return courses.changeStatus(id, request.status());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a course without enrollments (admin)")
    public void delete(@PathVariable Long id) {
        courses.delete(id);
    }

    @GetMapping("/{id}/roster")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTRUCTOR')")
    @Operation(summary = "Enrolled and waitlisted students (admin, or the course's instructor)")
    public List<RosterEntry> roster(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return courses.roster(id, CurrentUser.from(jwt));
    }

    @PostMapping("/{id}/enrollments")
    @PreAuthorize("hasRole('STUDENT')")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Enroll yourself (student). Returns WAITLISTED when the course is full.")
    public EnrollmentResponse enroll(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return enrollments.enroll(CurrentUser.from(jwt).id(), id);
    }
}
