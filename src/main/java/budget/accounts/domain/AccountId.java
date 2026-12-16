package budget.accounts.domain;

import java.util.Objects;
import java.util.UUID;

/** Immutable identifier of an Account (a text id such as a UUID). */
public record AccountId(String value) {

    public AccountId {
        Objects.requireNonNull(value, "value");
        if (value.isBlank()) {
            throw new IllegalArgumentException("account id must not be blank");
        }
    }

    public static AccountId generate() {
        return new AccountId(UUID.randomUUID().toString());
    }
}
