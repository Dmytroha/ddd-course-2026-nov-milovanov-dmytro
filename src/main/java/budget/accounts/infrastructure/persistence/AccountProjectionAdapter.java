package budget.accounts.infrastructure.persistence;

import budget.accounts.application.AccountView;
import budget.accounts.application.port.out.AccountProjectionStore;
import budget.accounts.application.port.out.AccountViews;
import budget.accounts.domain.AccountId;
import budget.shared.domain.Money;
import budget.shared.domain.UserId;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * The single infrastructure adapter of the accounts read model: implements the write port
 * ({@link AccountProjectionStore}) and the read port ({@link AccountViews}). Translates between
 * application types and projection rows; the only class that talks to the projection repository.
 */
@Component
class AccountProjectionAdapter implements AccountProjectionStore, AccountViews {

    private final AccountProjectionRepository repository;

    AccountProjectionAdapter(AccountProjectionRepository repository) {
        this.repository = repository;
    }

    @Override
    public void insertIfAbsent(AccountId id, UserId owner, Money balance, Instant createdDate, long sequenceNumber) {
        repository.insertIfAbsent(new AccountProjectionRow(
                UUID.fromString(id.value()), owner.value(), balance.amount(), createdDate, sequenceNumber));
    }

    @Override
    public void applyIfNewer(AccountId id, Money delta, long sequenceNumber) {
        repository.applyDeltaIfNewer(UUID.fromString(id.value()), delta.amount(), sequenceNumber);
    }

    @Override
    public Optional<AccountView> findById(AccountId id) {
        return parse(id).flatMap(repository::findById).map(row -> new AccountView(
                new AccountId(row.accountId().toString()),
                new UserId(row.owner()),
                new Money(row.balance()),
                row.createdDate()));
    }

    /** Ids that are not UUIDs cannot exist in the projection. */
    private static Optional<UUID> parse(AccountId id) {
        try {
            return Optional.of(UUID.fromString(id.value()));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
