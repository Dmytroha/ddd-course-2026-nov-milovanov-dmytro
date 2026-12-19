package budget.accounts.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import budget.accounts.domain.AccountId;
import budget.accounts.domain.AccountNotFoundException;
import budget.shared.domain.Money;
import budget.shared.domain.UserId;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The query service works against any AccountViews implementation (here a lambda): no persistence type. */
class AccountQueryServiceTest {

    private final AccountId id = AccountId.generate();
    private final AccountView view = new AccountView(id, new UserId("olena"), Money.of(250), Instant.EPOCH);

    @Test
    void returnsTheViewFromTheReadPort() {
        AccountQueryService service = new AccountQueryService(requested -> Optional.of(view));

        assertThat(service.findById(id)).isEqualTo(view);
    }

    @Test
    void unknownAccountRaisesAccountNotFound() {
        AccountQueryService service = new AccountQueryService(requested -> Optional.empty());

        assertThatThrownBy(() -> service.findById(id)).isInstanceOf(AccountNotFoundException.class);
    }
}
