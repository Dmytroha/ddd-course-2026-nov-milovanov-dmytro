package budget.accounts.infrastructure.persistence;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

/**
 * Query-side store of accounts_projection. Not the event store repository: it is used only by
 * {@link AccountProjectionAdapter}, never by the application layer and never by the command side.
 */
public interface AccountProjectionRepository {

    /** INSERT ... ON CONFLICT (account_id) DO NOTHING. Returns false if the row already existed. */
    boolean insertIfAbsent(AccountProjectionRow row);

    /** Atomic "UPDATE ... WHERE last_sequence_number &lt; seq". Returns false if the event was already applied. */
    boolean applyDeltaIfNewer(UUID accountId, BigDecimal delta, long sequenceNumber);

    Optional<AccountProjectionRow> findById(UUID accountId);
}
