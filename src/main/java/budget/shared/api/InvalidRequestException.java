package budget.shared.api;

/** The request is malformed or fails input validation (missing field, wrong type). Maps to HTTP 400. */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
