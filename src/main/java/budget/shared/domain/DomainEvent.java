package budget.shared.domain;

import java.time.Instant;

/** A business fact that has happened. Immutable; every domain event says when it occurred. */
public interface DomainEvent {

    Instant occurredAt();
}
