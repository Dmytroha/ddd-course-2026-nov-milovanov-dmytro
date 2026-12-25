package budget.budgets.domain.event;

import budget.budgets.domain.BudgetId;
import budget.budgets.domain.BudgetPeriod;
import budget.shared.domain.DomainEvent;
import budget.shared.domain.Money;
import java.time.Instant;

/** A spending limit was set for a period (first definition or a redefinition). */
public record BudgetDefined(BudgetId budgetId, BudgetPeriod period, Money limitAmount, Instant occurredAt)
        implements DomainEvent {
}
