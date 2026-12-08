package budget.shared;

import java.util.Objects;

/** Text identifier of a family member. */
public record UserId(String value) {
    public UserId {
        Objects.requireNonNull(value, "value");
    }
}
