package budget.accounts.application.port.out;

import budget.accounts.application.AccountView;
import budget.accounts.domain.AccountId;
import java.util.Optional;

/** Read port of the accounts read model. Implemented by an infrastructure adapter. */
public interface AccountViews {

    Optional<AccountView> findById(AccountId id);
}
