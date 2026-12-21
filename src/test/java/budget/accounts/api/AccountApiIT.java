package budget.accounts.api;

import static org.assertj.core.api.Assertions.assertThat;

import budget.accounts.application.AccountsProjectionHandler;
import budget.accounts.domain.AccountId;
import budget.accounts.domain.event.AccountOpened;
import budget.accounts.domain.event.MoneyDeposited;
import budget.accounts.domain.event.MoneyWithdrawn;
import budget.accounts.domain.repository.AccountEventStoreRepository;
import budget.accounts.infrastructure.persistence.AccountProjectionRepository;
import budget.accounts.infrastructure.persistence.AccountProjectionRow;
import budget.shared.domain.StoredEvent;
import budget.support.ApiIntegrationTest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** End to end: HTTP -> command -> MongoDB events -> projection handler -> PostgreSQL -> HTTP query. */
class AccountApiIT extends ApiIntegrationTest {

    @Autowired AccountEventStoreRepository eventStore;
    @Autowired AccountProjectionRepository projection;
    @Autowired AccountsProjectionHandler handler;

    @Test
    void createAccountAndRetrieveById() {
        HttpResponse<String> created =
                post("/accounts", "{\"owner\":\"user-olena\",\"initialDeposit\":250}");

        assertThat(created.statusCode()).isEqualTo(201);
        String id = json(created, "$.id");
        assertThat(UUID.fromString(id)).isNotNull();
        assertThat(created.headers().firstValue("Location")).contains("/accounts/" + id);

        HttpResponse<String> fetched = get("/accounts/" + id);
        assertThat(fetched.statusCode()).isEqualTo(200);
        assertThat(json(fetched, "$.id")).isEqualTo(id);
        assertThat(json(fetched, "$.owner")).isEqualTo("user-olena");
        assertThat(number(fetched, "$.balance")).isEqualByComparingTo("250");
        assertThat(json(fetched, "$.createdDate")).isNotBlank();

        AccountProjectionRow row = projection.findById(UUID.fromString(id)).orElseThrow();
        assertThat(row.owner()).isEqualTo("user-olena");
        assertThat(row.balance()).isEqualByComparingTo("250");
        assertThat(row.lastSequenceNumber()).isEqualTo(1);
        assertThat(row.createdDate()).isEqualTo(eventStore.loadEvents(new AccountId(id)).get(0).occurredAt());
    }

    @Test
    void projectionUpdatedOnDepositAndWithdraw() {
        String id = openAccount("user-a", "100");

        assertThat(post("/accounts/" + id + "/deposit", "{\"amount\":50}").statusCode()).isBetween(200, 299);
        assertThat(post("/accounts/" + id + "/withdraw", "{\"amount\":30.5}").statusCode()).isBetween(200, 299);

        assertThat(number(get("/accounts/" + id), "$.balance")).isEqualByComparingTo("119.5");
        List<StoredEvent> events = eventStore.loadEvents(new AccountId(id));
        assertThat(events).extracting(e -> e.event().getClass().getSimpleName()).containsExactly(
                "AccountOpened", "MoneyDeposited", "MoneyWithdrawn");
        assertThat(projection.findById(UUID.fromString(id)).orElseThrow().lastSequenceNumber()).isEqualTo(3);
    }

    @Test
    void withdrawExceedingBalanceReturns422() {
        String id = openAccount("user-b", "100");

        HttpResponse<String> response = post("/accounts/" + id + "/withdraw", "{\"amount\":200}");

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat(json(response, "$.error")).isEqualTo("insufficient-funds");
        assertThat(json(response, "$.message")).isNotBlank();
        assertThat(projection.findById(UUID.fromString(id)).orElseThrow().balance()).isEqualByComparingTo("100");
        assertThat(eventStore.loadEvents(new AccountId(id)))
                .noneMatch(e -> e.event() instanceof MoneyWithdrawn);
    }

    @Test
    void invalidInputAndUnknownAccountsUseTheErrorConvention() {
        assertThat(post("/accounts", "{\"owner\":\"u\",\"initialDeposit\":-1}").statusCode()).isEqualTo(422);
        assertThat(post("/accounts", "{\"owner\":\"u\",\"initialDeposit\":\"abc\"}").statusCode()).isEqualTo(400);
        assertThat(post("/accounts", "{\"owner\":\"u\"}").statusCode()).isEqualTo(400);

        HttpResponse<String> missing = get("/accounts/" + UUID.randomUUID());
        assertThat(missing.statusCode()).isEqualTo(404);
        assertThat(json(missing, "$.error")).isEqualTo("account-not-found");
        assertThat(json(missing, "$.message")).isNotBlank();
        assertThat(get("/accounts/not-a-uuid").statusCode()).isEqualTo(404);
        assertThat(post("/accounts/" + UUID.randomUUID() + "/deposit", "{\"amount\":1}").statusCode()).isEqualTo(404);
        assertThat(post("/accounts/" + UUID.randomUUID() + "/withdraw", "{\"amount\":1}").statusCode()).isEqualTo(404);
    }

    @Test
    void duplicateDeliveryOfEventsLeavesTheProjectionUnchanged() {
        String id = openAccount("user-c", "100");
        post("/accounts/" + id + "/deposit", "{\"amount\":50}");
        post("/accounts/" + id + "/withdraw", "{\"amount\":20}");
        AccountProjectionRow once = projection.findById(UUID.fromString(id)).orElseThrow();
        assertThat(once.balance()).isEqualByComparingTo("130");

        // The broker re-delivers the whole stream.
        eventStore.loadEvents(new AccountId(id)).forEach(handler::on);

        AccountProjectionRow twice = projection.findById(UUID.fromString(id)).orElseThrow();
        assertThat(twice.balance()).isEqualByComparingTo("130");
        assertThat(twice.lastSequenceNumber()).isEqualTo(once.lastSequenceNumber());
        assertThat(number(get("/accounts/" + id), "$.balance")).isEqualByComparingTo("130");
    }
}
