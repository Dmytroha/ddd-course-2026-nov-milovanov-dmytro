package budget.accounts.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import budget.accounts.application.service.AccountService;
import budget.accounts.domain.Account;
import budget.accounts.domain.AccountId;
import budget.accounts.domain.event.AccountOpened;
import budget.accounts.domain.event.MoneyDeposited;
import budget.accounts.domain.event.MoneyWithdrawn;
import budget.accounts.domain.repository.AccountEventStoreRepository;
import budget.shared.domain.Money;
import budget.shared.domain.StoredEvent;
import budget.shared.domain.UserId;
import budget.support.StoresIntegrationTest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;

/** Full stack: real AccountService + real Mongo repository + real MongoDB. */
class AccountEventStoreIT extends StoresIntegrationTest {

    @Autowired AccountService service;
    @Autowired AccountEventStoreRepository repository;
    @Autowired MongoTemplate mongo;

    @Test
    void eventsRoundTripThroughMongoInOrderAndReplayToTheExpectedBalance() {
        AccountId id = service.createAccount(new UserId("user-42"), Money.of("500.00"));
        service.depositToAccount(id, Money.of("3000"));
        service.withdrawFromAccount(id, Money.of("120"));

        List<StoredEvent> stored = repository.loadEvents(id);

        assertThat(stored).hasSize(3);
        assertThat(stored).extracting(StoredEvent::sequenceNumber).containsExactly(1L, 2L, 3L);
        assertThat(stored.get(0).event()).isInstanceOfSatisfying(AccountOpened.class, e -> {
            assertThat(e.accountId()).isEqualTo(id);
            assertThat(e.ownerId()).isEqualTo(new UserId("user-42"));
            assertThat(e.initialAmount()).isEqualTo(Money.of(500));
        });
        assertThat(stored.get(1).event()).isInstanceOf(MoneyDeposited.class);
        assertThat(stored.get(2).event()).isInstanceOf(MoneyWithdrawn.class);

        Account replayed = Account.rehydrate(stored);
        assertThat(replayed.balance()).isEqualTo(Money.of(3380));
        assertThat(replayed.version()).isEqualTo(3);
    }

    @Test
    void documentsHaveTheAgreedShapeAndTheUniqueIndexExists() {
        AccountId id = service.createAccount(new UserId("u"), Money.of(10));

        var doc = mongo.getCollection("account_events")
                .find(new org.bson.Document("aggregateId", id.value())).first();

        assertThat(doc).isNotNull();
        assertThat(doc.getString("eventType")).isEqualTo("AccountOpened");
        assertThat(((Number) doc.get("sequenceNumber")).longValue()).isEqualTo(1L);
        assertThat(doc.get("payload")).isInstanceOf(org.bson.Document.class);
        assertThat(doc.getDate("occurredAt")).isNotNull();

        boolean uniqueCompositeIndex = mongo.getCollection("account_events").listIndexes().into(new java.util.ArrayList<>())
                .stream().anyMatch(i -> Boolean.TRUE.equals(i.getBoolean("unique"))
                        && i.get("key", org.bson.Document.class).keySet().equals(
                                new java.util.LinkedHashSet<>(List.of("aggregateId", "sequenceNumber"))));
        assertThat(uniqueCompositeIndex).isTrue();
    }

    @Test
    void streamsOfDifferentAccountsAreIndependent() {
        AccountId a = service.createAccount(new UserId("a"), Money.of(1));
        AccountId b = service.createAccount(new UserId("b"), Money.of(2));
        service.depositToAccount(a, Money.of(5));

        assertThat(repository.loadEvents(a)).hasSize(2);
        assertThat(repository.loadEvents(b)).hasSize(1);
        assertThat(repository.loadEvents(new AccountId("missing"))).isEmpty();
    }
}
