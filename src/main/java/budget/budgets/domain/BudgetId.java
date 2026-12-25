package budget.budgets.domain;

import java.util.Objects;
import java.util.UUID;

/** Immutable identifier of a Budget (a UUID in text form). */
public record BudgetId(String value) {

    public BudgetId {
        Objects.requireNonNull(value, "value");
        if (value.isBlank()) {
            throw new IllegalArgumentException("budget id must not be blank");
        }
    }

    public static BudgetId generate() {
        return new BudgetId(UUID.randomUUID().toString());
    }
}
