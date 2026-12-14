package budget.accounts.domain;

/** A withdrawal would take the balance below zero. */
public class InsufficientFundsException extends RuntimeException {

    public InsufficientFundsException(String message) {
        super(message);
    }
}
