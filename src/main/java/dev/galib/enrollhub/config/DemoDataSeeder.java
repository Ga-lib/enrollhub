package dev.galib.enrollhub.config;

import dev.galib.enrollhub.course.Course;
import dev.galib.enrollhub.course.CourseRepository;
import dev.galib.enrollhub.course.CourseStatus;
import dev.galib.enrollhub.course.TimeSlot;
import dev.galib.enrollhub.enrollment.Enrollment;
import dev.galib.enrollhub.enrollment.EnrollmentRepository;
import dev.galib.enrollhub.enrollment.EnrollmentStatus;
import dev.galib.enrollhub.enrollment.Grade;
import dev.galib.enrollhub.user.Role;
import dev.galib.enrollhub.user.User;
import dev.galib.enrollhub.user.UserRepository;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Loads demo accounts, courses and history into an empty database (app.seed-demo-data=true). */
@Component
@ConditionalOnProperty(name = "app.seed-demo-data", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);
    private static final DayOfWeek MON = DayOfWeek.MONDAY;
    private static final DayOfWeek TUE = DayOfWeek.TUESDAY;
    private static final DayOfWeek WED = DayOfWeek.WEDNESDAY;
    private static final DayOfWeek THU = DayOfWeek.THURSDAY;
    private static final DayOfWeek SUN = DayOfWeek.SUNDAY;

    private final UserRepository users;
    private final CourseRepository courses;
    private final EnrollmentRepository enrollments;
    private final PasswordEncoder encoder;

    public DemoDataSeeder(UserRepository users, CourseRepository courses, EnrollmentRepository enrollments,
                          PasswordEncoder encoder) {
        this.users = users;
        this.courses = courses;
        this.enrollments = enrollments;
        this.encoder = encoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.count() > 0) {
            return;
        }
        user("admin@enrollhub.dev", "Admin#123", "Sara Rahman", Role.ADMIN);
        User hasan = user("instructor@enrollhub.dev", "Teach#123", "Dr. Mahmud Hasan", Role.INSTRUCTOR);
        User lena = user("lena.fischer@enrollhub.dev", "Teach#123", "Dr. Lena Fischer", Role.INSTRUCTOR);
        User nadia = user("student@enrollhub.dev", "Student#123", "Nadia Karim", Role.STUDENT);
        User arif = user("arif@enrollhub.dev", "Student#123", "Arif Chowdhury", Role.STUDENT);
        User mei = user("mei@enrollhub.dev", "Student#123", "Mei Lin", Role.STUDENT);
        User omar = user("omar@enrollhub.dev", "Student#123", "Omar Haddad", Role.STUDENT);

        // last term: finished courses with grades
        Course cse115 = course("CSE115", "Programming Language I", 3, 40, "2026-FALL", hasan,
                EnumSet.of(SUN, TUE), "08:00", "09:30", CourseStatus.ARCHIVED, Set.of());
        Course mat120 = course("MAT120", "Calculus and Analytic Geometry", 3, 40, "2026-FALL", lena,
                EnumSet.of(MON, WED), "10:00", "11:30", CourseStatus.ARCHIVED, Set.of());
        graded(nadia, cse115, Grade.A);
        graded(nadia, mat120, Grade.B);
        graded(arif, cse115, Grade.B);
        graded(arif, mat120, Grade.F);
        graded(mei, cse115, Grade.A);

        // this term: open for enrollment
        Course cse215 = course("CSE215", "Programming Language II", 3, 35, "2027-SPRING", hasan,
                EnumSet.of(SUN, TUE), "10:00", "11:30", CourseStatus.OPEN, Set.of(cse115));
        Course cse225 = course("CSE225", "Data Structures and Algorithms", 3, 3, "2027-SPRING", hasan,
                EnumSet.of(MON, WED), "13:00", "14:30", CourseStatus.OPEN, Set.of(cse115));
        course("CSE311", "Database Systems", 3, 30, "2027-SPRING", lena,
                EnumSet.of(SUN, TUE), "13:00", "14:30", CourseStatus.OPEN, Set.of(cse225));
        course("MAT250", "Linear Algebra", 3, 40, "2027-SPRING", lena,
                EnumSet.of(MON, WED), "10:00", "11:30", CourseStatus.OPEN, Set.of(mat120));
        course("ENG102", "Academic Writing", 3, 30, "2027-SPRING", lena,
                EnumSet.of(MON, WED), "13:30", "15:00", CourseStatus.OPEN, Set.of());
        course("PHY107", "Physics I", 4, 45, "2027-SPRING", hasan,
                EnumSet.of(THU), "09:00", "12:00", CourseStatus.CLOSED, Set.of());

        // CSE225 has 3 seats: fill them so the next student is waitlisted
        enrollments.save(new Enrollment(arif, cse225, EnrollmentStatus.ENROLLED));
        enrollments.save(new Enrollment(mei, cse225, EnrollmentStatus.ENROLLED));
        enrollments.save(new Enrollment(omar, cse225, EnrollmentStatus.ENROLLED));
        enrollments.save(new Enrollment(mei, cse215, EnrollmentStatus.ENROLLED));
        log.info("Demo data loaded: admin@enrollhub.dev / Admin#123, student@enrollhub.dev / Student#123, "
                + "instructor@enrollhub.dev / Teach#123");
    }

    private User user(String email, String password, String name, Role role) {
        return users.save(new User(email, encoder.encode(password), name, role));
    }

    private Course course(String code, String title, int credits, int capacity, String term, User instructor,
                          Set<DayOfWeek> days, String start, String end, CourseStatus status, Set<Course> prereqs) {
        Course c = new Course(code, title, null, credits, capacity, term, instructor,
                new TimeSlot(days, LocalTime.parse(start), LocalTime.parse(end)));
        c.setStatus(status);
        c.setPrerequisites(prereqs);
        return courses.save(c);
    }

    private void graded(User student, Course course, Grade grade) {
        Enrollment e = new Enrollment(student, course, EnrollmentStatus.ENROLLED);
        e.complete(grade);
        enrollments.save(e);
    }
}
