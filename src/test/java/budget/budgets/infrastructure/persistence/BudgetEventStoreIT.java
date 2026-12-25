package budget.budgets.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import budget.budgets.domain.Budget;
import budget.budgets.domain.BudgetPeriod;
import budget.budgets.domain.repository.BudgetRepository;
import budget.shared.domain.ConcurrencyConflictException;
import budget.shared.domain.Money;
import budget.support.StoresIntegrationTest;
import budget.support.TestPeriods;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** The budget event store against real MongoDB: lookup by period, exact amounts, optimistic concurrency. */
class BudgetEventStoreIT extends StoresIntegrationTest {

    @Autowired BudgetRepository repository;

    private final BudgetPeriod period = TestPeriods.fresh();

    private Budget newBudget(long limit) {
        Budget budget = Budget.empty();
        budget.setBudget(period, Money.of(limit));
        return budget;
    }

    @Test
    void unknownPeriodIsEmpty() {
        assertThat(repository.loadByPeriod(period)).isEmpty();
    }

    @Test
    void savedEventsComeBackAsTheSameBudget() {
        Budget budget = newBudget(1000);
        budget.recordSpending(Money.of("600.25"));
        budget.recordSpending(Money.of("500"));
        repository.append(budget.budgetId(), budget.getDomainEvents(), 0);

        Optional<Budget> loaded = repository.loadByPeriod(period);

        assertThat(loaded).isPresent();
        Budget b = loaded.get();
        assertThat(b.budgetId()).isEqualTo(budget.budgetId());
        assertThat(b.limitAmount()).isEqualTo(Money.of(1000));
        assertThat(b.amountSpent()).isEqualTo(Money.of("1100.25"));
        assertThat(b.overBudget()).isTrue();
        assertThat(b.version()).isEqualTo(4);
    }

    @Test
    void staleAppendIsRejectedAndNothingIsStored() {
        Budget budget = newBudget(1000);
        repository.append(budget.budgetId(), budget.getDomainEvents(), 0);
        Budget first = repository.loadByPeriod(period).orElseThrow();
        Budget second = repository.loadByPeriod(period).orElseThrow();
        first.recordSpending(Money.of(10));
        second.recordSpending(Money.of(20));
        repository.append(first.budgetId(), first.getDomainEvents(), first.version());

        assertThatThrownBy(() -> repository.append(second.budgetId(), second.getDomainEvents(), second.version()))
                .isInstanceOf(ConcurrencyConflictException.class);

        assertThat(repository.loadByPeriod(period).orElseThrow().amountSpent()).isEqualTo(Money.of(10));
    }

    @Test
    void twoNewBudgetsForOnePeriodCannotBothBeCreated() {
        Budget one = newBudget(1000);
        Budget other = newBudget(2000);
        repository.append(one.budgetId(), one.getDomainEvents(), 0);

        assertThatThrownBy(() -> repository.append(other.budgetId(), other.getDomainEvents(), 0))
                .isInstanceOf(ConcurrencyConflictException.class);

        assertThat(repository.loadByPeriod(period).orElseThrow().limitAmount()).isEqualTo(Money.of(1000));
    }
}
