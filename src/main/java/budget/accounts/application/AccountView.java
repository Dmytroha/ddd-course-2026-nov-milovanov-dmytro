package budget.accounts.application;

import budget.accounts.domain.AccountId;
import budget.shared.domain.Money;
import budget.shared.domain.UserId;
import java.time.Instant;

/** Read-side DTO: the current state of one account as the query side serves it. */
public record AccountView(AccountId id, UserId owner, Money balance, Instant createdDate) {
}
