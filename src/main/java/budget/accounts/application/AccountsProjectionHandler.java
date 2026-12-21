package budget.accounts.application;

import budget.accounts.application.port.out.AccountProjectionStore;
import budget.accounts.domain.event.AccountOpened;
import budget.accounts.domain.event.MoneyDeposited;
import budget.accounts.domain.event.MoneyWithdrawn;
import budget.shared.domain.Money;
import budget.shared.domain.StoredEvent;
import org.springframework.stereotype.Component;

/**
 * Projection event handler: the only path through which data enters the accounts read model.
 * It decides WHAT the read model must look like for each event and writes it through the
 * {@link AccountProjectionStore} port. It reads neither the aggregate nor the event store.
 *
 * <p>Idempotency: every stored event carries its position in the account's stream
 * ({@code sequenceNumber}) and the row remembers the last position applied ({@code last_sequence_number}).
 * AccountOpened is an insert that is ignored if the row exists (INSERT ... ON CONFLICT DO NOTHING).
 * MoneyDeposited / MoneyWithdrawn are applied only if their sequence number is strictly greater than the
 * row's, in one atomic UPDATE ... WHERE last_sequence_number &lt; :sequenceNumber, so a re-delivered event
 * is a no-op (no double-count), a not-yet-applied later event still applies, and the projection can be
 * rebuilt by replaying the event stream. It protects against duplicate delivery (broker redelivery, replay).
 */
@Component
public class AccountsProjectionHandler {

    private final AccountProjectionStore store;

    public AccountsProjectionHandler(AccountProjectionStore store) {
        this.store = store;
    }

    public void on(StoredEvent stored) {
        switch (stored.event()) {
            case AccountOpened e -> store.insertIfAbsent(
                    e.accountId(), e.ownerId(), e.initialAmount(), stored.occurredAt(), stored.sequenceNumber());
            case MoneyDeposited e -> store.applyIfNewer(e.accountId(), e.amount(), stored.sequenceNumber());
            case MoneyWithdrawn e ->
                    store.applyIfNewer(e.accountId(), Money.ZERO.subtract(e.amount()), stored.sequenceNumber());
            default -> {
                // Not an account event this projection cares about.
            }
        }
    }
}
