package budget.accounts.api;

import java.math.BigDecimal;

/** Body of POST /accounts. Amounts are JSON numbers. */
public record CreateAccountRequest(String owner, BigDecimal initialDeposit) {
}
