package budget.accounts.domain.event;

import budget.accounts.domain.AccountId;
import budget.shared.domain.DomainEvent;
import budget.shared.domain.Money;
import java.time.Instant;

public record MoneyDeposited(AccountId accountId, Money amount, Instant occurredAt) implements DomainEvent {
}
