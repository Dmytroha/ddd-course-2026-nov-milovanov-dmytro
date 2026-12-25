package budget.budgets.domain.event;

import budget.budgets.domain.BudgetId;
import budget.budgets.domain.BudgetPeriod;
import budget.shared.domain.DomainEvent;
import budget.shared.domain.Money;
import java.time.Instant;

/** The total spent crossed the limit (fires once per crossing). {@code amountOver} = spent - limit at that moment. */
public record BudgetExceeded(BudgetId budgetId, BudgetPeriod period, Money amountOver, Instant occurredAt)
        implements DomainEvent {
}
