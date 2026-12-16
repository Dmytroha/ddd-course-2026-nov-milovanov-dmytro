package budget.accounts.domain;

import budget.accounts.domain.event.AccountOpened;
import budget.accounts.domain.event.MoneyDeposited;
import budget.accounts.domain.event.MoneyWithdrawn;
import budget.shared.domain.AggregateRoot;
import budget.shared.domain.DomainEvent;
import budget.shared.domain.Money;
import budget.shared.domain.StoredEvent;
import budget.shared.domain.UserId;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

/**
 * Event-sourced Account aggregate and consistency boundary for a balance.
 *
 * <p>Business methods decide (validate, create the event, {@code apply} it, register it).
 * {@code apply}/{@code when} only record state and never validate, so replaying stored
 * events yields exactly the state the commands produced.
 */
public class Account extends AggregateRoot {

    private AccountId id;
    private UserId ownerId;
    private Money balance = Money.ZERO;
    private long version;

    /** Blank aggregate for rehydration (and the factory). */
    private Account() {
    }

    public static Account openAccount(UserId ownerId, Money initialAmount) {
        Objects.requireNonNull(ownerId, "ownerId");
        Objects.requireNonNull(initialAmount, "initialAmount");
        if (initialAmount.isNegative()) {
            throw new IllegalArgumentException("initial amount must be >= 0");
        }
        Account account = new Account();
        AccountOpened event = new AccountOpened(AccountId.generate(), ownerId, initialAmount, now());
        account.apply(event);
        account.registerEvent(event);
        return account;
    }

    /** Rebuilds an account by applying stored events in order; remembers the last sequence number as the version. */
    public static Account rehydrate(List<StoredEvent> storedEvents) {
        Account account = new Account();
        for (StoredEvent stored : storedEvents) {
            account.apply(stored.event());
            account.version = stored.sequenceNumber();
        }
        return account;
    }

    public void deposit(Money amount) {
        requirePositive(amount);
        MoneyDeposited event = new MoneyDeposited(id, amount, now());
        apply(event);
        registerEvent(event);
    }

    public void withdraw(Money amount) {
        requirePositive(amount);
        if (amount.isGreaterThan(balance)) {
            throw new InsufficientFundsException(
                    "Cannot withdraw " + amount.amount() + ": balance is " + balance.amount());
        }
        MoneyWithdrawn event = new MoneyWithdrawn(id, amount, now());
        apply(event);
        registerEvent(event);
    }

    public AccountId id() {
        return id;
    }

    public UserId ownerId() {
        return ownerId;
    }

    public Money balance() {
        return balance;
    }

    /** Sequence number of the last event this aggregate was loaded from (0 for a new account). */
    public long version() {
        return version;
    }

    // ---- state reconstruction: the only path that mutates fields; no validation here ----

    private void apply(DomainEvent event) {
        switch (event) {
            case AccountOpened e -> when(e);
            case MoneyDeposited e -> when(e);
            case MoneyWithdrawn e -> when(e);
            default -> throw new IllegalArgumentException("Unknown account event: " + event.getClass().getName());
        }
    }

    private void when(AccountOpened e) {
        this.id = e.accountId();
        this.ownerId = e.ownerId();
        this.balance = e.initialAmount();
    }

    private void when(MoneyDeposited e) {
        this.balance = balance.add(e.amount());
    }

    private void when(MoneyWithdrawn e) {
        this.balance = balance.subtract(e.amount());
    }

    private static void requirePositive(Money amount) {
        Objects.requireNonNull(amount, "amount");
        if (!amount.isPositive()) {
            throw new IllegalArgumentException("amount must be > 0");
        }
    }

    /** Millisecond precision so the timestamp survives a round trip through the event store unchanged. */
    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }
}
