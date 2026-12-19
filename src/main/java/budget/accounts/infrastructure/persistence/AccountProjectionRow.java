package budget.accounts.infrastructure.persistence;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** One row of accounts_projection. A flat data carrier: no business rules. */
public record AccountProjectionRow(
        UUID accountId, String owner, BigDecimal balance, Instant createdDate, long lastSequenceNumber) {
}
