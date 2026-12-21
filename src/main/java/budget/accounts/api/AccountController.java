package budget.accounts.api;

import budget.accounts.application.AccountQueryService;
import budget.accounts.application.AccountView;
import budget.accounts.application.service.AccountService;
import budget.accounts.domain.AccountId;
import budget.shared.api.InvalidRequestException;
import budget.shared.domain.Money;
import budget.shared.domain.UserId;
import java.net.URI;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Thin HTTP adapter: parses the request, calls the application layer, maps the result.
 * No business rules (the aggregate decides), no read-model writes (the projection handler does that).
 * Commands go to {@link AccountService}, queries to {@link AccountQueryService}.
 */
@RestController
public class AccountController {

    private final AccountService accountService;
    private final AccountQueryService queryService;

    public AccountController(AccountService accountService, AccountQueryService queryService) {
        this.accountService = accountService;
        this.queryService = queryService;
    }

    @PostMapping("/accounts")
    public ResponseEntity<Map<String, String>> create(@RequestBody CreateAccountRequest request) {
        if (request == null || request.owner() == null || request.owner().isBlank()) {
            throw new InvalidRequestException("owner is required");
        }
        if (request.initialDeposit() == null) {
            throw new InvalidRequestException("initialDeposit is required");
        }
        AccountId id = accountService.createAccount(new UserId(request.owner()), new Money(request.initialDeposit()));
        return ResponseEntity.created(URI.create("/accounts/" + id.value())).body(Map.of("id", id.value()));
    }

    @PostMapping("/accounts/{id}/deposit")
    public ResponseEntity<Void> deposit(@PathVariable String id, @RequestBody AmountRequest request) {
        accountService.depositToAccount(new AccountId(id), amount(request));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/accounts/{id}/withdraw")
    public ResponseEntity<Void> withdraw(@PathVariable String id, @RequestBody AmountRequest request) {
        accountService.withdrawFromAccount(new AccountId(id), amount(request));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/accounts/{id}")
    public AccountResponse get(@PathVariable String id) {
        AccountView view = queryService.findById(new AccountId(id));
        return new AccountResponse(
                view.id().value(), view.owner().value(), view.balance().amount(), view.createdDate().toString());
    }

    private static Money amount(AmountRequest request) {
        if (request == null || request.amount() == null) {
            throw new InvalidRequestException("amount is required");
        }
        return new Money(request.amount());
    }
}
