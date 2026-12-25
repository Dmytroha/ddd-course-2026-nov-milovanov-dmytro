package budget.budgets.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import budget.budgets.application.BudgetQueryService;
import budget.budgets.application.BudgetService;
import budget.budgets.application.BudgetView;
import budget.budgets.domain.BudgetId;
import budget.budgets.domain.BudgetNotFoundException;
import budget.budgets.domain.BudgetPeriod;
import budget.shared.domain.ConcurrencyConflictException;
import budget.shared.domain.Money;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** HTTP contract and the shared error mapping with the application layer mocked (AC7, AC14). */
@WebMvcTest(BudgetController.class)
class BudgetControllerTest {

    private static final String ID = "3f2c8f8e-6c1e-4b8e-9d57-0a8a2c1b7e11";
    private static final BudgetPeriod MAY = new BudgetPeriod(2026, 5);

    @Autowired MockMvc mvc;
    @MockitoBean BudgetService budgetService;
    @MockitoBean BudgetQueryService queryService;

    @Test
    void postReturns201WithBodyAndLocation() throws Exception {
        when(budgetService.defineBudget(MAY, Money.of(1000))).thenReturn(new BudgetId(ID));

        mvc.perform(post("/budgets").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"period\":\"2026-05\",\"limitAmount\":1000}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/budgets/2026-05"))
                .andExpect(jsonPath("$.budgetId").value(ID))
                .andExpect(jsonPath("$.period").value("2026-05"));
    }

    @Test
    void invalidInputIsA400AndNothingReachesTheService() throws Exception {
        for (String body : new String[] {
                "{\"period\":\"2026-05\",\"limitAmount\":-1}",
                "{\"period\":\"2026-13\",\"limitAmount\":1000}",
                "{\"period\":\"2026-00\",\"limitAmount\":1000}",
                "{\"period\":\"May\",\"limitAmount\":1000}",
                "{\"limitAmount\":1000}",
                "{\"period\":\"2026-05\"}",
                "{\"period\":\"2026-05\",\"limitAmount\":\"abc\"}",
                "{"}) {
            mvc.perform(post("/budgets").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("invalid-request"))
                    .andExpect(jsonPath("$.message").isNotEmpty());
        }
        verifyNoInteractions(budgetService);
    }

    @Test
    void zeroLimitIsAccepted() throws Exception {
        when(budgetService.defineBudget(any(), any())).thenReturn(new BudgetId(ID));

        mvc.perform(post("/budgets").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"period\":\"2026-05\",\"limitAmount\":0}"))
                .andExpect(status().isCreated());
    }

    @Test
    void concurrencyConflictIs409() throws Exception {
        when(budgetService.defineBudget(any(), any())).thenThrow(new ConcurrencyConflictException("stale"));

        mvc.perform(post("/budgets").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"period\":\"2026-05\",\"limitAmount\":1000}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("concurrency-conflict"));
    }

    @Test
    void getReturnsPlainNumbersAndTheIsExceededName() throws Exception {
        when(queryService.findByPeriod(MAY)).thenReturn(new BudgetView(
                MAY, new Money(new java.math.BigDecimal("1000.0000")), new Money(new java.math.BigDecimal("150.50")), false));

        mvc.perform(get("/budgets/2026-05"))
                .andExpect(status().isOk())
                .andExpect(content().json(
                        "{\"period\":\"2026-05\",\"limitAmount\":1000,\"amountSpent\":150.5,\"isExceeded\":false}", true))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"limitAmount\":1000,")));
    }

    @Test
    void getUnknownPeriodIs404WithTheErrorBody() throws Exception {
        when(queryService.findByPeriod(MAY)).thenThrow(new BudgetNotFoundException(MAY));

        mvc.perform(get("/budgets/2026-05"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("budget-not-found"))
                .andExpect(jsonPath("$.message").value("Budget not found"));
    }

    @Test
    void getWithAnInvalidPeriodIs400() throws Exception {
        mvc.perform(get("/budgets/2026-13")).andExpect(status().isBadRequest());
        verifyNoInteractions(queryService);
    }
}
