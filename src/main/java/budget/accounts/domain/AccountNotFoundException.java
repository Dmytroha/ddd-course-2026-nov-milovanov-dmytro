package budget.accounts.domain;

/** No events exist for the requested account. */
public class AccountNotFoundException extends RuntimeException {

    public AccountNotFoundException(AccountId accountId) {
        super("Account not found: " + accountId.value());
    }
}
