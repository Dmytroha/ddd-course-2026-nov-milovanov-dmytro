package budget.shared.domain;

import java.time.Instant;
import java.util.Objects;

/** A domain event together with its position (1, 2, 3, ...) in its aggregate's stream. */
public record StoredEvent(DomainEvent event, long sequenceNumber, Instant occurredAt) {

    public StoredEvent {
        Objects.requireNonNull(event, "event");
        Objects.requireNonNull(occurredAt, "occurredAt");
        if (sequenceNumber < 1) {
            throw new IllegalArgumentException("sequenceNumber starts at 1");
        }
    }
}
