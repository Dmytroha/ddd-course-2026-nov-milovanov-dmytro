package budget.budgets.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import budget.budgets.domain.Budget;
import budget.budgets.domain.BudgetNotFoundException;
import budget.budgets.domain.BudgetPeriod;
import budget.budgets.domain.repository.BudgetRepository;
import budget.budgets.infrastructure.persistence.BudgetsProjectionRepository;
import budget.budgets.infrastructure.persistence.BudgetsProjectionRow;
import budget.shared.domain.Money;
import budget.support.StoresIntegrationTest;
import budget.support.TestPeriods;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Integration contract for Lab 5:
 * Lab 5 (the Transactions context) will replace the direct call below with a reaction to a recorded expense:
 * when a transaction is recorded, it must call {@code BudgetService.recordSpending(period, amount)} with the
 * period of the transaction date and the expense amount, and observe exactly what this test observes: the
 * Budget's amountSpent grows, the budgets_projection row follows, and a period without a budget is a
 * BudgetNotFoundException (nothing is written), which Lab 5 must handle deliberately.
 * Until then the Budget context has no upstream caller, so this test is the caller (Task 5 / AC5).
 */
class BudgetIsolationIntegrationTest extends StoresIntegrationTest {

    @Autowired BudgetService service;
    @Autowired BudgetRepository repository;
    @Autowired BudgetsProjectionRepository projection;

    @Test
    void recordSpendingDirectlyUpdatesTheAggregateAndTheProjectionRow() {
        BudgetPeriod period = TestPeriods.fresh();
        service.defineBudget(period, Money.of(1000));

        service.recordSpending(period, Money.of(150));

        Budget budget = repository.loadByPeriod(period).orElseThrow();
        assertThat(budget.amountSpent()).isEqualTo(Money.of(150));
        assertThat(budget.overBudget()).isFalse();
        BudgetsProjectionRow row = projection.findByPeriod(period.toString()).orElseThrow();
        assertThat(row.spentAmount()).isEqualByComparingTo("150");
        assertThat(row.exceeded()).isFalse();
    }

    @Test
    void recordSpendingForAnUndefinedPeriodIsADomainErrorAndWritesNothing() {
        BudgetPeriod period = TestPeriods.fresh();

        assertThatThrownBy(() -> service.recordSpending(period, Money.of(150)))
                .isInstanceOf(BudgetNotFoundException.class);

        assertThat(projection.findByPeriod(period.toString())).isEmpty();
        assertThat(repository.loadByPeriod(period)).isEmpty();
    }
}
