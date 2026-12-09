package dev.galib.enrollhub.common;

/**
 * A request was valid but broke a business rule (course full, schedule clash, ...).
 * The code is stable and machine-readable, so clients can react to it.
 */
public class BusinessRuleException extends RuntimeException {
    private final String code;

    public BusinessRuleException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
