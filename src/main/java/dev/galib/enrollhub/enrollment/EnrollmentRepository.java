package dev.galib.enrollhub.enrollment;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {

    long countByCourseIdAndStatus(Long courseId, EnrollmentStatus status);

    /** Seats in use: enrolled students plus those already graded (they stay in the course for the term). */
    @Query("""
            select count(e) from Enrollment e where e.course.id = :courseId
              and e.status in (dev.galib.enrollhub.enrollment.EnrollmentStatus.ENROLLED,
                               dev.galib.enrollhub.enrollment.EnrollmentStatus.COMPLETED)
            """)
    long countSeatsTaken(@Param("courseId") Long courseId);

    boolean existsByCourseId(Long courseId);

    @Query("""
            select e from Enrollment e join fetch e.course c join fetch c.instructor
            where e.student.id = :studentId order by c.term desc, c.code
            """)
    List<Enrollment> findAllForStudent(@Param("studentId") Long studentId);

    @Query("""
            select e from Enrollment e join fetch e.course c
            where e.student.id = :studentId and c.term = :term and e.status in :statuses
            """)
    List<Enrollment> findForStudentInTerm(@Param("studentId") Long studentId, @Param("term") String term,
                                          @Param("statuses") Collection<EnrollmentStatus> statuses);

    @Query("""
            select e from Enrollment e
            where e.student.id = :studentId and e.course.id = :courseId and e.status in :statuses
            """)
    Optional<Enrollment> findActive(@Param("studentId") Long studentId, @Param("courseId") Long courseId,
                                    @Param("statuses") Collection<EnrollmentStatus> statuses);

    /** Courses this student has passed (completed with a passing grade). */
    @Query("""
            select e.course.id from Enrollment e
            where e.student.id = :studentId and e.status = dev.galib.enrollhub.enrollment.EnrollmentStatus.COMPLETED
              and e.grade <> dev.galib.enrollhub.enrollment.Grade.F
            """)
    List<Long> findPassedCourseIds(@Param("studentId") Long studentId);

    @Query("""
            select e from Enrollment e join fetch e.student
            where e.course.id = :courseId and e.status in :statuses
            order by e.status, e.createdAt
            """)
    List<Enrollment> findRoster(@Param("courseId") Long courseId,
                                @Param("statuses") Collection<EnrollmentStatus> statuses);

    /** Oldest waitlisted enrollments first (FIFO). */
    @Query("""
            select e from Enrollment e join fetch e.student
            where e.course.id = :courseId and e.status = dev.galib.enrollhub.enrollment.EnrollmentStatus.WAITLISTED
            order by e.createdAt, e.id
            """)
    List<Enrollment> findWaitlist(@Param("courseId") Long courseId);
}
