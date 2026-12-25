package budget.budgets.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import budget.budgets.application.port.out.BudgetViews;
import budget.budgets.domain.BudgetNotFoundException;
import budget.budgets.domain.BudgetPeriod;
import budget.shared.domain.Money;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The query service reads only through the BudgetViews port (AC7, AC14). */
class BudgetQueryServiceTest {

    private static final BudgetPeriod MAY = new BudgetPeriod(2026, 5);
    private static final BudgetView VIEW = new BudgetView(MAY, Money.of(1000), Money.of(150), false);

    @Test
    void returnsTheViewOfThePort() {
        BudgetViews views = period -> period.equals(MAY) ? Optional.of(VIEW) : Optional.empty();

        assertThat(new BudgetQueryService(views).findByPeriod(MAY)).isEqualTo(VIEW);
    }

    @Test
    void unknownPeriodIsNotFound() {
        BudgetQueryService service = new BudgetQueryService(period -> Optional.empty());

        assertThatThrownBy(() -> service.findByPeriod(MAY)).isInstanceOf(BudgetNotFoundException.class);
    }
}
