package dev.galib.enrollhub.course;

import org.springframework.data.jpa.domain.Specification;

/** Optional filters for the course catalogue, combined only when present. */
final class CourseSpecs {

    private CourseSpecs() {
    }

    static Specification<Course> filter(String term, CourseStatus status, String q) {
        Specification<Course> spec = Specification.where(null);
        if (term != null && !term.isBlank()) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("term"), term.trim().toUpperCase()));
        }
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (q != null && !q.isBlank()) {
            String like = "%" + q.trim().toLowerCase() + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("code")), like),
                    cb.like(cb.lower(root.get("title")), like)));
        }
        return spec;
    }
}
