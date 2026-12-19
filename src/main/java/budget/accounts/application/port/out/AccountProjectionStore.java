package budget.accounts.application.port.out;

import budget.accounts.domain.AccountId;
import budget.shared.domain.Money;
import budget.shared.domain.UserId;
import java.time.Instant;

/**
 * Write port of the accounts read model. Only the projection handler uses it.
 * Both operations must be idempotent and atomic (the "already applied?" decision and the change happen together).
 */
public interface AccountProjectionStore {

    /** Inserts the row for a new account; does nothing (and does not throw) if the row already exists. */
    void insertIfAbsent(AccountId id, UserId owner, Money balance, Instant createdDate, long sequenceNumber);

    /**
     * Adds {@code delta} to the balance and records {@code sequenceNumber}, but only if
     * {@code sequenceNumber} is strictly greater than the sequence number already applied to the row.
     */
    void applyIfNewer(AccountId id, Money delta, long sequenceNumber);
}
