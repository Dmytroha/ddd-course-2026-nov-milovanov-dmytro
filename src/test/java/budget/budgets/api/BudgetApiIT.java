package budget.budgets.api;

import static org.assertj.core.api.Assertions.assertThat;

import budget.budgets.domain.Budget;
import budget.budgets.domain.BudgetPeriod;
import budget.budgets.domain.repository.BudgetRepository;
import budget.budgets.infrastructure.persistence.BudgetsProjectionRepository;
import budget.budgets.infrastructure.persistence.BudgetsProjectionRow;
import budget.budgets.application.BudgetService;
import budget.shared.domain.Money;
import budget.support.ApiIntegrationTest;
import budget.support.TestPeriods;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** End to end over real HTTP: POST -> command -> MongoDB events -> projection -> PostgreSQL -> GET (AC6, AC7, AC14). */
class BudgetApiIT extends ApiIntegrationTest {

    @Autowired BudgetsProjectionRepository projection;
    @Autowired BudgetRepository repository;
    @Autowired BudgetService service;

    private static String body(BudgetPeriod period, String limit) {
        return "{\"period\":\"" + period + "\",\"limitAmount\":" + limit + "}";
    }

    @Test
    void postThenGetRoundTrip() {
        BudgetPeriod period = TestPeriods.fresh();

        HttpResponse<String> created = post("/budgets", body(period, "1000"));

        assertThat(created.statusCode()).isEqualTo(201);
        assertThat(UUID.fromString(json(created, "$.budgetId"))).isNotNull();
        assertThat(json(created, "$.period")).isEqualTo(period.toString());
        assertThat(created.headers().firstValue("Location")).contains("/budgets/" + period);

        HttpResponse<String> fetched = get("/budgets/" + period);
        assertThat(fetched.statusCode()).isEqualTo(200);
        assertThat(json(fetched, "$.period")).isEqualTo(period.toString());
        assertThat(number(fetched, "$.limitAmount")).isEqualByComparingTo("1000");
        assertThat(number(fetched, "$.amountSpent")).isEqualByComparingTo("0");
        assertThat(json(fetched, "$.isExceeded")).isEqualTo("false");
        assertThat(fetched.body()).contains("\"limitAmount\":1000,").contains("\"amountSpent\":0,");

        BudgetsProjectionRow row = projection.findByPeriod(period.toString()).orElseThrow();
        assertThat(row.limitAmount()).isEqualByComparingTo("1000");
        assertThat(row.spentAmount()).isEqualByComparingTo("0");
        assertThat(row.budgetId()).hasToString(json(created, "$.budgetId"));
    }

    @Test
    void spendingIsVisibleThroughTheApiAndOverspendIsFlagged() {
        BudgetPeriod period = TestPeriods.fresh();
        post("/budgets", body(period, "1000"));

        service.recordSpending(period, Money.of(600));
        assertThat(number(get("/budgets/" + period), "$.amountSpent")).isEqualByComparingTo("600");
        assertThat(json(get("/budgets/" + period), "$.isExceeded")).isEqualTo("false");

        service.recordSpending(period, Money.of(500));
        HttpResponse<String> fetched = get("/budgets/" + period);
        assertThat(number(fetched, "$.amountSpent")).isEqualByComparingTo("1100");
        assertThat(json(fetched, "$.isExceeded")).isEqualTo("true");
        BudgetsProjectionRow row = projection.findByPeriod(period.toString()).orElseThrow();
        assertThat(row.spentAmount()).isEqualByComparingTo("1100");
        assertThat(row.exceeded()).isTrue();
    }

    @Test
    void secondPostForTheSamePeriodRedefinesIt() {
        BudgetPeriod period = TestPeriods.fresh();
        HttpResponse<String> first = post("/budgets", body(period, "1000"));
        service.recordSpending(period, Money.of(1100));

        HttpResponse<String> second = post("/budgets", body(period, "2000.50"));

        assertThat(second.statusCode()).isEqualTo(201);
        assertThat(json(second, "$.budgetId")).isEqualTo(json(first, "$.budgetId"));
        HttpResponse<String> fetched = get("/budgets/" + period);
        assertThat(number(fetched, "$.limitAmount")).isEqualByComparingTo("2000.5");
        assertThat(number(fetched, "$.amountSpent")).isEqualByComparingTo("1100");
        assertThat(json(fetched, "$.isExceeded")).isEqualTo("false");
        Budget aggregate = repository.loadByPeriod(period).orElseThrow();
        assertThat(aggregate.limitAmount()).isEqualTo(Money.of("2000.5"));
        assertThat(aggregate.overBudget()).isFalse();
    }

    @Test
    void missingPeriodIs404AndInvalidInputIs4xx() {
        HttpResponse<String> missing = get("/budgets/" + TestPeriods.fresh());
        assertThat(missing.statusCode()).isEqualTo(404);
        assertThat(json(missing, "$.error")).isEqualTo("budget-not-found");
        assertThat(json(missing, "$.message")).isEqualTo("Budget not found");

        assertThat(post("/budgets", "{\"period\":\"2026-05\",\"limitAmount\":-1}").statusCode()).isEqualTo(400);
        assertThat(post("/budgets", "{\"period\":\"2026-13\",\"limitAmount\":1000}").statusCode()).isEqualTo(400);
        assertThat(post("/budgets", "{\"period\":\"nope\",\"limitAmount\":1000}").statusCode()).isEqualTo(400);
        assertThat(post("/budgets", "{\"period\":\"2026-05\"}").statusCode()).isEqualTo(400);
        assertThat(get("/budgets/2026-13").statusCode()).isBetween(400, 499);
    }
}
