package budget.budgets.domain.repository;

import budget.budgets.domain.Budget;
import budget.budgets.domain.BudgetId;
import budget.budgets.domain.BudgetPeriod;
import budget.shared.domain.DomainEvent;
import budget.shared.domain.StoredEvent;
import java.util.List;
import java.util.Optional;

/** Command-side repository of Budget streams in the event store. Speaks domain language only. */
public interface BudgetRepository {

    /** The budget defined for the period, rebuilt from its events; empty if none was ever defined. */
    Optional<Budget> loadByPeriod(BudgetPeriod period);

    /**
     * Appends new events, numbered expectedVersion+1, expectedVersion+2, ...
     *
     * @param expectedVersion the version the aggregate was loaded at (0 for a new budget)
     * @throws budget.shared.domain.ConcurrencyConflictException if the stream moved on (or, for a new budget,
     *         the period was claimed meanwhile); nothing is stored
     */
    List<StoredEvent> append(BudgetId budgetId, List<? extends DomainEvent> newEvents, long expectedVersion);
}
