package budget.budgets.api;

import static org.assertj.core.api.Assertions.assertThat;

import budget.budgets.application.BudgetsProjectionHandler;
import budget.budgets.domain.repository.BudgetRepository;
import budget.budgets.infrastructure.persistence.BudgetsProjectionRepository;
import budget.support.ApiIntegrationTest;
import budget.support.TestPeriods;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** The projection handler is replaced by a no-op: if the command side wrote the read model itself, a row would appear (AC13). */
class BudgetCommandSideDoesNotWriteProjectionIT extends ApiIntegrationTest {

    @MockitoBean BudgetsProjectionHandler noOpHandler;
    @Autowired BudgetsProjectionRepository projection;
    @Autowired BudgetRepository repository;

    @Test
    void commandPathContainsNoReadModelWrites() {
        var period = TestPeriods.fresh();

        HttpResponse<String> created =
                post("/budgets", "{\"period\":\"" + period + "\",\"limitAmount\":1000}");

        assertThat(created.statusCode()).isEqualTo(201);
        assertThat(repository.loadByPeriod(period)).isPresent();
        assertThat(projection.findByPeriod(period.toString())).isEmpty();
        assertThat(get("/budgets/" + period).statusCode()).isEqualTo(404);
    }
}
