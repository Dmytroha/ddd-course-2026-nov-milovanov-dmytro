package budget.budgets.infrastructure.persistence;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** PostgreSQL implementation of the budgets projection repository (plain SQL, one statement per operation). */
@Repository
class JdbcBudgetsProjectionRepository implements BudgetsProjectionRepository {

    private final JdbcClient jdbc;

    JdbcBudgetsProjectionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void upsert(String period, UUID budgetId, BigDecimal limitAmount, long sequenceNumber) {
        // spent_amount is intentionally not updated on conflict: it is owned by BudgetConsumptionRecorded.
        jdbc.sql("""
                        INSERT INTO budgets_projection
                            (period, budget_id, limit_amount, spent_amount, is_exceeded, last_sequence_number)
                        VALUES (:period, :budgetId, :limit, 0, false, :seq)
                        ON CONFLICT (period) DO UPDATE
                           SET budget_id            = EXCLUDED.budget_id,
                               limit_amount         = EXCLUDED.limit_amount,
                               is_exceeded          = (budgets_projection.spent_amount > EXCLUDED.limit_amount),
                               last_sequence_number = EXCLUDED.last_sequence_number
                         WHERE budgets_projection.last_sequence_number < EXCLUDED.last_sequence_number
                        """)
                .param("period", period)
                .param("budgetId", budgetId)
                .param("limit", limitAmount)
                .param("seq", sequenceNumber)
                .update();
    }

    @Override
    public void addSpending(String period, BigDecimal amount, long sequenceNumber) {
        jdbc.sql("""
                        UPDATE budgets_projection
                           SET spent_amount = spent_amount + :amount, last_sequence_number = :seq
                         WHERE period = :period AND last_sequence_number < :seq
                        """)
                .param("amount", amount)
                .param("seq", sequenceNumber)
                .param("period", period)
                .update();
    }

    @Override
    public void markExceeded(String period, long sequenceNumber) {
        jdbc.sql("""
                        UPDATE budgets_projection
                           SET is_exceeded = true, last_sequence_number = :seq
                         WHERE period = :period AND last_sequence_number < :seq
                        """)
                .param("seq", sequenceNumber)
                .param("period", period)
                .update();
    }

    @Override
    public Optional<BudgetsProjectionRow> findByPeriod(String period) {
        return jdbc.sql("""
                        SELECT period, budget_id, limit_amount, spent_amount, is_exceeded, last_sequence_number
                          FROM budgets_projection WHERE period = :period
                        """)
                .param("period", period)
                .query((rs, n) -> new BudgetsProjectionRow(
                        rs.getString("period"),
                        rs.getObject("budget_id", UUID.class),
                        rs.getBigDecimal("limit_amount"),
                        rs.getBigDecimal("spent_amount"),
                        rs.getBoolean("is_exceeded"),
                        rs.getLong("last_sequence_number")))
                .optional();
    }
}
