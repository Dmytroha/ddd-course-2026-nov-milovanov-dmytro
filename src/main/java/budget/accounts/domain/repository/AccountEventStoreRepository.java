package budget.accounts.domain.repository;

import budget.accounts.domain.AccountId;
import budget.shared.domain.DomainEvent;
import budget.shared.domain.StoredEvent;
import java.util.List;

/** Append-only event store for Account streams. Speaks domain language only. */
public interface AccountEventStoreRepository {

    /**
     * Appends new events, numbered expectedVersion+1, expectedVersion+2, ...
     *
     * @param expectedVersion the loaded version of the aggregate the events came from (0 for a new account)
     * @throws budget.shared.domain.ConcurrencyConflictException if the stream is no longer at expectedVersion;
     *         nothing is stored
     */
    List<StoredEvent> saveEvents(AccountId accountId, List<? extends DomainEvent> newEvents, long expectedVersion);

    /** The account's events ordered by sequence number (empty if the account does not exist). */
    List<StoredEvent> loadEvents(AccountId accountId);
}
