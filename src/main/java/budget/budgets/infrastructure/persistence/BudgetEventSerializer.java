package budget.budgets.infrastructure.persistence;

import budget.budgets.domain.BudgetId;
import budget.budgets.domain.BudgetPeriod;
import budget.budgets.domain.event.BudgetConsumptionRecorded;
import budget.budgets.domain.event.BudgetDefined;
import budget.budgets.domain.event.BudgetExceeded;
import budget.shared.domain.DomainEvent;
import budget.shared.domain.Money;
import budget.shared.domain.StoredEvent;
import java.time.Instant;
import java.util.Date;
import org.bson.Document;
import org.bson.types.Decimal128;

/**
 * Maps budget events to and from raw MongoDB documents; eventType is the discriminator. The period is also stored
 * at the top level so a budget stream can be found by period.
 */
final class BudgetEventSerializer {

    static final String BUDGET_DEFINED = "BudgetDefined";
    static final String BUDGET_CONSUMPTION_RECORDED = "BudgetConsumptionRecorded";
    static final String BUDGET_EXCEEDED = "BudgetExceeded";

    private BudgetEventSerializer() {
    }

    static Document toDocument(String aggregateId, long sequenceNumber, DomainEvent event) {
        Document payload = new Document();
        String type;
        String period;
        switch (event) {
            case BudgetDefined e -> {
                type = BUDGET_DEFINED;
                period = e.period().toString();
                payload.append("limitAmount", decimal(e.limitAmount()));
            }
            case BudgetConsumptionRecorded e -> {
                type = BUDGET_CONSUMPTION_RECORDED;
                period = e.period().toString();
                payload.append("amount", decimal(e.amount()));
            }
            case BudgetExceeded e -> {
                type = BUDGET_EXCEEDED;
                period = e.period().toString();
                payload.append("amountOver", decimal(e.amountOver()));
            }
            default -> throw new IllegalArgumentException("Unknown event type: " + event.getClass().getName());
        }
        return new Document()
                .append("aggregateId", aggregateId)
                .append("sequenceNumber", sequenceNumber)
                .append("eventType", type)
                .append("period", period)
                .append("payload", payload)
                .append("occurredAt", Date.from(event.occurredAt()));
    }

    static StoredEvent toStoredEvent(Document doc) {
        BudgetId id = new BudgetId(doc.getString("aggregateId"));
        BudgetPeriod period = BudgetPeriod.parse(doc.getString("period"));
        Instant occurredAt = doc.getDate("occurredAt").toInstant();
        Document payload = doc.get("payload", Document.class);
        String type = doc.getString("eventType");
        DomainEvent event = switch (type) {
            case BUDGET_DEFINED -> new BudgetDefined(id, period, money(payload, "limitAmount"), occurredAt);
            case BUDGET_CONSUMPTION_RECORDED ->
                    new BudgetConsumptionRecorded(id, period, money(payload, "amount"), occurredAt);
            case BUDGET_EXCEEDED -> new BudgetExceeded(id, period, money(payload, "amountOver"), occurredAt);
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
