package budget.accounts.infrastructure.persistence;

import budget.accounts.domain.AccountId;
import budget.accounts.domain.event.AccountOpened;
import budget.accounts.domain.event.MoneyDeposited;
import budget.accounts.domain.event.MoneyWithdrawn;
import budget.shared.domain.DomainEvent;
import budget.shared.domain.Money;
import budget.shared.domain.StoredEvent;
import budget.shared.domain.UserId;
import java.time.Instant;
import java.util.Date;
import org.bson.Document;
import org.bson.types.Decimal128;

/** Maps account events to and from raw MongoDB documents; eventType is the discriminator. */
final class AccountEventSerializer {

    static final String ACCOUNT_OPENED = "AccountOpened";
    static final String MONEY_DEPOSITED = "MoneyDeposited";
    static final String MONEY_WITHDRAWN = "MoneyWithdrawn";

    private AccountEventSerializer() {
    }

    static Document toDocument(String aggregateId, long sequenceNumber, DomainEvent event) {
        Document payload = new Document();
        String type;
        switch (event) {
            case AccountOpened e -> {
                type = ACCOUNT_OPENED;
                payload.append("ownerId", e.ownerId().value()).append("initialAmount", decimal(e.initialAmount()));
            }
            case MoneyDeposited e -> {
                type = MONEY_DEPOSITED;
                payload.append("amount", decimal(e.amount()));
            }
            case MoneyWithdrawn e -> {
                type = MONEY_WITHDRAWN;
                payload.append("amount", decimal(e.amount()));
            }
            default -> throw new IllegalArgumentException("Unknown event type: " + event.getClass().getName());
        }
        return new Document()
                .append("aggregateId", aggregateId)
                .append("sequenceNumber", sequenceNumber)
                .append("eventType", type)
                .append("payload", payload)
                .append("occurredAt", Date.from(event.occurredAt()));
    }

    static StoredEvent toStoredEvent(Document doc) {
        AccountId id = new AccountId(doc.getString("aggregateId"));
        Instant occurredAt = doc.getDate("occurredAt").toInstant();
        Document payload = doc.get("payload", Document.class);
        String type = doc.getString("eventType");
        DomainEvent event = switch (type) {
            case ACCOUNT_OPENED -> new AccountOpened(
                    id, new UserId(payload.getString("ownerId")), money(payload, "initialAmount"), occurredAt);
            case MONEY_DEPOSITED -> new MoneyDeposited(id, money(payload, "amount"), occurredAt);
            case MONEY_WITHDRAWN -> new MoneyWithdrawn(id, money(payload, "amount"), occurredAt);
            default -> throw new IllegalStateException("Unknown event type in store: " + type);
        };
        return new StoredEvent(event, ((Number) doc.get("sequenceNumber")).longValue(), occurredAt);
    }

    // Decimal128 keeps the amount exact in MongoDB (no binary floating point).
    private static Decimal128 decimal(Money money) {
        return new Decimal128(money.amount());
    }

    private static Money money(Document payload, String field) {
        return new Money(payload.get(field, Decimal128.class).bigDecimalValue());
    }
}
