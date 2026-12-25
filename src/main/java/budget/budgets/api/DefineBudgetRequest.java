package budget.budgets.api;

import java.math.BigDecimal;

/** Body of POST /budgets. {@code limitAmount} is a JSON number. */
public record DefineBudgetRequest(String period, BigDecimal limitAmount) {
}
