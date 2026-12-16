package budget.shared.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Base of every aggregate: keeps the new (not yet persisted) events raised by the current command. */
public abstract class AggregateRoot {

    private final List<DomainEvent> domainEvents = new ArrayList<>();

    protected void registerEvent(DomainEvent event) {
        domainEvents.add(Objects.requireNonNull(event, "event"));
    }

    public List<DomainEvent> getDomainEvents() {
        return List.copyOf(domainEvents);
    }

    public void clearDomainEvents() {
        domainEvents.clear();
    }
}
