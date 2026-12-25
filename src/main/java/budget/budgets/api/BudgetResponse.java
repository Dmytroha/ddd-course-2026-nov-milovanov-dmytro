package budget.budgets.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

/** Body of GET /budgets/{period}. The JSON name of the flag is pinned to "isExceeded". */
public record BudgetResponse(
        String period, BigDecimal limitAmount, BigDecimal amountSpent, @JsonProperty("isExceeded") boolean isExceeded) {
}
