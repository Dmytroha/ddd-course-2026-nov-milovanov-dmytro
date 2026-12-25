package budget.budgets.application.port.out;

import budget.budgets.domain.BudgetId;
import budget.budgets.domain.BudgetPeriod;
import budget.shared.domain.Money;

/**
 * Write port of the budgets read model. Only the projection handler uses it. Every operation is atomic and
 * idempotent: it applies only if {@code sequenceNumber} is greater than the one already applied to the row.
 */
public interface BudgetProjectionStore {

    /**
     * Upsert by period. A new row starts with spent 0 and not exceeded. An existing row gets the new budget id and
     * limit, keeps its spent amount, and its exceeded flag is recalculated against the new limit.
     */
    void upsertByPeriod(BudgetPeriod period, BudgetId budgetId, Money limitAmount, long sequenceNumber);

    /** Adds {@code amount} to the spent total of the period. */
    void addSpending(BudgetPeriod period, Money amount, long sequenceNumber);

    /** Flags the period as exceeded. */
    void markExceeded(BudgetPeriod period, long sequenceNumber);
}
