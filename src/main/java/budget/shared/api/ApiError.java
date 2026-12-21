package budget.shared.api;

/** The one error body of the whole API: {@code { "error": "<code>", "message": "<text>" }}. */
public record ApiError(String error, String message) {
}
