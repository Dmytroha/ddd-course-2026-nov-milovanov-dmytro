package budget.budgets.api;

import budget.budgets.application.BudgetQueryService;
import budget.budgets.application.BudgetService;
import budget.budgets.application.BudgetView;
import budget.budgets.domain.BudgetId;
import budget.budgets.domain.BudgetPeriod;
import budget.shared.api.InvalidRequestException;
import budget.shared.domain.Money;
import java.math.BigDecimal;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Thin HTTP adapter: parses the request, calls the application layer, maps the result.
 * No business rules, no read-model writes. Commands go to {@link BudgetService}, queries to
 * {@link BudgetQueryService} (the GET never loads the aggregate).
 */
@RestController
public class BudgetController {

    private final BudgetService budgetService;
    private final BudgetQueryService queryService;

    public BudgetController(BudgetService budgetService, BudgetQueryService queryService) {
        this.budgetService = budgetService;
        this.queryService = queryService;
    }

    /**
     * Defines the budget of a period.
     *
     * <p>Design choice (Lab 4 Q4): a second POST for a period that already has a budget is a REDEFINITION, not an
     * error: it is an idempotent "set the limit". The service emits a new BudgetDefined for the same budget id, the
     * projection upserts the single row of that period (spent amount is kept), and the client gets 201 again.
     * Why: the client states the desired limit for a period, so repeating the request is harmless and needs no
     * "does it exist yet?" round trip. The alternative is 409 Conflict (rejecting duplicates); it is stricter
     * but forces clients to switch to another call just to change a limit.
     */
    @PostMapping("/budgets")
    public ResponseEntity<DefineBudgetResponse> define(@RequestBody DefineBudgetRequest request) {
        if (request == null || request.period() == null) {
            throw new InvalidRequestException("period is required");
        }
        if (request.limitAmount() == null) {
            throw new InvalidRequestException("limitAmount is required");
        }
        if (request.limitAmount().signum() < 0) {
            throw new InvalidRequestException("limitAmount must be >= 0");
        }
        BudgetPeriod period = period(request.period());
        BudgetId id = budgetService.defineBudget(period, new Money(request.limitAmount()));
        return ResponseEntity.created(URI.create("/budgets/" + period))
                .body(new DefineBudgetResponse(id.value(), period.toString()));
    }

    @GetMapping("/budgets/{period}")
    public BudgetResponse get(@PathVariable String period) {
        BudgetView view = queryService.findByPeriod(period(period));
        return new BudgetResponse(
                view.period().toString(), plain(view.limitAmount()), plain(view.amountSpent()), view.exceeded());
    }

    private static BudgetPeriod period(String text) {
        try {
            return BudgetPeriod.parse(text);
        } catch (IllegalArgumentException e) {
            throw new InvalidRequestException("period must be a valid year-month (YYYY-MM)");
        }
    }

    /** A plain decimal without trailing zeros or exponent: 1000 (not 1000.0000 or 1E+3), 150.5. */
    private static BigDecimal plain(Money money) {
        BigDecimal stripped = money.amount().stripTrailingZeros();
        return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
    }
}
