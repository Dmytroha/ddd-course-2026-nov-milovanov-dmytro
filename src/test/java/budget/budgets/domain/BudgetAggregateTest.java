package budget.budgets.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import budget.budgets.domain.event.BudgetConsumptionRecorded;
import budget.budgets.domain.event.BudgetDefined;
import budget.budgets.domain.event.BudgetExceeded;
import budget.shared.domain.DomainEvent;
import budget.shared.domain.Money;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Pure unit tests of the Budget invariants (AC1, AC9). */
class BudgetAggregateTest {

    private static final BudgetPeriod MAY = new BudgetPeriod(2026, 5);

    private static Budget defined(long limit) {
        Budget budget = Budget.empty();
        budget.setBudget(MAY, Money.of(limit));
        budget.clearDomainEvents();
        return budget;
    }

    private static List<Class<?>> types(Budget budget) {
        return budget.getDomainEvents().stream().<Class<?>>map(DomainEvent::getClass).toList();
    }

    @Test
    void setBudgetProducesBudgetDefined() {
        Budget budget = Budget.empty();

        budget.setBudget(MAY, Money.of(1000));

        assertThat(types(budget)).containsExactly(BudgetDefined.class);
        assertThat(budget.budgetId()).isNotNull();
        assertThat(budget.period()).isEqualTo(MAY);
        assertThat(budget.limitAmount()).isEqualTo(Money.of(1000));
        assertThat(budget.amountSpent()).isEqualTo(Money.ZERO);
        assertThat(budget.overBudget()).isFalse();
    }

    @Test
    void spendingUnderTheLimitProducesOnlyConsumptionRecorded() {
        Budget budget = defined(1000);

        budget.recordSpending(Money.of(600));

        assertThat(types(budget)).containsExactly(BudgetConsumptionRecorded.class);
        assertThat(budget.amountSpent()).isEqualTo(Money.of(600));
        assertThat(budget.overBudget()).isFalse();
    }

    @Test
    void spendingExactlyTheLimitIsNotOverBudget() {
        Budget budget = defined(1000);

        budget.recordSpending(Money.of(1000));

        assertThat(types(budget)).containsExactly(BudgetConsumptionRecorded.class);
        assertThat(budget.overBudget()).isFalse();
    }

    @Test
    void spendingOverTheLimitProducesBothEventsAndFlagsTheBudget() {
        Budget budget = defined(1000);
        budget.recordSpending(Money.of(600));
        budget.clearDomainEvents();

        budget.recordSpending(Money.of(500));

        assertThat(types(budget)).containsExactly(BudgetConsumptionRecorded.class, BudgetExceeded.class);
        assertThat(budget.amountSpent()).isEqualTo(Money.of(1100));
        assertThat(budget.overBudget()).isTrue();
        BudgetExceeded exceeded = (BudgetExceeded) budget.getDomainEvents().get(1);
        assertThat(exceeded.amountOver()).isEqualTo(Money.of(100));
    }

    @Test
    void theSpendIsAllowedNotRejected() {
        Budget budget = defined(100);

        budget.recordSpending(Money.of(5000));

        assertThat(budget.amountSpent()).isEqualTo(Money.of(5000));
    }

    @Test
    void budgetExceededFiresOncePerCrossing() {
        Budget budget = defined(1000);
        budget.recordSpending(Money.of(1100));
        budget.clearDomainEvents();

        budget.recordSpending(Money.of(50));

        assertThat(types(budget)).containsExactly(BudgetConsumptionRecorded.class);
        assertThat(budget.overBudget()).isTrue();
    }

    @Test
    void redefiningKeepsTheSpentAmountAndRecomputesTheFlag() {
        Budget budget = defined(1000);
        budget.recordSpending(Money.of(1100));
        assertThat(budget.overBudget()).isTrue();
        budget.clearDomainEvents();

        budget.setBudget(MAY, Money.of(2000));

        assertThat(types(budget)).containsExactly(BudgetDefined.class);
        assertThat(budget.amountSpent()).isEqualTo(Money.of(1100));
        assertThat(budget.overBudget()).isFalse();

        budget.setBudget(MAY, Money.of(1000));
        assertThat(budget.overBudget()).isTrue();
    }

    @Test
    void redefiningKeepsTheBudgetId() {
        Budget budget = defined(1000);
        BudgetId id = budget.budgetId();

        budget.setBudget(MAY, Money.of(1500));

        assertThat(budget.budgetId()).isEqualTo(id);
    }

    @Test
    void crossingAgainAfterRaisingTheLimitRaisesExceededAgain() {
        Budget budget = defined(100);
        budget.recordSpending(Money.of(150));
        budget.setBudget(MAY, Money.of(500));
        budget.clearDomainEvents();

        budget.recordSpending(Money.of(400));

        assertThat(types(budget)).containsExactly(BudgetConsumptionRecorded.class, BudgetExceeded.class);
    }

    @Test
    void manySmallSpendsSumExactly() {
        Budget budget = defined(1000);

        for (int i = 0; i < 1000; i++) {
            budget.recordSpending(Money.of("0.1"));
        }

        assertThat(budget.amountSpent().amount()).isEqualByComparingTo(new BigDecimal("100"));
        assertThat(budget.overBudget()).isFalse();
    }

    @Test
    void invalidInputIsRefused() {
        Budget empty = Budget.empty();
        assertThatThrownBy(() -> empty.setBudget(MAY, Money.of(-1))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> empty.recordSpending(Money.of(1))).isInstanceOf(IllegalStateException.class);

        Budget budget = defined(100);
        assertThatThrownBy(() -> budget.recordSpending(Money.ZERO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> budget.recordSpending(Money.of(-5))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> budget.setBudget(new BudgetPeriod(2026, 6), Money.of(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(budget.getDomainEvents()).isEmpty();
    }
}
