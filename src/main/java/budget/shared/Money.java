package budget.shared;

import java.math.BigDecimal;
import java.util.Objects;

/** Amount only, as an exact decimal. Arithmetic comes in Lab 2, currency in Lab 9. */
public record Money(BigDecimal amount) {
    public Money {
        Objects.requireNonNull(amount, "amount");
    }
}
