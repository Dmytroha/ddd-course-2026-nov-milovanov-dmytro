package budget.budgets.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** The period is an immutable value, equal by value, and refuses an invalid month at construction (AC9). */
class BudgetPeriodTest {

    @Test
    void equalByValueAndRendersAsYearMonth() {
        assertThat(new BudgetPeriod(2026, 5)).isEqualTo(BudgetPeriod.parse("2026-05"));
        assertThat(new BudgetPeriod(2026, 5).hashCode()).isEqualTo(BudgetPeriod.parse("2026-05").hashCode());
        assertThat(new BudgetPeriod(2026, 5)).hasToString("2026-05");
        assertThat(new BudgetPeriod(2026, 12)).hasToString("2026-12");
    }

    @Test
    void invalidMonthIsRefusedWhenCreated() {
        assertThatThrownBy(() -> new BudgetPeriod(2026, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new BudgetPeriod(2026, 13)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> BudgetPeriod.parse("2026-13")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> BudgetPeriod.parse("2026-00")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void malformedTextIsRefused() {
        for (String text : new String[] {"", "2026", "2026-5", "26-05", "2026/05", "May 2026", " 2026-05", null}) {
            assertThatThrownBy(() -> BudgetPeriod.parse(text)).isInstanceOf(IllegalArgumentException.class);
        }
    }
}
