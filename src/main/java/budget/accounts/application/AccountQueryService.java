package budget.accounts.application;

import budget.accounts.application.port.out.AccountViews;
import budget.accounts.domain.AccountId;
import budget.accounts.domain.AccountNotFoundException;
import org.springframework.stereotype.Service;

/** Query side: reads only the read model, through the {@link AccountViews} port. Never loads the aggregate. */
@Service
public class AccountQueryService {

    private final AccountViews views;

    public AccountQueryService(AccountViews views) {
        this.views = views;
    }

    public AccountView findById(AccountId id) {
        return views.findById(id).orElseThrow(() -> new AccountNotFoundException(id));
    }
}
