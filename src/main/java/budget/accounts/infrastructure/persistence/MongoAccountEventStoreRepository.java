package budget.accounts.infrastructure.persistence;

import budget.accounts.domain.AccountId;
import budget.accounts.domain.repository.AccountEventStoreRepository;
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
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Repository;

/**
 * MongoDB event store: one raw document per event in {@code account_events}.
 * Append-only: no code path updates or deletes a stored event.
 */
@Repository
public class MongoAccountEventStoreRepository implements AccountEventStoreRepository {

    static final String COLLECTION = "account_events";

    private final MongoCollection<Document> events;

    public MongoAccountEventStoreRepository(MongoTemplate mongoTemplate) {
        this.events = mongoTemplate.getDb().getCollection(COLLECTION);
        // The atomic append guard: a second event at an existing (aggregateId, sequenceNumber) is rejected.
        this.events.createIndex(
                Indexes.ascending("aggregateId", "sequenceNumber"), new IndexOptions().unique(true));
    }

    @Override
    public List<StoredEvent> saveEvents(
            AccountId accountId, List<? extends DomainEvent> newEvents, long expectedVersion) {
        if (newEvents.isEmpty()) {
            return List.of();
        }
        String aggregateId = accountId.value();

        // Early, readable failure only. The unique index below is what actually guards the append.
        long current = currentVersion(aggregateId);
        if (current != expectedVersion) {
            throw conflict(aggregateId, expectedVersion, current, null);
        }

        // Positions are assigned here, continuing from expectedVersion; never MAX(sequenceNumber)+1.
        List<Document> documents = new ArrayList<>();
        long sequenceNumber = expectedVersion;
        for (DomainEvent event : newEvents) {
            documents.add(AccountEventSerializer.toDocument(aggregateId, ++sequenceNumber, event));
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
        return documents.stream().map(AccountEventSerializer::toStoredEvent).toList();
    }

    @Override
    public List<StoredEvent> loadEvents(AccountId accountId) {
        return events.find(new Document("aggregateId", accountId.value()))
                .sort(Sorts.ascending("sequenceNumber"))
                .map(AccountEventSerializer::toStoredEvent)
                .into(new ArrayList<>());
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
        String message = "Stale write for account " + aggregateId + ": expected version " + expectedVersion
                + (current == null ? ", but the stream has moved on" : ", but current version is " + current);
        return new ConcurrencyConflictException(message, cause);
    }
}
