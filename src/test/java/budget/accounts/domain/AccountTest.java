package budget.accounts.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import budget.accounts.domain.event.AccountOpened;
import budget.accounts.domain.event.MoneyDeposited;
import budget.accounts.domain.event.MoneyWithdrawn;
import budget.shared.domain.Money;
import budget.shared.domain.UserId;
import org.junit.jupiter.api.Test;

/** Pure domain tests: no Spring, no containers, no database. */
class AccountTest {

    private static final UserId OWNER = new UserId("user-42");

    @Test
    void openingWithValidAmountRaisesAccountOpened() {
        Account account = Account.openAccount(OWNER, Money.of("500"));

        assertThat(account.balance()).isEqualTo(Money.of(500));
        assertThat(account.getDomainEvents()).singleElement().isInstanceOfSatisfying(AccountOpened.class, e -> {
            assertThat(e.accountId()).isEqualTo(account.id());
            assertThat(e.ownerId()).isEqualTo(OWNER);
            assertThat(e.initialAmount()).isEqualTo(Money.of(500));
            assertThat(e.occurredAt()).isNotNull();
        });
    }

    @Test
    void openingWithZeroIsAllowedAndNegativeIsRejected() {
        assertThat(Account.openAccount(OWNER, Money.ZERO).balance().isZero()).isTrue();

        assertThatThrownBy(() -> Account.openAccount(OWNER, Money.of(-1)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void depositingPositiveAmountIncreasesBalanceAndRaisesMoneyDeposited() {
        Account account = Account.openAccount(OWNER, Money.of(500));

        account.deposit(Money.of(3000));

        assertThat(account.balance()).isEqualTo(Money.of(3500));
        assertThat(account.getDomainEvents()).hasSize(2);
        assertThat(account.getDomainEvents().get(1)).isInstanceOfSatisfying(MoneyDeposited.class, e -> {
            assertThat(e.accountId()).isEqualTo(account.id());
            assertThat(e.amount()).isEqualTo(Money.of(3000));
        });
    }

    @Test
    void depositingZeroOrNegativeIsRejectedWithoutEvent() {
        Account account = Account.openAccount(OWNER, Money.of(500));
        account.clearDomainEvents();

        assertThatThrownBy(() -> account.deposit(Money.ZERO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> account.deposit(Money.of(-5))).isInstanceOf(IllegalArgumentException.class);

        assertThat(account.getDomainEvents()).isEmpty();
        assertThat(account.balance()).isEqualTo(Money.of(500));
    }

    @Test
    void withdrawingWithinBalanceDecreasesItAndRaisesMoneyWithdrawn() {
        Account account = Account.openAccount(OWNER, Money.of(500));

        account.withdraw(Money.of(120));

        assertThat(account.balance()).isEqualTo(Money.of(380));
        assertThat(account.getDomainEvents().get(1)).isInstanceOfSatisfying(MoneyWithdrawn.class, e ->
                assertThat(e.amount()).isEqualTo(Money.of(120)));
    }

    @Test
    void withdrawingMoreThanBalanceIsRejectedAndRegistersNoEvent() {
        Account account = Account.openAccount(OWNER, Money.of(100));
        account.clearDomainEvents();

        assertThatThrownBy(() -> account.withdraw(Money.of("100.01")))
                .isInstanceOf(InsufficientFundsException.class);

        assertThat(account.getDomainEvents()).isEmpty();
        assertThat(account.balance()).isEqualTo(Money.of(100));
    }

    @Test
    void withdrawingExactBalanceSucceedsLeavingZero() {
        Account account = Account.openAccount(OWNER, Money.of(100));

        account.withdraw(Money.of(100));

        assertThat(account.balance().isZero()).isTrue();
        assertThat(account.getDomainEvents()).hasSize(2);
    }

    @Test
    void withdrawingNonPositiveAmountIsRejected() {
        Account account = Account.openAccount(OWNER, Money.of(100));

        assertThatThrownBy(() -> account.withdraw(Money.ZERO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> account.withdraw(Money.of(-1))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void amountsAreExactDecimals() {
        Account account = Account.openAccount(OWNER, Money.of("0.1"));

        account.deposit(Money.of("0.2"));

        assertThat(account.balance()).isEqualTo(Money.of("0.3"));
    }
}
