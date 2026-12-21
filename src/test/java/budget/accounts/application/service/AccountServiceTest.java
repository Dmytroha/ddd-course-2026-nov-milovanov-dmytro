package budget.accounts.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import budget.accounts.application.AccountsProjectionHandler;
import budget.accounts.application.port.out.AccountProjectionStore;
import budget.accounts.domain.Account;
import budget.accounts.domain.AccountId;
import budget.accounts.domain.AccountNotFoundException;
import budget.accounts.domain.InsufficientFundsException;
import budget.accounts.domain.repository.AccountEventStoreRepository;
import budget.shared.domain.ConcurrencyConflictException;
import budget.shared.domain.DomainEvent;
import budget.shared.domain.Money;
import budget.shared.domain.StoredEvent;
import budget.shared.domain.UserId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Application-service tests against an in-memory event store (no database). */
class AccountServiceTest {

    private final InMemoryStore store = new InMemoryStore();
    private final RecordingProjectionStore projection = new RecordingProjectionStore();
    private final AccountService service = new AccountService(store, new AccountsProjectionHandler(projection));

    @Test
    void createDepositWithdrawLeaveAConsistentReplayableHistory() {
        AccountId id = service.createAccount(new UserId("u"), Money.of(500));
        service.depositToAccount(id, Money.of(3000));
        service.withdrawFromAccount(id, Money.of(120));

        List<StoredEvent> history = store.loadEvents(id);
        assertThat(history).extracting(StoredEvent::sequenceNumber).containsExactly(1L, 2L, 3L);
        assertThat(Account.rehydrate(history).balance()).isEqualTo(Money.of(3380));
    }

    @Test
    void createAccountSavesAtExpectedVersionZeroAndReturnsItsId() {
        AccountId id = service.createAccount(new UserId("u"), Money.of(1));

        assertThat(id).isNotNull();
        assertThat(store.expectedVersions).containsExactly(0L);
    }

    @Test
    void serviceSavesOnlyTheNewEventsAtTheLoadedVersion() {
        AccountId id = service.createAccount(new UserId("u"), Money.of(10));
        service.depositToAccount(id, Money.of(1));
        service.depositToAccount(id, Money.of(1));

        assertThat(store.expectedVersions).containsExactly(0L, 1L, 2L);
        assertThat(store.savedBatchSizes).containsExactly(1, 1, 1);
    }

    @Test
    void insufficientFundsIsPropagatedAndNothingIsSaved() {
        AccountId id = service.createAccount(new UserId("u"), Money.of(10));

        assertThatThrownBy(() -> service.withdrawFromAccount(id, Money.of(11)))
                .isInstanceOf(InsufficientFundsException.class);

        assertThat(store.loadEvents(id)).hasSize(1);
    }

    @Test
    void unknownAccountIsReported() {
        AccountId missing = new AccountId("nope");

        assertThatThrownBy(() -> service.depositToAccount(missing, Money.of(1)))
                .isInstanceOf(AccountNotFoundException.class);
        assertThatThrownBy(() -> service.withdrawFromAccount(missing, Money.of(1)))
                .isInstanceOf(AccountNotFoundException.class);
    }

    @Test
    void eachCommandWritesExactlyOneAccountsStream() {
        AccountId a = service.createAccount(new UserId("a"), Money.of(1));
        AccountId b = service.createAccount(new UserId("b"), Money.of(1));
        store.touchedStreams.clear();

        service.depositToAccount(a, Money.of(1));

        assertThat(store.touchedStreams).containsExactly(a.value());
        assertThat(store.loadEvents(b)).hasSize(1);
    }

    @Test
    void everySavedEventIsHandedToTheProjectionHandlerOnceInOrder() {
        AccountId id = service.createAccount(new UserId("u"), Money.of(10));
        service.depositToAccount(id, Money.of(5));
        service.withdrawFromAccount(id, Money.of(3));

        assertThat(projection.calls).containsExactly(
                "insert:" + id.value() + ":1", "apply:" + id.value() + ":2", "apply:" + id.value() + ":3");
    }

    @Test
    void rejectedCommandDoesNotReachTheProjection() {
        AccountId id = service.createAccount(new UserId("u"), Money.of(10));
        projection.calls.clear();

        assertThatThrownBy(() -> service.withdrawFromAccount(id, Money.of(11)))
                .isInstanceOf(InsufficientFundsException.class);

        assertThat(projection.calls).isEmpty();
    }

    private static final class RecordingProjectionStore implements AccountProjectionStore {
        final List<String> calls = new ArrayList<>();

        @Override
        public void insertIfAbsent(AccountId id, UserId owner, Money balance, Instant createdDate, long seq) {
            calls.add("insert:" + id.value() + ":" + seq);
        }

        @Override
        public void applyIfNewer(AccountId id, Money delta, long seq) {
            calls.add("apply:" + id.value() + ":" + seq);
        }
    }

    /** Honours expectedVersion like the real store does. */
    private static final class InMemoryStore implements AccountEventStoreRepository {
        final Map<String, List<StoredEvent>> streams = new HashMap<>();
        final List<Long> expectedVersions = new ArrayList<>();
        final List<Integer> savedBatchSizes = new ArrayList<>();
        final List<String> touchedStreams = new ArrayList<>();

        @Override
        public List<StoredEvent> saveEvents(AccountId id, List<? extends DomainEvent> events, long expectedVersion) {
            expectedVersions.add(expectedVersion);
            savedBatchSizes.add(events.size());
            touchedStreams.add(id.value());
            List<StoredEvent> stream = streams.computeIfAbsent(id.value(), k -> new ArrayList<>());
            if (stream.size() != expectedVersion) {
                throw new ConcurrencyConflictException("stale");
            }
            List<StoredEvent> appended = new ArrayList<>();
            for (DomainEvent e : events) {
                appended.add(new StoredEvent(e, stream.size() + appended.size() + 1, e.occurredAt()));
            }
            stream.addAll(appended);
            return appended;
        }

        @Override
        public List<StoredEvent> loadEvents(AccountId id) {
            return List.copyOf(streams.getOrDefault(id.value(), List.of()));
        }
    }
}
