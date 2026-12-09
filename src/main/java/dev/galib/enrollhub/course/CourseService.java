package dev.galib.enrollhub.course;

import dev.galib.enrollhub.common.BusinessRuleException;
import dev.galib.enrollhub.common.NotFoundException;
import dev.galib.enrollhub.common.PageResponse;
import dev.galib.enrollhub.course.CourseDtos.CourseRequest;
import dev.galib.enrollhub.course.CourseDtos.CourseResponse;
import dev.galib.enrollhub.course.CourseDtos.InstructorRef;
import dev.galib.enrollhub.course.CourseDtos.PrerequisiteRef;
import dev.galib.enrollhub.course.CourseDtos.RosterEntry;
import dev.galib.enrollhub.course.CourseDtos.Schedule;
import dev.galib.enrollhub.enrollment.Enrollment;
import dev.galib.enrollhub.enrollment.EnrollmentRepository;
import dev.galib.enrollhub.enrollment.EnrollmentService;
import dev.galib.enrollhub.enrollment.EnrollmentStatus;
import dev.galib.enrollhub.security.CurrentUser;
import dev.galib.enrollhub.user.Role;
import dev.galib.enrollhub.user.User;
import dev.galib.enrollhub.user.UserRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CourseService {
    private final CourseRepository courses;
    private final UserRepository users;
    private final EnrollmentRepository enrollments;
    private final EnrollmentService enrollmentService;

    public CourseService(CourseRepository courses, UserRepository users, EnrollmentRepository enrollments,
                         EnrollmentService enrollmentService) {
        this.courses = courses;
        this.users = users;
        this.enrollments = enrollments;
        this.enrollmentService = enrollmentService;
    }

    @Transactional(readOnly = true)
    public PageResponse<CourseResponse> search(String term, CourseStatus status, String q, Pageable pageable) {
        return PageResponse.of(courses.findAll(CourseSpecs.filter(term, status, q), pageable).map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public CourseResponse get(Long id) {
        return toResponse(find(id));
    }

    @Transactional
    public CourseResponse create(CourseRequest req) {
        String code = req.code().toUpperCase();
        String term = req.term().toUpperCase();
        if (courses.existsByCodeIgnoreCaseAndTerm(code, term)) {
            throw new BusinessRuleException("COURSE_EXISTS", code + " is already offered in " + term + ".");
        }
        Course course = new Course(code, req.title().trim(), req.description(), req.credits(), req.capacity(), term,
                instructor(req.instructorId()), slot(req));
        course = courses.save(course);
        course.setPrerequisites(prerequisites(course, req.prerequisiteIds()));
        return toResponse(course);
    }

    @Transactional
    public CourseResponse update(Long id, CourseRequest req) {
        Course course = courses.findByIdForUpdate(id).orElseThrow(() -> notFound(id));
        long enrolled = enrollments.countByCourseIdAndStatus(id, EnrollmentStatus.ENROLLED);
        if (req.capacity() < enrolled) {
            throw new BusinessRuleException("CAPACITY_BELOW_ENROLLED",
                    "Capacity cannot be lower than the " + enrolled + " students already enrolled.");
        }
        boolean grew = req.capacity() > course.getCapacity();
        course.update(req.title().trim(), req.description(), req.credits(), req.capacity(), req.term().toUpperCase(),
                instructor(req.instructorId()), slot(req));
        course.setPrerequisites(prerequisites(course, req.prerequisiteIds()));
        if (grew) {
            enrollmentService.promoteWaitlist(course);
        }
        return toResponse(course);
    }

    @Transactional
    public CourseResponse changeStatus(Long id, CourseStatus status) {
        Course course = find(id);
        course.setStatus(status);
        return toResponse(course);
    }

    /** Courses with enrollment history are kept for transcripts; close or archive them instead. */
    @Transactional
    public void delete(Long id) {
        Course course = find(id);
        if (enrollments.existsByCourseId(id)) {
            throw new BusinessRuleException("COURSE_HAS_ENROLLMENTS",
                    "This course has enrollments. Close or archive it instead of deleting it.");
        }
        courses.delete(course);
    }

    /** Enrolled and waitlisted students. Visible to admins and to the course's own instructor. */
    @Transactional(readOnly = true)
    public List<RosterEntry> roster(Long id, CurrentUser caller) {
        Course course = find(id);
        if (!caller.isAdmin() && !course.getInstructor().getId().equals(caller.id())) {
            throw new AccessDeniedException("not the instructor of this course");
        }
        List<RosterEntry> out = new ArrayList<>();
        int position = 0;
        for (Enrollment e : enrollments.findRoster(id,
                List.of(EnrollmentStatus.ENROLLED, EnrollmentStatus.WAITLISTED, EnrollmentStatus.COMPLETED))) {
            Integer pos = e.getStatus() == EnrollmentStatus.WAITLISTED ? ++position : null;
            out.add(new RosterEntry(e.getId(), e.getStudent().getId(), e.getStudent().getFullName(),
                    e.getStudent().getEmail(), e.getStatus().name(), e.getGrade() == null ? null : e.getGrade().name(),
                    pos));
        }
        return out;
    }

    CourseResponse toResponse(Course c) {
        long enrolled = enrollments.countByCourseIdAndStatus(c.getId(), EnrollmentStatus.ENROLLED);
        long waitlisted = enrollments.countByCourseIdAndStatus(c.getId(), EnrollmentStatus.WAITLISTED);
        List<PrerequisiteRef> prereqs = c.getPrerequisites().stream()
                .sorted(Comparator.comparing(Course::getCode))
                .map(p -> new PrerequisiteRef(p.getId(), p.getCode(), p.getTitle()))
                .toList();
        TimeSlot slot = c.timeSlot();
        return new CourseResponse(c.getId(), c.getCode(), c.getTitle(), c.getDescription(), c.getCredits(), c.getTerm(),
                c.getStatus(), new InstructorRef(c.getInstructor().getId(), c.getInstructor().getFullName()),
                new Schedule(slot.days(), slot.start(), slot.end()), c.getCapacity(), enrolled, waitlisted,
                Math.max(0, c.getCapacity() - enrolled), prereqs);
    }

    private Course find(Long id) {
        return courses.findById(id).orElseThrow(() -> notFound(id));
    }

    private static NotFoundException notFound(Long id) {
        return new NotFoundException("Course " + id + " was not found.");
    }

    private User instructor(Long id) {
        User u = users.findById(id).orElseThrow(() -> new NotFoundException("User " + id + " was not found."));
        if (u.getRole() != Role.INSTRUCTOR) {
            throw new BusinessRuleException("NOT_AN_INSTRUCTOR", u.getFullName() + " is not an instructor.");
        }
        return u;
    }

    private static TimeSlot slot(CourseRequest req) {
        return new TimeSlot(req.days(), req.startTime(), req.endTime());
    }

    private Set<Course> prerequisites(Course course, Set<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Set.of();
        }
        if (course.getId() != null && ids.contains(course.getId())) {
            throw new BusinessRuleException("SELF_PREREQUISITE", "A course cannot be its own prerequisite.");
        }
        List<Course> found = courses.findAllById(ids);
        if (found.size() != ids.size()) {
            throw new NotFoundException("One or more prerequisite courses were not found.");
        }
        return new HashSet<>(found);
    }
}
