package budget.accounts.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import budget.accounts.application.AccountQueryService;
import budget.accounts.application.AccountView;
import budget.accounts.application.service.AccountService;
import budget.accounts.domain.AccountId;
import budget.accounts.domain.AccountNotFoundException;
import budget.accounts.domain.InsufficientFundsException;
import budget.shared.domain.ConcurrencyConflictException;
import budget.shared.domain.Money;
import budget.shared.domain.UserId;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** HTTP contract and the shared error mapping, with the application layer mocked. */
@WebMvcTest(AccountController.class)
class AccountControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean AccountService accountService;
    @MockitoBean AccountQueryService queryService;

    private static final String ID = "3f2c8f8e-6c1e-4b8e-9d57-0a8a2c1b7e11";

    @Test
    void createReturns201WithIdAndLocation() throws Exception {
        when(accountService.createAccount(new UserId("user-olena"), Money.of(250))).thenReturn(new AccountId(ID));

        mvc.perform(post("/accounts").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"owner\":\"user-olena\",\"initialDeposit\":250}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/accounts/" + ID))
                .andExpect(jsonPath("$.id").value(ID));
    }

    @Test
    void missingOrNonNumericFieldsAreBadRequests() throws Exception {
        for (String body : new String[] {
                "{\"initialDeposit\":250}", "{\"owner\":\"u\"}", "{\"owner\":\"u\",\"initialDeposit\":\"abc\"}", "{"}) {
            mvc.perform(post("/accounts").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("invalid-request"))
                    .andExpect(jsonPath("$.message").isNotEmpty());
        }
        verifyNoInteractions(accountService);
    }

    @Test
    void negativeInitialDepositRejectedByTheDomainIs422() throws Exception {
        when(accountService.createAccount(any(), any()))
                .thenThrow(new IllegalArgumentException("initial amount must be >= 0"));

        mvc.perform(post("/accounts").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"owner\":\"u\",\"initialDeposit\":-5}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.error").value("business-rule-violation"));
    }

    @Test
    void overdrawIs422WithInsufficientFundsBody() throws Exception {
        doThrow(new InsufficientFundsException("Cannot withdraw 200: balance is 100"))
                .when(accountService).withdrawFromAccount(new AccountId(ID), Money.of(200));

        mvc.perform(post("/accounts/" + ID + "/withdraw").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":200}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.error").value("insufficient-funds"))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    void depositAndWithdrawSucceedWith2xx() throws Exception {
        mvc.perform(post("/accounts/" + ID + "/deposit").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":10}"))
                .andExpect(status().is2xxSuccessful());
        mvc.perform(post("/accounts/" + ID + "/withdraw").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":10}"))
                .andExpect(status().is2xxSuccessful());
    }

    @Test
    void depositToUnknownAccountIs404AndMissingAmountIs400() throws Exception {
        doThrow(new AccountNotFoundException(new AccountId(ID)))
                .when(accountService).depositToAccount(new AccountId(ID), Money.of(1));

        mvc.perform(post("/accounts/" + ID + "/deposit").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":1}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("account-not-found"));
        mvc.perform(post("/accounts/" + ID + "/deposit").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void concurrencyConflictIs409() throws Exception {
        doThrow(new ConcurrencyConflictException("stale"))
                .when(accountService).depositToAccount(new AccountId(ID), Money.of(1));

        mvc.perform(post("/accounts/" + ID + "/deposit").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("concurrency-conflict"));
    }

    @Test
    void getReturnsTheViewWithNumericBalanceAndIsoDate() throws Exception {
        when(queryService.findById(new AccountId(ID))).thenReturn(
                new AccountView(new AccountId(ID), new UserId("user-olena"), Money.of(250),
                        Instant.parse("2026-01-01T10:00:00Z")));

        mvc.perform(get("/accounts/" + ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ID))
                .andExpect(jsonPath("$.owner").value("user-olena"))
                .andExpect(jsonPath("$.balance").value(250))
                .andExpect(jsonPath("$.createdDate").value("2026-01-01T10:00:00Z"));
    }

    @Test
    void getUnknownAccountIs404WithErrorBody() throws Exception {
        when(queryService.findById(new AccountId(ID))).thenThrow(new AccountNotFoundException(new AccountId(ID)));

        mvc.perform(get("/accounts/" + ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("account-not-found"))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }
}
