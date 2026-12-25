package budget.budgets.infrastructure.persistence;

import budget.budgets.application.BudgetView;
import budget.budgets.application.port.out.BudgetProjectionStore;
import budget.budgets.application.port.out.BudgetViews;
import budget.budgets.domain.BudgetId;
import budget.budgets.domain.BudgetPeriod;
import budget.shared.domain.Money;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * The single infrastructure adapter of the budgets read model: implements the write port
 * ({@link BudgetProjectionStore}) and the read port ({@link BudgetViews}). Translates between application types
 * and projection rows; the only class that talks to the projection repository.
 */
@Component
class BudgetProjectionAdapter implements BudgetProjectionStore, BudgetViews {

    private final BudgetsProjectionRepository repository;

    BudgetProjectionAdapter(BudgetsProjectionRepository repository) {
        this.repository = repository;
    }

    @Override
    public void upsertByPeriod(BudgetPeriod period, BudgetId budgetId, Money limitAmount, long sequenceNumber) {
        repository.upsert(period.toString(), UUID.fromString(budgetId.value()), limitAmount.amount(), sequenceNumber);
    }

    @Override
    public void addSpending(BudgetPeriod period, Money amount, long sequenceNumber) {
        repository.addSpending(period.toString(), amount.amount(), sequenceNumber);
    }

    @Override
    public void markExceeded(BudgetPeriod period, long sequenceNumber) {
        repository.markExceeded(period.toString(), sequenceNumber);
    }

    @Override
    public Optional<BudgetView> findByPeriod(BudgetPeriod period) {
        return repository.findByPeriod(period.toString()).map(row -> new BudgetView(
                BudgetPeriod.parse(row.period()),
                new Money(row.limitAmount()),
                new Money(row.spentAmount()),
                row.exceeded()));
    }
}
