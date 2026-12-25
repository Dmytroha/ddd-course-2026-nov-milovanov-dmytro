package budget.budgets.application;

import budget.budgets.domain.BudgetPeriod;
import budget.shared.domain.Money;

/** Read-side DTO: the current state of the budget of one period as the query side serves it. */
public record BudgetView(BudgetPeriod period, Money limitAmount, Money amountSpent, boolean exceeded) {
}
