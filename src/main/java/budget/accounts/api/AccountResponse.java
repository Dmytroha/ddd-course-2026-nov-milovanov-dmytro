package budget.accounts.api;

import java.math.BigDecimal;

/** Body of GET /accounts/{id}. {@code createdDate} is ISO-8601. */
public record AccountResponse(String id, String owner, BigDecimal balance, String createdDate) {
}
