package budget.budgets.application;

import static org.assertj.core.api.Assertions.assertThat;

import budget.budgets.application.port.out.BudgetProjectionStore;
import budget.budgets.domain.BudgetId;
import budget.budgets.domain.BudgetPeriod;
import budget.budgets.domain.event.BudgetConsumptionRecorded;
import budget.budgets.domain.event.BudgetDefined;
import budget.budgets.domain.event.BudgetExceeded;
import budget.shared.domain.Money;
import budget.shared.domain.StoredEvent;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The handler against a fake port with the same semantics as the SQL adapter (no database): AC6, AC13. */
class BudgetsProjectionHandlerTest {

    private static final Instant T = Instant.parse("2026-05-01T10:00:00Z");
    private static final BudgetPeriod MAY = new BudgetPeriod(2026, 5);

    private final BudgetId id = BudgetId.generate();
    private final FakeStore store = new FakeStore();
    private final BudgetsProjectionHandler handler = new BudgetsProjectionHandler(store);

    private StoredEvent defined(long limit, long seq) {
        return new StoredEvent(new BudgetDefined(id, MAY, Money.of(limit), T), seq, T);
    }

    private StoredEvent consumed(long amount, long seq) {
        return new StoredEvent(new BudgetConsumptionRecorded(id, MAY, Money.of(amount), T), seq, T);
    }

    private StoredEvent exceeded(long over, long seq) {
        return new StoredEvent(new BudgetExceeded(id, MAY, Money.of(over), T), seq, T);
    }

    @Test
    void definedCreatesTheRowWithZeroSpentAndNotExceeded() {
        handler.on(defined(1000, 1));

        Row row = store.rows.get(MAY);
        assertThat(row.limit).isEqualTo(Money.of(1000));
        assertThat(row.spent).isEqualTo(Money.ZERO);
        assertThat(row.exceeded).isFalse();
        assertThat(row.seq).isEqualTo(1);
    }

    @Test
    void consumptionAddsAndExceededFlags() {
        handler.on(defined(1000, 1));
        handler.on(consumed(600, 2));
        handler.on(consumed(500, 3));
        handler.on(exceeded(100, 4));

        Row row = store.rows.get(MAY);
        assertThat(row.limit).isEqualTo(Money.of(1000));
        assertThat(row.spent).isEqualTo(Money.of(1100));
        assertThat(row.exceeded).isTrue();
        assertThat(row.seq).isEqualTo(4);
    }

    @Test
    void redeliveredEventsChangeNothing() {
        StoredEvent[] stream = {defined(1000, 1), consumed(600, 2), consumed(500, 3), exceeded(100, 4)};
        for (StoredEvent e : stream) {
            handler.on(e);
        }
        Row once = store.rows.get(MAY).copy();

        for (StoredEvent e : stream) {
            handler.on(e);
        }

        Row twice = store.rows.get(MAY);
        assertThat(twice.spent).isEqualTo(once.spent);
        assertThat(twice.limit).isEqualTo(once.limit);
        assertThat(twice.exceeded).isEqualTo(once.exceeded);
        assertThat(twice.seq).isEqualTo(once.seq);
        assertThat(store.rows).hasSize(1);
    }

    @Test
    void redefiningKeepsTheSpentAmountAndLeavesOneRow() {
        handler.on(defined(1000, 1));
        handler.on(consumed(1100, 2));
        handler.on(exceeded(100, 3));

        handler.on(defined(2000, 4));

        Row row = store.rows.get(MAY);
        assertThat(store.rows).hasSize(1);
        assertThat(row.limit).isEqualTo(Money.of(2000));
        assertThat(row.spent).isEqualTo(Money.of(1100));
        assertThat(row.exceeded).isFalse();
    }

    @Test
    void anOlderDefinitionDeliveredLateDoesNotOverwriteANewerOne() {
        handler.on(defined(1000, 1));
        handler.on(defined(2000, 2));

        handler.on(defined(1000, 1));

        assertThat(store.rows.get(MAY).limit).isEqualTo(Money.of(2000));
    }

    private static final class Row {
        Money limit;
        Money spent;
        boolean exceeded;
        long seq;

        Row copy() {
            Row r = new Row();
            r.limit = limit;
            r.spent = spent;
            r.exceeded = exceeded;
            r.seq = seq;
            return r;
        }
    }

    /** Same semantics as the SQL: upsert recalculates the flag and keeps spent; every update is seq-guarded. */
    private static final class FakeStore implements BudgetProjectionStore {
        final Map<BudgetPeriod, Row> rows = new HashMap<>();

        @Override
        public void upsertByPeriod(BudgetPeriod period, BudgetId budgetId, Money limitAmount, long seq) {
            Row row = rows.get(period);
            if (row == null) {
                row = new Row();
                row.spent = Money.ZERO;
                row.limit = limitAmount;
                row.seq = seq;
                rows.put(period, row);
            } else if (row.seq < seq) {
                row.limit = limitAmount;
                row.exceeded = row.spent.isGreaterThan(limitAmount);
                row.seq = seq;
            }
        }

        @Override
        public void addSpending(BudgetPeriod period, Money amount, long seq) {
            Row row = rows.get(period);
            if (row != null && row.seq < seq) {
                row.spent = row.spent.add(amount);
                row.seq = seq;
            }
        }

        @Override
        public void markExceeded(BudgetPeriod period, long seq) {
            Row row = rows.get(period);
            if (row != null && row.seq < seq) {
                row.exceeded = true;
                row.seq = seq;
            }
        }
    }
}
