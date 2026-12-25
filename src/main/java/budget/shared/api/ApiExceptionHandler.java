package budget.shared.api;

import budget.accounts.domain.AccountNotFoundException;
import budget.accounts.domain.InsufficientFundsException;
import budget.budgets.domain.BudgetNotFoundException;
import budget.shared.domain.ConcurrencyConflictException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * The single error-to-HTTP mapping of the API (course error convention). Later bounded contexts add their
 * exceptions here instead of creating their own mapping.
 * <ul>
 *   <li>400 malformed request / failed input validation</li>
 *   <li>404 the aggregate does not exist</li>
 *   <li>409 concurrency conflict (expectedVersion check failed)</li>
 *   <li>422 business-rule violation raised by the domain</li>
 * </ul>
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler({InvalidRequestException.class, HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class})
    ResponseEntity<ApiError> badRequest(Exception e) {
        String message = e instanceof InvalidRequestException ? e.getMessage() : "Malformed request";
        return body(HttpStatus.BAD_REQUEST, "invalid-request", message);
    }

    @ExceptionHandler(AccountNotFoundException.class)
    ResponseEntity<ApiError> accountNotFound(AccountNotFoundException e) {
        return body(HttpStatus.NOT_FOUND, "account-not-found", e.getMessage());
    }

    @ExceptionHandler(BudgetNotFoundException.class)
    ResponseEntity<ApiError> budgetNotFound(BudgetNotFoundException e) {
        return body(HttpStatus.NOT_FOUND, "budget-not-found", e.getMessage());
    }

    @ExceptionHandler(ConcurrencyConflictException.class)
    ResponseEntity<ApiError> conflict(ConcurrencyConflictException e) {
        return body(HttpStatus.CONFLICT, "concurrency-conflict", e.getMessage());
    }

    @ExceptionHandler(InsufficientFundsException.class)
    ResponseEntity<ApiError> insufficientFunds(InsufficientFundsException e) {
        return body(HttpStatus.UNPROCESSABLE_CONTENT, "insufficient-funds", "Insufficient balance: " + e.getMessage());
    }

    /** Domain invariants (non-positive amount, negative initial deposit) are raised as IllegalArgumentException. */
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ApiError> invariantViolated(IllegalArgumentException e) {
        return body(HttpStatus.UNPROCESSABLE_CONTENT, "business-rule-violation", e.getMessage());
    }

    private static ResponseEntity<ApiError> body(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(new ApiError(code, message));
    }
}
