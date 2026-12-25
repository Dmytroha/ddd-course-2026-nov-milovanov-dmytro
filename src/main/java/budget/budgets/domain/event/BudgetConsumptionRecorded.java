package budget.budgets.domain.event;

import budget.budgets.domain.BudgetId;
import budget.budgets.domain.BudgetPeriod;
import budget.shared.domain.DomainEvent;
import budget.shared.domain.Money;
import java.time.Instant;

/** Money was spent against the budget of a period. */
public record BudgetConsumptionRecorded(BudgetId budgetId, BudgetPeriod period, Money amount, Instant occurredAt)
        implements DomainEvent {
}
