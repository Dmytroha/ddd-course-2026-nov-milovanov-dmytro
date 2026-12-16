package budget.accounts.domain;

import static org.assertj.core.api.Assertions.assertThat;

import budget.accounts.domain.event.AccountOpened;
import budget.accounts.domain.event.MoneyDeposited;
import budget.accounts.domain.event.MoneyWithdrawn;
import budget.shared.domain.Money;
import budget.shared.domain.StoredEvent;
import budget.shared.domain.UserId;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class AccountReplayTest {

    private static final AccountId ID = new AccountId("acc-1");
    private static final Instant AT = Instant.parse("2026-12-01T10:00:00Z");

    @Test
    void rehydratingFromEventsReproducesTheFinalBalance() {
        List<StoredEvent> history = List.of(
                new StoredEvent(new AccountOpened(ID, new UserId("u"), Money.of(500), AT), 1, AT),
                new StoredEvent(new MoneyDeposited(ID, Money.of(3000), AT), 2, AT),
                new StoredEvent(new MoneyWithdrawn(ID, Money.of(120), AT), 3, AT));

        Account account = Account.rehydrate(history);

        assertThat(account.balance()).isEqualTo(Money.of(3380));
        assertThat(account.id()).isEqualTo(ID);
        assertThat(account.version()).isEqualTo(3);
        assertThat(account.getDomainEvents()).isEmpty();
    }

    @Test
    void replayGivesTheSameBalanceAsIssuingTheCommands() {
        Account original = Account.openAccount(new UserId("u"), Money.of(500));
        original.deposit(Money.of(3000));
        original.withdraw(Money.of(120));

        long[] seq = {0};
        List<StoredEvent> history = original.getDomainEvents().stream()
                .map(e -> new StoredEvent(e, ++seq[0], e.occurredAt()))
                .toList();
        Account replayed = Account.rehydrate(history);

        assertThat(replayed.balance()).isEqualTo(original.balance());
        assertThat(replayed.id()).isEqualTo(original.id());
    }

    @Test
    void newAccountHasVersionZeroAndRehydratedWithNoEventsHasZeroBalance() {
        assertThat(Account.openAccount(new UserId("u"), Money.of(1)).version()).isZero();
        assertThat(Account.rehydrate(List.of()).balance().isZero()).isTrue();
    }

    @Test
    void newEventsAfterRehydrationAreTheOnlyUncommittedOnes() {
        Account account = Account.rehydrate(List.of(
                new StoredEvent(new AccountOpened(ID, new UserId("u"), Money.of(10), AT), 1, AT)));

        account.deposit(Money.of(5));

        assertThat(account.getDomainEvents()).hasSize(1);
        assertThat(account.version()).isEqualTo(1);
        assertThat(account.balance()).isEqualTo(Money.of(15));
    }
}
