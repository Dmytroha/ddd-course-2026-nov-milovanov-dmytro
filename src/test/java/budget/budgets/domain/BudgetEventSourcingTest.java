package budget.budgets.domain;

import static org.assertj.core.api.Assertions.assertThat;

import budget.shared.domain.DomainEvent;
import budget.shared.domain.Money;
import budget.shared.domain.StoredEvent;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** A budget rebuilt from its events equals the live-mutated one (AC3, AC11). */
class BudgetEventSourcingTest {

    private static final BudgetPeriod MAY = new BudgetPeriod(2026, 5);

    private static List<StoredEvent> stored(List<DomainEvent> events) {
        List<StoredEvent> result = new ArrayList<>();
        long seq = 0;
        for (DomainEvent event : events) {
            result.add(new StoredEvent(event, ++seq, event.occurredAt()));
        }
        return result;
    }

    private static void assertSameState(Budget rebuilt, Budget live) {
        assertThat(rebuilt.budgetId()).isEqualTo(live.budgetId());
        assertThat(rebuilt.period()).isEqualTo(live.period());
        assertThat(rebuilt.limitAmount()).isEqualTo(live.limitAmount());
        assertThat(rebuilt.amountSpent()).isEqualTo(live.amountSpent());
        assertThat(rebuilt.overBudget()).isEqualTo(live.overBudget());
    }

    @Test
    void rehydratedBudgetMatchesTheLiveOne() {
        Budget live = Budget.empty();
        live.setBudget(MAY, Money.of(1000));
        live.recordSpending(Money.of(600));
        live.recordSpending(Money.of(500));

        Budget rebuilt = Budget.rehydrate(stored(live.getDomainEvents()));

        assertSameState(rebuilt, live);
        assertThat(rebuilt.limitAmount()).isEqualTo(Money.of(1000));
        assertThat(rebuilt.amountSpent()).isEqualTo(Money.of(1100));
        assertThat(rebuilt.overBudget()).isTrue();
        assertThat(rebuilt.version()).isEqualTo(4);
        assertThat(rebuilt.getDomainEvents()).isEmpty();
    }

    @Test
    void redefinitionAfterSpendingReplaysToTheSameState() {
        Budget live = Budget.empty();
        live.setBudget(MAY, Money.of(1000));
        live.recordSpending(Money.of(1100));
        live.setBudget(MAY, Money.of(2000));
        live.recordSpending(Money.of(900));
        live.setBudget(MAY, Money.of(1500));

        Budget rebuilt = Budget.rehydrate(stored(live.getDomainEvents()));

        assertSameState(rebuilt, live);
        assertThat(rebuilt.overBudget()).isTrue();
    }

    @Test
    void emptyHistoryGivesAnEmptyBudget() {
        Budget rebuilt = Budget.rehydrate(List.of());

        assertThat(rebuilt.budgetId()).isNull();
        assertThat(rebuilt.version()).isZero();
    }

    @Test
    void aRehydratedBudgetCanContinueFromItsVersion() {
        Budget live = Budget.empty();
        live.setBudget(MAY, Money.of(100));
        Budget rebuilt = Budget.rehydrate(stored(live.getDomainEvents()));

        rebuilt.recordSpending(Money.of(150));

        assertThat(rebuilt.getDomainEvents()).hasSize(2);
        assertThat(rebuilt.version()).isEqualTo(1);
        assertThat(rebuilt.overBudget()).isTrue();
    }
}
