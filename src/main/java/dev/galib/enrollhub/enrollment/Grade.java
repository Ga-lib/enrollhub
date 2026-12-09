package dev.galib.enrollhub.enrollment;

/** Letter grades with grade points on a 4.0 scale. F does not satisfy prerequisites. */
public enum Grade {
    A(4.0), B(3.0), C(2.0), D(1.0), F(0.0);

    private final double points;

    Grade(double points) {
        this.points = points;
    }

    public double points() {
        return points;
    }

    public boolean isPassing() {
        return this != F;
    }
}
