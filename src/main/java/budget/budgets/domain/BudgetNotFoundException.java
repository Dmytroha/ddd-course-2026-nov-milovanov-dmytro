package budget.budgets.domain;

/** No budget has been defined for the requested period. */
public class BudgetNotFoundException extends RuntimeException {

    private final BudgetPeriod period;

    public BudgetNotFoundException(BudgetPeriod period) {
        super("Budget not found");
        this.period = period;
    }

    public BudgetPeriod period() {
        return period;
    }
}
