package budget.budgets.infrastructure.persistence;

import budget.budgets.domain.Budget;
import budget.budgets.domain.BudgetId;
import budget.budgets.domain.BudgetPeriod;
import budget.budgets.domain.repository.BudgetRepository;
import budget.shared.domain.ConcurrencyConflictException;
import budget.shared.domain.DomainEvent;
import budget.shared.domain.StoredEvent;
import com.mongodb.ErrorCategory;
import com.mongodb.MongoBulkWriteException;
import com.mongodb.MongoWriteException;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Indexes;
import com.mongodb.client.model.Sorts;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Repository;

/**
 * Budget streams in the same MongoDB database as the account events, in their own collection
 * {@code budget_events}: one raw document per event, append-only, with the same optimistic-concurrency guard
 * (unique index on aggregateId + sequenceNumber) as the account event store.
 *
 * <p>A budget is looked up by period. The first event of a stream (sequenceNumber 1) is unique per period, so two
 * concurrent first definitions of one period cannot create two budgets: the loser gets a concurrency conflict.
 */
@Repository
class MongoBudgetRepository implements BudgetRepository {

    static final String COLLECTION = "budget_events";

    private final MongoCollection<Document> events;

    MongoBudgetRepository(MongoTemplate mongoTemplate) {
        this.events = mongoTemplate.getDb().getCollection(COLLECTION);
        this.events.createIndex(
                Indexes.ascending("aggregateId", "sequenceNumber"), new IndexOptions().unique(true));
        this.events.createIndex(
                Indexes.ascending("period"),
                new IndexOptions().unique(true).partialFilterExpression(new Document("sequenceNumber", 1)));
    }

    @Override
    public Optional<Budget> loadByPeriod(BudgetPeriod period) {
        Document first = events.find(new Document("period", period.toString()).append("sequenceNumber", 1)).first();
        if (first == null) {
            return Optional.empty();
        }
        List<StoredEvent> history = events.find(new Document("aggregateId", first.getString("aggregateId")))
                .sort(Sorts.ascending("sequenceNumber"))
                .map(BudgetEventSerializer::toStoredEvent)
                .into(new ArrayList<>());
        return Optional.of(Budget.rehydrate(history));
    }

    @Override
    public List<StoredEvent> append(BudgetId budgetId, List<? extends DomainEvent> newEvents, long expectedVersion) {
        if (newEvents.isEmpty()) {
            return List.of();
        }
        String aggregateId = budgetId.value();

        long current = currentVersion(aggregateId);
        if (current != expectedVersion) {
            throw conflict(aggregateId, expectedVersion, current, null);
        }

        List<Document> documents = new ArrayList<>();
        long sequenceNumber = expectedVersion;
        for (DomainEvent event : newEvents) {
            documents.add(BudgetEventSerializer.toDocument(aggregateId, ++sequenceNumber, event));
        }
        try {
            events.insertMany(documents);
        } catch (MongoBulkWriteException e) {
            if (e.getWriteErrors().stream().anyMatch(w -> w.getCategory() == ErrorCategory.DUPLICATE_KEY)) {
                throw conflict(aggregateId, expectedVersion, null, e);
            }
            throw e;
        } catch (MongoWriteException e) {
            if (e.getError().getCategory() == ErrorCategory.DUPLICATE_KEY) {
                throw conflict(aggregateId, expectedVersion, null, e);
            }
            throw e;
        }
        return documents.stream().map(BudgetEventSerializer::toStoredEvent).toList();
    }

    private long currentVersion(String aggregateId) {
        Document last = events.find(new Document("aggregateId", aggregateId))
                .sort(Sorts.descending("sequenceNumber"))
                .limit(1)
                .first();
        return last == null ? 0 : ((Number) last.get("sequenceNumber")).longValue();
    }

    private static ConcurrencyConflictException conflict(
            String aggregateId, long expectedVersion, Long current, Throwable cause) {
        String message = "Stale write for budget " + aggregateId + ": expected version " + expectedVersion
                + (current == null ? ", but the stream has moved on" : ", but current version is " + current);
        return new ConcurrencyConflictException(message, cause);
    }
}
