package budget.budgets.application;

import budget.budgets.domain.Budget;
import budget.budgets.domain.BudgetId;
import budget.budgets.domain.BudgetNotFoundException;
import budget.budgets.domain.BudgetPeriod;
import budget.budgets.domain.repository.BudgetRepository;
import budget.shared.domain.Money;
import budget.shared.domain.StoredEvent;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Command handling: load -> execute -> save. Contains no invariant checks; the Budget aggregate decides.
 *
 * <p>After the events are persisted it hands the returned {@link StoredEvent}s to the projection handler
 * (synchronous bridge to the read model). It never writes the read model itself. Event store and read model are
 * separate databases, so this is not one transaction: if the projection fails the events stay stored.
 */
@Service
public class BudgetService {

    private final BudgetRepository repository;
    private final BudgetsProjectionHandler projectionHandler;

    public BudgetService(BudgetRepository repository, BudgetsProjectionHandler projectionHandler) {
        this.repository = repository;
        this.projectionHandler = projectionHandler;
    }

    /** Defines the budget of a period, or redefines it if one exists (same budget id, new limit). */
    public BudgetId defineBudget(BudgetPeriod period, Money limit) {
        Budget budget = repository.loadByPeriod(period).orElseGet(Budget::empty);
        budget.setBudget(period, limit);
        save(budget);
        return budget.budgetId();
    }

    /** Records a spend against the budget of the period; unknown period -> {@link BudgetNotFoundException}. */
    public void recordSpending(BudgetPeriod period, Money amount) {
        Budget budget = repository.loadByPeriod(period).orElseThrow(() -> new BudgetNotFoundException(period));
        budget.recordSpending(amount);
        save(budget);
    }

    private void save(Budget budget) {
        List<StoredEvent> stored =
                repository.append(budget.budgetId(), budget.getDomainEvents(), budget.version());
        budget.clearDomainEvents();
        stored.forEach(projectionHandler::on);
    }
}
