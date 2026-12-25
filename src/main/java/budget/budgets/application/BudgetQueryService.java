package budget.budgets.application;

import budget.budgets.application.port.out.BudgetViews;
import budget.budgets.domain.BudgetNotFoundException;
import budget.budgets.domain.BudgetPeriod;
import org.springframework.stereotype.Service;

/** Query side: reads only the read model, through the {@link BudgetViews} port. Never loads the aggregate. */
@Service
public class BudgetQueryService {

    private final BudgetViews views;

    public BudgetQueryService(BudgetViews views) {
        this.views = views;
    }

    public BudgetView findByPeriod(BudgetPeriod period) {
        return views.findByPeriod(period).orElseThrow(() -> new BudgetNotFoundException(period));
    }
}
