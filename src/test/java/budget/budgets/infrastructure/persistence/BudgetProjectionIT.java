package budget.budgets.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import budget.budgets.application.BudgetService;
import budget.budgets.application.BudgetsProjectionHandler;
import budget.budgets.domain.BudgetId;
import budget.budgets.domain.BudgetPeriod;
import budget.budgets.domain.event.BudgetConsumptionRecorded;
import budget.budgets.domain.event.BudgetDefined;
import budget.budgets.domain.event.BudgetExceeded;
import budget.shared.domain.Money;
import budget.shared.domain.StoredEvent;
import budget.support.StoresIntegrationTest;
import budget.support.TestPeriods;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** The three events through the real handler, adapter and PostgreSQL: row state, upsert, idempotency (AC6, AC13). */
class BudgetProjectionIT extends StoresIntegrationTest {

    private static final Instant T = Instant.parse("2026-05-01T10:00:00Z");

    @Autowired BudgetsProjectionHandler handler;
    @Autowired BudgetsProjectionRepository projection;
    @Autowired BudgetService service;

    private final BudgetPeriod period = TestPeriods.fresh();
    private final BudgetId id = BudgetId.generate();

    private StoredEvent defined(long limit, long seq) {
        return new StoredEvent(new BudgetDefined(id, period, Money.of(limit), T), seq, T);
    }

    private StoredEvent consumed(long amount, long seq) {
        return new StoredEvent(new BudgetConsumptionRecorded(id, period, Money.of(amount), T), seq, T);
    }

    private StoredEvent exceeded(long over, long seq) {
        return new StoredEvent(new BudgetExceeded(id, period, Money.of(over), T), seq, T);
    }

    private BudgetsProjectionRow row() {
        return projection.findByPeriod(period.toString()).orElseThrow();
    }

    @Test
    void definedInsertsTheRowKeyedByPeriod() {
        handler.on(defined(1000, 1));

        BudgetsProjectionRow row = row();
        assertThat(row.period()).isEqualTo(period.toString());
        assertThat(row.budgetId()).hasToString(id.value());
        assertThat(row.limitAmount()).isEqualByComparingTo("1000");
        assertThat(row.spentAmount()).isEqualByComparingTo("0");
        assertThat(row.exceeded()).isFalse();
        assertThat(row.lastSequenceNumber()).isEqualTo(1);
    }

    @Test
    void definingThenSpending600And500ShowsSpent1100AndExceeded() {
        handler.on(defined(1000, 1));
        handler.on(consumed(600, 2));
        handler.on(consumed(500, 3));
        handler.on(exceeded(100, 4));

        BudgetsProjectionRow row = row();
        assertThat(row.limitAmount()).isEqualByComparingTo("1000");
        assertThat(row.spentAmount()).isEqualByComparingTo("1100");
        assertThat(row.exceeded()).isTrue();
        assertThat(row.lastSequenceNumber()).isEqualTo(4);
    }

    @Test
    void redeliveringTheWholeStreamChangesNothing() {
        StoredEvent[] stream = {defined(1000, 1), consumed(600, 2), consumed(500, 3), exceeded(100, 4)};
        for (StoredEvent e : stream) {
            handler.on(e);
        }
        BudgetsProjectionRow once = row();

        for (StoredEvent e : stream) {
            handler.on(e);
        }

        assertThat(row()).usingRecursiveComparison().ignoringFields("limitAmount", "spentAmount")
                .isEqualTo(once);
        assertThat(row().spentAmount()).isEqualByComparingTo("1100");
        assertThat(row().limitAmount()).isEqualByComparingTo("1000");
    }

    @Test
    void redefiningThePeriodUpsertsOneRowKeepsSpentAndRecalculatesTheFlag() {
        handler.on(defined(1000, 1));
        handler.on(consumed(1100, 2));
        handler.on(exceeded(100, 3));
        assertThat(row().exceeded()).isTrue();

        handler.on(defined(2000, 4));
        assertThat(row().limitAmount()).isEqualByComparingTo("2000");
        assertThat(row().spentAmount()).isEqualByComparingTo("1100");
        assertThat(row().exceeded()).isFalse();

        handler.on(defined(1000, 5));
        assertThat(row().exceeded()).isTrue();
        assertThat(row().spentAmount()).isEqualByComparingTo("1100");
    }

    @Test
    void definingTheSamePeriodTwiceThroughTheServiceLeavesOneRow() {
        BudgetId first = service.defineBudget(period, Money.of(1000));
        BudgetId second = service.defineBudget(period, Money.of(1500));

        assertThat(second).isEqualTo(first);
        assertThat(row().limitAmount()).isEqualByComparingTo("1500");
        assertThat(row().budgetId()).hasToString(first.value());
    }
}
