package dev.galib.enrollhub.course;

import dev.galib.enrollhub.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "courses")
public class Course {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 20)
    private String code;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(length = 2000)
    private String description;

    @Column(nullable = false)
    private int credits;

    @Column(nullable = false)
    private int capacity;

    @Column(nullable = false, length = 20)
    private String term;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "instructor_id")
    private User instructor;

    @Convert(converter = MeetingDaysConverter.class)
    @Column(name = "meeting_days", nullable = false, length = 80)
    private Set<DayOfWeek> meetingDays = EnumSet.noneOf(DayOfWeek.class);

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private CourseStatus status = CourseStatus.OPEN;

    @ManyToMany
    @JoinTable(name = "course_prerequisites",
            joinColumns = @JoinColumn(name = "course_id"),
            inverseJoinColumns = @JoinColumn(name = "prerequisite_id"))
    private Set<Course> prerequisites = new HashSet<>();

    @Version
    private long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Course() {
    }

    public Course(String code, String title, String description, int credits, int capacity, String term,
                  User instructor, TimeSlot slot) {
        this.code = code;
        this.title = title;
        this.createdAt = Instant.now();
        update(title, description, credits, capacity, term, instructor, slot);
    }

    public void update(String newTitle, String newDescription, int newCredits, int newCapacity, String newTerm,
                             User newInstructor, TimeSlot slot) {
        this.title = newTitle;
        this.description = newDescription;
        this.credits = newCredits;
        this.capacity = newCapacity;
        this.term = newTerm;
        this.instructor = newInstructor;
        this.meetingDays = EnumSet.copyOf(slot.days());
        this.startTime = slot.start();
        this.endTime = slot.end();
    }

    public TimeSlot timeSlot() {
        return new TimeSlot(meetingDays, startTime, endTime);
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public int getCredits() {
        return credits;
    }

    public int getCapacity() {
        return capacity;
    }

    public String getTerm() {
        return term;
    }

    public User getInstructor() {
        return instructor;
    }

    public CourseStatus getStatus() {
        return status;
    }

    public void setStatus(CourseStatus status) {
        this.status = status;
    }

    public Set<Course> getPrerequisites() {
        return prerequisites;
    }

    public void setPrerequisites(Set<Course> prerequisites) {
        this.prerequisites = new HashSet<>(prerequisites);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
