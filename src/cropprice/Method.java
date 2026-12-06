package cropprice;

/** Forecast methods, in the priority order fixed by the blueprint (section 7.4). */
public enum Method {
    NAIVE("Naive baseline"),
    MOVING_AVERAGE("Moving average"),
    LINEAR_REGRESSION("Linear regression");

    private final String label;

    Method(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
