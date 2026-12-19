package budget.accounts.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import budget.accounts.application.service.AccountService;
import budget.accounts.domain.Account;
import budget.accounts.domain.AccountId;
import budget.accounts.domain.repository.AccountEventStoreRepository;
import budget.shared.domain.ConcurrencyConflictException;
import budget.shared.domain.Money;
import budget.shared.domain.StoredEvent;
import budget.shared.domain.UserId;
import budget.support.StoresIntegrationTest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Optimistic concurrency against the real store (tagged integration: it needs MongoDB's unique index). */
class AccountConcurrencyTest extends StoresIntegrationTest {

    @Autowired AccountService service;
    @Autowired AccountEventStoreRepository repository;

    @Test
    void secondSaveFromTheSameLoadedVersionIsRejectedAndStreamIsUnchanged() {
        AccountId id = service.createAccount(new UserId("u"), Money.of(100));

        // Two copies of the same loaded account (both at version 1).
        Account first = Account.rehydrate(repository.loadEvents(id));
        Account second = Account.rehydrate(repository.loadEvents(id));
        first.deposit(Money.of(10));
        second.deposit(Money.of(20));

        repository.saveEvents(id, first.getDomainEvents(), first.version());
        List<StoredEvent> afterFirst = repository.loadEvents(id);

        assertThatThrownBy(() -> repository.saveEvents(id, second.getDomainEvents(), second.version()))
                .isInstanceOf(ConcurrencyConflictException.class);

        assertThat(repository.loadEvents(id)).isEqualTo(afterFirst);
        assertThat(Account.rehydrate(repository.loadEvents(id)).balance()).isEqualTo(Money.of(110));
    }

    @Test
    void multiEventStaleAppendStoresNothing() {
        AccountId id = service.createAccount(new UserId("u"), Money.of(100));
        Account stale = Account.rehydrate(repository.loadEvents(id));
        service.depositToAccount(id, Money.of(1));

        stale.deposit(Money.of(5));
        stale.withdraw(Money.of(5));

        assertThatThrownBy(() -> repository.saveEvents(id, stale.getDomainEvents(), stale.version()))
                .isInstanceOf(ConcurrencyConflictException.class);
        assertThat(repository.loadEvents(id)).hasSize(2);
    }

    @Test
    void appendingAtAnAlreadyTakenPositionIsRejectedByTheUniqueIndex() {
        AccountId id = service.createAccount(new UserId("u"), Money.of(100));
        Account account = Account.rehydrate(repository.loadEvents(id));
        account.deposit(Money.of(1));
        repository.saveEvents(id, account.getDomainEvents(), account.version());

        // Same position (sequence 2) again: must fail, never overwrite.
        assertThatThrownBy(() -> repository.saveEvents(id, account.getDomainEvents(), account.version()))
                .isInstanceOf(ConcurrencyConflictException.class);
        assertThat(repository.loadEvents(id)).hasSize(2);
    }

    @Test
    void sequentialCommandsEachContinueFromTheLoadedVersion() {
        AccountId id = service.createAccount(new UserId("u"), Money.of(100));
        service.depositToAccount(id, Money.of(1));
        service.depositToAccount(id, Money.of(1));

        assertThat(repository.loadEvents(id)).extracting(StoredEvent::sequenceNumber).containsExactly(1L, 2L, 3L);
    }
}
