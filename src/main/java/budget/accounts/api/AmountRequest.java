package budget.accounts.api;

import java.math.BigDecimal;

/** Body of POST /accounts/{id}/deposit and /withdraw. */
public record AmountRequest(BigDecimal amount) {
}
