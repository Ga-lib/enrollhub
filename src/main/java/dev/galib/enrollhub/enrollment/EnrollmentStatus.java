package dev.galib.enrollhub.enrollment;

public enum EnrollmentStatus {
    /** Holds a seat. */
    ENROLLED,
    /** Course was full; promoted automatically (first come, first served) when a seat frees up. */
    WAITLISTED,
    DROPPED,
    /** Finished with a grade. */
    COMPLETED;

    public boolean isActive() {
        return this == ENROLLED || this == WAITLISTED;
    }
}
