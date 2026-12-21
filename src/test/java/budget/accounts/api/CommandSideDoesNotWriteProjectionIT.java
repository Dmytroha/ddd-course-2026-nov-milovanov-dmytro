package budget.accounts.api;

import static org.assertj.core.api.Assertions.assertThat;

import budget.accounts.application.AccountsProjectionHandler;
import budget.accounts.domain.AccountId;
import budget.accounts.domain.repository.AccountEventStoreRepository;
import budget.accounts.infrastructure.persistence.AccountProjectionRepository;
import budget.support.ApiIntegrationTest;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** The projection handler is replaced by a no-op: if the command side wrote the read model itself, a row would appear. */
class CommandSideDoesNotWriteProjectionIT extends ApiIntegrationTest {

    @MockitoBean AccountsProjectionHandler noOpHandler;
    @Autowired AccountProjectionRepository projection;
    @Autowired AccountEventStoreRepository eventStore;

    @Test
    void commandHandlerDoesNotDirectlyModifyProjection() {
        HttpResponse<String> created = post("/accounts", "{\"owner\":\"user-d\",\"initialDeposit\":10}");
        assertThat(created.statusCode()).isEqualTo(201);
        String id = json(created, "$.id");

        assertThat(eventStore.loadEvents(new AccountId(id))).hasSize(1);
        assertThat(projection.findById(UUID.fromString(id))).isEmpty();
        assertThat(get("/accounts/" + id).statusCode()).isEqualTo(404);
    }
}
