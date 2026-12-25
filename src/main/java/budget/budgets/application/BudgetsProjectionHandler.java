package budget.budgets.application;

import budget.budgets.application.port.out.BudgetProjectionStore;
import budget.budgets.domain.event.BudgetConsumptionRecorded;
import budget.budgets.domain.event.BudgetDefined;
import budget.budgets.domain.event.BudgetExceeded;
import budget.shared.domain.StoredEvent;
import org.springframework.stereotype.Component;

/**
 * Projection event handler: the only path through which data enters the budgets read model.
 * It translates each event into a call on the {@link BudgetProjectionStore} port; it reads neither the aggregate
 * nor the event store and never touches persistence directly.
 *
 * <p>Idempotency: every stored event carries its position in the budget's stream ({@code sequenceNumber}) and the
 * row remembers the last one applied ({@code last_sequence_number}). Each update is guarded in one atomic
 * statement by {@code last_sequence_number < :seq}, so a re-delivered event is a no-op.
 *
 * <p>Ownership of columns: {@code spent_amount} belongs to BudgetConsumptionRecorded, {@code is_exceeded} is set by
 * BudgetExceeded (and recalculated against the new limit when a period is redefined).
 */
@Component
public class BudgetsProjectionHandler {

    private final BudgetProjectionStore store;

    public BudgetsProjectionHandler(BudgetProjectionStore store) {
        this.store = store;
    }

    public void on(StoredEvent stored) {
        switch (stored.event()) {
            case BudgetDefined e ->
                    store.upsertByPeriod(e.period(), e.budgetId(), e.limitAmount(), stored.sequenceNumber());
            case BudgetConsumptionRecorded e ->
                    store.addSpending(e.period(), e.amount(), stored.sequenceNumber());
            case BudgetExceeded e -> store.markExceeded(e.period(), stored.sequenceNumber());
            default -> {
                // Not a budget event this projection cares about.
            }
        }
    }
}
