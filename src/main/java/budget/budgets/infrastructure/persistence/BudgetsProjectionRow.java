package budget.budgets.infrastructure.persistence;

import java.math.BigDecimal;
import java.util.UUID;

/** One row of budgets_projection. A flat data carrier: no business rules. */
public record BudgetsProjectionRow(
        String period, UUID budgetId, BigDecimal limitAmount, BigDecimal spentAmount, boolean exceeded,
        long lastSequenceNumber) {
}
