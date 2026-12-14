package budget.shared.domain;

/** The stream moved past the version the caller loaded; nothing was stored. Reload and retry. */
public class ConcurrencyConflictException extends RuntimeException {

    public ConcurrencyConflictException(String message) {
        super(message);
    }

    public ConcurrencyConflictException(String message, Throwable cause) {
        super(message, cause);
    }
}
