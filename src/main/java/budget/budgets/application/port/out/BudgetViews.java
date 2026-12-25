package budget.budgets.application.port.out;

import budget.budgets.application.BudgetView;
import budget.budgets.domain.BudgetPeriod;
import java.util.Optional;

/** Read port of the budgets read model. Implemented by an infrastructure adapter. */
public interface BudgetViews {

    Optional<BudgetView> findByPeriod(BudgetPeriod period);
}
