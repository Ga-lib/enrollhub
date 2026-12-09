package dev.galib.enrollhub.enrollment;

import dev.galib.enrollhub.common.BusinessRuleException;
import dev.galib.enrollhub.common.NotFoundException;
import dev.galib.enrollhub.course.Course;
import dev.galib.enrollhub.course.CourseRepository;
import dev.galib.enrollhub.course.CourseStatus;
import dev.galib.enrollhub.enrollment.EnrollmentDtos.EnrollmentResponse;
import dev.galib.enrollhub.enrollment.EnrollmentDtos.ScheduleEntry;
import dev.galib.enrollhub.enrollment.EnrollmentDtos.TermSchedule;
import dev.galib.enrollhub.enrollment.EnrollmentDtos.Transcript;
import dev.galib.enrollhub.enrollment.EnrollmentDtos.TranscriptLine;
import dev.galib.enrollhub.security.CurrentUser;
import dev.galib.enrollhub.user.Role;
import dev.galib.enrollhub.user.User;
import dev.galib.enrollhub.user.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * All enrollment rules live here:
 * <ol>
 *   <li>the course must be OPEN</li>
 *   <li>no duplicate active enrollment, and no retaking a course already passed</li>
 *   <li>all prerequisites passed (completed with a grade above F)</li>
 *   <li>term credit limit (enrolled + waitlisted)</li>
 *   <li>no weekly time clash with the student's other courses in the term</li>
 *   <li>a free seat gives ENROLLED, otherwise WAITLISTED (first come, first served)</li>
 * </ol>
 * The course row is locked (SELECT ... FOR UPDATE) while seats are counted, so concurrent
 * requests cannot oversell the last seat.
 */
@Service
public class EnrollmentService {
    private static final Logger log = LoggerFactory.getLogger(EnrollmentService.class);
    private static final Set<EnrollmentStatus> ACTIVE = Set.of(EnrollmentStatus.ENROLLED, EnrollmentStatus.WAITLISTED);

    private final EnrollmentRepository enrollments;
    private final CourseRepository courses;
    private final UserRepository users;
    private final int maxCreditsPerTerm;

    public EnrollmentService(EnrollmentRepository enrollments, CourseRepository courses, UserRepository users,
                             @Value("${app.enrollment.max-credits-per-term:18}") int maxCreditsPerTerm) {
        this.enrollments = enrollments;
        this.courses = courses;
        this.users = users;
        this.maxCreditsPerTerm = maxCreditsPerTerm;
    }

    @Transactional
    public EnrollmentResponse enroll(Long studentId, Long courseId) {
        Course course = courses.findByIdForUpdate(courseId)
                .orElseThrow(() -> new NotFoundException("Course " + courseId + " was not found."));
        User student = users.findById(studentId)
                .orElseThrow(() -> new NotFoundException("User " + studentId + " was not found."));
        if (student.getRole() != Role.STUDENT) {
            throw new BusinessRuleException("NOT_A_STUDENT", "Only students can enroll in courses.");
        }
        if (course.getStatus() != CourseStatus.OPEN) {
            throw new BusinessRuleException("COURSE_NOT_OPEN", course.getCode() + " is not open for enrollment.");
        }
        if (enrollments.findActive(studentId, courseId, ACTIVE).isPresent()) {
            throw new BusinessRuleException("ALREADY_ENROLLED", "You are already enrolled or waitlisted in "
                    + course.getCode() + ".");
        }
        List<Long> passed = enrollments.findPassedCourseIds(studentId);
        if (passed.contains(courseId)) {
            throw new BusinessRuleException("ALREADY_PASSED", "You have already passed " + course.getCode() + ".");
        }
        List<String> missing = course.getPrerequisites().stream()
                .filter(p -> !passed.contains(p.getId()))
                .map(Course::getCode)
                .sorted()
                .toList();
        if (!missing.isEmpty()) {
            throw new BusinessRuleException("PREREQUISITES_NOT_MET",
                    "Pass " + String.join(", ", missing) + " before taking " + course.getCode() + ".");
        }

        List<Enrollment> termLoad = enrollments.findForStudentInTerm(studentId, course.getTerm(), ACTIVE);
        int credits = termLoad.stream().mapToInt(e -> e.getCourse().getCredits()).sum();
        if (credits + course.getCredits() > maxCreditsPerTerm) {
            throw new BusinessRuleException("CREDIT_LIMIT_EXCEEDED", "This would bring you to "
                    + (credits + course.getCredits()) + " credits; the limit is " + maxCreditsPerTerm + " per term.");
        }
        termLoad.stream()
                .filter(e -> e.getCourse().timeSlot().clashesWith(course.timeSlot()))
                .findFirst()
                .ifPresent(e -> {
                    throw new BusinessRuleException("SCHEDULE_CLASH", course.getCode() + " clashes with "
                            + e.getCourse().getCode() + " (" + describe(e.getCourse()) + ").");
                });

        long seatsTaken = enrollments.countByCourseIdAndStatus(courseId, EnrollmentStatus.ENROLLED);
        EnrollmentStatus status = seatsTaken < course.getCapacity() ? EnrollmentStatus.ENROLLED
                : EnrollmentStatus.WAITLISTED;
        Enrollment saved = enrollments.save(new Enrollment(student, course, status));
        log.info("Student {} {} in {} ({})", studentId, status, course.getCode(), course.getTerm());
        return toResponse(saved);
    }

    /** Drops an enrollment. If it held a seat, the first waitlisted student is promoted. */
    @Transactional
    public EnrollmentResponse drop(Long enrollmentId, CurrentUser caller) {
        Enrollment e = find(enrollmentId);
        if (!caller.isAdmin() && !e.getStudent().getId().equals(caller.id())) {
            throw new AccessDeniedException("not your enrollment");
        }
        if (!e.getStatus().isActive()) {
            throw new BusinessRuleException("NOT_ACTIVE", "Only enrolled or waitlisted courses can be dropped.");
        }
        Course course = courses.findByIdForUpdate(e.getCourse().getId()).orElseThrow();
        boolean freedSeat = e.getStatus() == EnrollmentStatus.ENROLLED;
        e.changeStatus(EnrollmentStatus.DROPPED);
        enrollments.flush();
        if (freedSeat) {
            promoteWaitlist(course);
        }
        return toResponse(e);
    }

    /** Fills free seats from the waitlist in the order students joined it. Caller must hold the course lock. */
    @Transactional
    public void promoteWaitlist(Course course) {
        long enrolled = enrollments.countByCourseIdAndStatus(course.getId(), EnrollmentStatus.ENROLLED);
        for (Enrollment next : enrollments.findWaitlist(course.getId())) {
            if (enrolled >= course.getCapacity()) {
                break;
            }
            next.changeStatus(EnrollmentStatus.ENROLLED);
            enrolled++;
            log.info("Promoted student {} from waitlist in {}", next.getStudent().getId(), course.getCode());
        }
    }

    /** Records a final grade. Only the course's instructor (or an admin) can grade. */
    @Transactional
    public EnrollmentResponse grade(Long enrollmentId, Grade grade, CurrentUser caller) {
        Enrollment e = find(enrollmentId);
        boolean isInstructor = e.getCourse().getInstructor().getId().equals(caller.id());
        if (!caller.isAdmin() && !isInstructor) {
            throw new AccessDeniedException("not the instructor of this course");
        }
        if (e.getStatus() != EnrollmentStatus.ENROLLED && e.getStatus() != EnrollmentStatus.COMPLETED) {
            throw new BusinessRuleException("NOT_GRADABLE", "Only enrolled students can be graded.");
        }
        e.complete(grade);
        return toResponse(e);
    }

    @Transactional(readOnly = true)
    public List<EnrollmentResponse> forStudent(Long studentId) {
        return enrollments.findAllForStudent(studentId).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public TermSchedule schedule(Long studentId, String term) {
        List<Enrollment> list = enrollments.findForStudentInTerm(studentId, term.toUpperCase(),
                Set.of(EnrollmentStatus.ENROLLED));
        List<ScheduleEntry> entries = list.stream()
                .map(Enrollment::getCourse)
                .sorted(Comparator.comparing((Course c) -> c.timeSlot().days().iterator().next())
                        .thenComparing(c -> c.timeSlot().start()))
                .map(c -> new ScheduleEntry(c.getCode(), c.getTitle(), c.timeSlot().days(), c.timeSlot().start(),
                        c.timeSlot().end(), c.getInstructor().getFullName()))
                .toList();
        int credits = list.stream().mapToInt(e -> e.getCourse().getCredits()).sum();
        return new TermSchedule(term.toUpperCase(), credits, entries);
    }

    @Transactional(readOnly = true)
    public Transcript transcript(Long studentId) {
        User student = users.findById(studentId)
                .orElseThrow(() -> new NotFoundException("User " + studentId + " was not found."));
        List<Enrollment> done = enrollments.findAllForStudent(studentId).stream()
                .filter(e -> e.getStatus() == EnrollmentStatus.COMPLETED && e.getGrade() != null)
                .toList();
        int attempted = done.stream().mapToInt(e -> e.getCourse().getCredits()).sum();
        double points = done.stream().mapToDouble(e -> e.getGrade().points() * e.getCourse().getCredits()).sum();
        int earned = done.stream().filter(e -> e.getGrade().isPassing())
                .mapToInt(e -> e.getCourse().getCredits()).sum();
        double gpa = attempted == 0 ? 0
                : BigDecimal.valueOf(points / attempted).setScale(2, RoundingMode.HALF_UP).doubleValue();
        List<TranscriptLine> lines = done.stream()
                .map(e -> new TranscriptLine(e.getCourse().getTerm(), e.getCourse().getCode(), e.getCourse().getTitle(),
                        e.getCourse().getCredits(), e.getGrade()))
                .toList();
        return new Transcript(student.getId(), student.getFullName(), earned, gpa, lines);
    }

    private Enrollment find(Long id) {
        return enrollments.findById(id).orElseThrow(() -> new NotFoundException("Enrollment " + id + " was not found."));
    }

    private Integer waitlistPosition(Enrollment e) {
        if (e.getStatus() != EnrollmentStatus.WAITLISTED) {
            return null;
        }
        List<Long> ids = enrollments.findWaitlist(e.getCourse().getId()).stream().map(Enrollment::getId).toList();
        return ids.indexOf(e.getId()) + 1;
    }

    EnrollmentResponse toResponse(Enrollment e) {
        Course c = e.getCourse();
        return new EnrollmentResponse(e.getId(), c.getId(), c.getCode(), c.getTitle(), c.getTerm(), c.getCredits(),
                e.getStatus(), e.getGrade(), waitlistPosition(e), e.getCreatedAt());
    }

    private static String describe(Course c) {
        String days = c.timeSlot().days().stream().sorted()
                .map(d -> d.name().substring(0, 3))
                .collect(Collectors.joining("/"));
        return days + " " + c.timeSlot().start() + "-" + c.timeSlot().end();
    }
}
