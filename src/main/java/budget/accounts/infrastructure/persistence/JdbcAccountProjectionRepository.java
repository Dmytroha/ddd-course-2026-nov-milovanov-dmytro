package budget.accounts.infrastructure.persistence;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** PostgreSQL implementation of the projection repository (plain SQL, one statement per operation). */
@Repository
class JdbcAccountProjectionRepository implements AccountProjectionRepository {

    private final JdbcClient jdbc;

    JdbcAccountProjectionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean insertIfAbsent(AccountProjectionRow row) {
        return jdbc.sql("""
                        INSERT INTO accounts_projection (account_id, owner, balance, created_date, last_sequence_number)
                        VALUES (:id, :owner, :balance, :created, :seq)
                        ON CONFLICT (account_id) DO NOTHING
                        """)
                .param("id", row.accountId())
                .param("owner", row.owner())
                .param("balance", row.balance())
                .param("created", Timestamp.from(row.createdDate()))
                .param("seq", row.lastSequenceNumber())
                .update() == 1;
    }

    @Override
    public boolean applyDeltaIfNewer(UUID accountId, BigDecimal delta, long sequenceNumber) {
        return jdbc.sql("""
                        UPDATE accounts_projection
                           SET balance = balance + :delta, last_sequence_number = :seq
                         WHERE account_id = :id AND last_sequence_number < :seq
                        """)
                .param("delta", delta)
                .param("seq", sequenceNumber)
                .param("id", accountId)
                .update() == 1;
    }

    @Override
    public Optional<AccountProjectionRow> findById(UUID accountId) {
        return jdbc.sql("""
                        SELECT account_id, owner, balance, created_date, last_sequence_number
                          FROM accounts_projection WHERE account_id = :id
                        """)
                .param("id", accountId)
                .query((rs, n) -> new AccountProjectionRow(
                        rs.getObject("account_id", UUID.class),
                        rs.getString("owner"),
                        rs.getBigDecimal("balance"),
                        rs.getTimestamp("created_date").toInstant(),
                        rs.getLong("last_sequence_number")))
                .optional();
    }
}
