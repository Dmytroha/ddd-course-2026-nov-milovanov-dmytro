package budget.budgets.infrastructure.persistence;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

/**
 * Query-side store of budgets_projection, keyed by period. Not the event store repository: it is used only by
 * {@link BudgetProjectionAdapter}, never by the application layer and never by the command side.
 */
public interface BudgetsProjectionRepository {

    /**
     * INSERT ... ON CONFLICT (period) DO UPDATE ... WHERE last_sequence_number &lt; seq. spent_amount is never
     * overwritten; is_exceeded is recalculated against the new limit.
     */
    void upsert(String period, UUID budgetId, BigDecimal limitAmount, long sequenceNumber);

    /** Atomic "UPDATE ... WHERE last_sequence_number &lt; seq". */
    void addSpending(String period, BigDecimal amount, long sequenceNumber);

    /** Atomic "UPDATE ... SET is_exceeded = true WHERE last_sequence_number &lt; seq". */
    void markExceeded(String period, long sequenceNumber);

    Optional<BudgetsProjectionRow> findByPeriod(String period);
}
