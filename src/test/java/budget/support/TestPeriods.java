package budget.support;

import budget.budgets.domain.BudgetPeriod;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Integration tests share one PostgreSQL read model, and budgets are keyed by period, so every test takes a
 * random period (year 1000..8999) and never depends on rows of other tests.
 */
public final class TestPeriods {

    private TestPeriods() {
    }

    public static BudgetPeriod fresh() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        return new BudgetPeriod(random.nextInt(1000, 9000), random.nextInt(1, 13));
    }
}
