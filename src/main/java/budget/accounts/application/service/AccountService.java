package budget.accounts.application.service;

import budget.accounts.application.AccountsProjectionHandler;
import budget.accounts.domain.Account;
import budget.accounts.domain.AccountId;
import budget.accounts.domain.AccountNotFoundException;
import budget.accounts.domain.repository.AccountEventStoreRepository;
import budget.shared.domain.Money;
import budget.shared.domain.StoredEvent;
import budget.shared.domain.UserId;
import java.util.List;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;

/**
 * Command handling: load -> execute -> save. One command writes exactly one account's stream.
 * Contains no business rules; the Account aggregate decides.
 *
 * <p>After the events are persisted it hands the returned {@link StoredEvent}s to the projection handler
 * (synchronous bridge to the read model). It never writes the read model itself. Event store and read model
 * are separate databases, so this is not one transaction: if the projection fails the events stay stored.
 */
@Service
public class AccountService {

    private final AccountEventStoreRepository eventStore;
    private final AccountsProjectionHandler projectionHandler;

    public AccountService(AccountEventStoreRepository eventStore, AccountsProjectionHandler projectionHandler) {
        this.eventStore = eventStore;
        this.projectionHandler = projectionHandler;
    }

    public AccountId createAccount(UserId ownerId, Money initialAmount) {
        Account account = Account.openAccount(ownerId, initialAmount);
        List<StoredEvent> stored = eventStore.saveEvents(account.id(), account.getDomainEvents(), 0);
        account.clearDomainEvents();
        stored.forEach(projectionHandler::on);
        return account.id();
    }

    public void depositToAccount(AccountId accountId, Money amount) {
        execute(accountId, account -> account.deposit(amount));
    }

    public void withdrawFromAccount(AccountId accountId, Money amount) {
        execute(accountId, account -> account.withdraw(amount));
    }

    private void execute(AccountId accountId, Consumer<Account> command) {
        List<StoredEvent> history = eventStore.loadEvents(accountId);
        if (history.isEmpty()) {
            throw new AccountNotFoundException(accountId);
        }
        Account account = Account.rehydrate(history);
        command.accept(account);
        // Only the events raised by this command, at the version this command loaded.
        List<StoredEvent> stored = eventStore.saveEvents(accountId, account.getDomainEvents(), account.version());
        account.clearDomainEvents();
        stored.forEach(projectionHandler::on);
    }
}
