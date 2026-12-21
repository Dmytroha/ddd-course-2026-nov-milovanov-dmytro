package budget.accounts.application;

import static org.assertj.core.api.Assertions.assertThat;

import budget.accounts.application.port.out.AccountProjectionStore;
import budget.accounts.domain.AccountId;
import budget.accounts.domain.event.AccountOpened;
import budget.accounts.domain.event.MoneyDeposited;
import budget.accounts.domain.event.MoneyWithdrawn;
import budget.shared.domain.Money;
import budget.shared.domain.StoredEvent;
import budget.shared.domain.UserId;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The handler against a fake port that has the same semantics as the SQL adapter (no database). */
class AccountsProjectionHandlerTest {

    private static final Instant T = Instant.parse("2026-01-01T10:00:00Z");
    private final AccountId id = AccountId.generate();
    private final FakeStore store = new FakeStore();
    private final AccountsProjectionHandler handler = new AccountsProjectionHandler(store);

    private final StoredEvent opened =
            new StoredEvent(new AccountOpened(id, new UserId("olena"), Money.of(250), T), 1, T);
    private final StoredEvent deposited = new StoredEvent(new MoneyDeposited(id, Money.of(100), T), 2, T);
    private final StoredEvent withdrawn = new StoredEvent(new MoneyWithdrawn(id, Money.of(30), T), 3, T);

    @Test
    void accountOpenedInsertsTheRowWithOwnerBalanceCreatedDateAndItsSequenceNumber() {
        handler.on(opened);

        Row row = store.rows.get(id);
        assertThat(row.owner).isEqualTo(new UserId("olena"));
        assertThat(row.balance).isEqualTo(Money.of(250));
        assertThat(row.createdDate).isEqualTo(T);
        assertThat(row.lastSeq).isEqualTo(1);
    }

    @Test
    void depositIncrementsAndWithdrawalDecrementsTheBalance() {
        handler.on(opened);
        handler.on(deposited);
        handler.on(withdrawn);

        assertThat(store.rows.get(id).balance).isEqualTo(Money.of(320));
        assertThat(store.rows.get(id).lastSeq).isEqualTo(3);
    }

    @Test
    void accountOpenedDeliveredTwiceLeavesOneRowAndDoesNotThrow() {
        handler.on(opened);
        handler.on(deposited);
        handler.on(opened);

        assertThat(store.rows).hasSize(1);
        assertThat(store.rows.get(id).balance).isEqualTo(Money.of(350));
    }

    @Test
    void redeliveredBalanceEventsAreNotAppliedTwice() {
        handler.on(opened);
        handler.on(deposited);
        handler.on(deposited);
        handler.on(withdrawn);
        handler.on(withdrawn);
        handler.on(deposited);

        assertThat(store.rows.get(id).balance).isEqualTo(Money.of(320));
    }

    @Test
    void aLaterEventStillAppliesAfterAnEarlierOneWasRedelivered() {
        handler.on(opened);
        handler.on(deposited);
        handler.on(deposited);
        handler.on(withdrawn);

        assertThat(store.rows.get(id).balance).isEqualTo(Money.of(320));
    }

    @Test
    void replayingTheWholeStreamTwiceGivesTheSameStateAsOnce() {
        for (StoredEvent e : new StoredEvent[] {opened, deposited, withdrawn}) {
            handler.on(e);
        }
        Row once = store.rows.get(id).copy();
        for (StoredEvent e : new StoredEvent[] {opened, deposited, withdrawn}) {
            handler.on(e);
        }

        assertThat(store.rows.get(id).balance).isEqualTo(once.balance);
        assertThat(store.rows.get(id).lastSeq).isEqualTo(once.lastSeq);
    }

    private static final class Row {
        UserId owner;
        Money balance;
        Instant createdDate;
        long lastSeq;

        Row copy() {
            Row r = new Row();
            r.owner = owner;
            r.balance = balance;
            r.createdDate = createdDate;
            r.lastSeq = lastSeq;
            return r;
        }
    }

    private static final class FakeStore implements AccountProjectionStore {
        final Map<AccountId, Row> rows = new HashMap<>();

        @Override
        public void insertIfAbsent(AccountId id, UserId owner, Money balance, Instant createdDate, long seq) {
            Row row = new Row();
            row.owner = owner;
            row.balance = balance;
            row.createdDate = createdDate;
            row.lastSeq = seq;
            rows.putIfAbsent(id, row);
        }

        @Override
        public void applyIfNewer(AccountId id, Money delta, long seq) {
            Row row = rows.get(id);
            if (row != null && row.lastSeq < seq) {
                row.balance = row.balance.add(delta);
                row.lastSeq = seq;
            }
        }
    }
}
