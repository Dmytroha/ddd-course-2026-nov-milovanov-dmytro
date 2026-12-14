package budget.accounts.domain.event;

import budget.accounts.domain.AccountId;
import budget.shared.domain.DomainEvent;
import budget.shared.domain.Money;
import budget.shared.domain.UserId;
import java.time.Instant;

public record AccountOpened(AccountId accountId, UserId ownerId, Money initialAmount, Instant occurredAt)
        implements DomainEvent {
}
