package budget.budgets.domain;

import budget.budgets.domain.event.BudgetConsumptionRecorded;
import budget.budgets.domain.event.BudgetDefined;
import budget.budgets.domain.event.BudgetExceeded;
import budget.shared.domain.AggregateRoot;
import budget.shared.domain.DomainEvent;
import budget.shared.domain.Money;
import budget.shared.domain.StoredEvent;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

/**
 * Design choice: overspending is ALLOWED and FLAGGED, never rejected.
 * <p>
 * When {@link #recordSpending} pushes {@code amountSpent} past {@code limitAmount} the spend is still recorded
 * ({@code BudgetConsumptionRecorded}) and the aggregate additionally raises {@code BudgetExceeded} and sets
 * {@code overBudget=true}. Why a fact and not an error: money has already been spent in the real world, so a
 * budget that refused to "see" it would be wrong; the family wants to know the limit was crossed, and an event
 * keeps that in history (auditable, replayable, projectable). Rejecting with a domain error is a legitimate
 * alternative, but it would push compensation logic into Lab 5 (what to do with a transaction that was already
 * made?). {@code BudgetExceeded} fires once per crossing, guarded by {@code overBudget}.
 * <p>
 * Budget is a separate aggregate from Account: an intention to spend has its own lifecycle (a period) and its own
 * invariant (the spent total versus a limit) and must not contaminate the Account event stream.
 * <p>
 * Event sourcing: behaviours decide and register events; {@code apply(event)} is the only code that changes
 * state (there are no setters), and {@link #rehydrate} replays stored events through the same {@code apply}.
 */
public class Budget extends AggregateRoot {

    private BudgetId budgetId;
    private BudgetPeriod period;
    private Money limitAmount = Money.ZERO;
    private Money amountSpent = Money.ZERO;
    private boolean overBudget;
    private long version;

    private Budget() {
    }

    /** An empty aggregate: nothing is defined yet. {@link #setBudget} turns it into a budget. */
    public static Budget empty() {
        return new Budget();
    }

    /** Creates an empty aggregate and replays the stored events in order; the last sequence number is the version. */
    public static Budget rehydrate(List<StoredEvent> storedEvents) {
        Budget budget = new Budget();
        for (StoredEvent stored : storedEvents) {
            budget.apply(stored.event());
            budget.version = stored.sequenceNumber();
        }
        return budget;
    }

    /**
     * Defines (or redefines) the limit of the period. Keeps {@code amountSpent}: redefining mid-period does not
     * un-spend money; {@code overBudget} is recomputed against the new limit when {@link BudgetDefined} is applied.
     */
    public void setBudget(BudgetPeriod period, Money limit) {
        Objects.requireNonNull(period, "period");
        Objects.requireNonNull(limit, "limit");
        if (limit.isNegative()) {
            throw new IllegalArgumentException("limit must be >= 0");
        }
        if (this.period != null && !this.period.equals(period)) {
            throw new IllegalArgumentException("a budget cannot move from " + this.period + " to " + period);
        }
        BudgetId id = budgetId != null ? budgetId : BudgetId.generate();
        raise(new BudgetDefined(id, period, limit, now()));
    }

    /** Records a spend; if it crosses the limit (and the budget is not already over) also raises BudgetExceeded. */
    public void recordSpending(Money amount) {
        Objects.requireNonNull(amount, "amount");
        if (budgetId == null) {
            throw new IllegalStateException("no budget is defined");
        }
        if (!amount.isPositive()) {
            throw new IllegalArgumentException("amount must be > 0");
        }
        raise(new BudgetConsumptionRecorded(budgetId, period, amount, now()));
        if (amountSpent.isGreaterThan(limitAmount) && !overBudget) {
            raise(new BudgetExceeded(budgetId, period, amountSpent.subtract(limitAmount), now()));
        }
    }

    public BudgetId budgetId() {
        return budgetId;
    }

    public BudgetPeriod period() {
        return period;
    }

    public Money limitAmount() {
        return limitAmount;
    }

    public Money amountSpent() {
        return amountSpent;
    }

    public boolean overBudget() {
        return overBudget;
    }

    /** Sequence number of the last event this aggregate was loaded from (0 for a new budget). */
    public long version() {
        return version;
    }

    private void raise(DomainEvent event) {
        apply(event);
        registerEvent(event);
    }

    // ---- state changes: the only path that mutates fields; no validation here ----

    private void apply(DomainEvent event) {
        switch (event) {
            case BudgetDefined e -> when(e);
            case BudgetConsumptionRecorded e -> when(e);
            case BudgetExceeded e -> when(e);
            default -> throw new IllegalArgumentException("Unknown budget event: " + event.getClass().getName());
        }
    }

    private void when(BudgetDefined e) {
        this.budgetId = e.budgetId();
        this.period = e.period();
        this.limitAmount = e.limitAmount();
        // amountSpent is owned by BudgetConsumptionRecorded; the flag is derived from both values.
        this.overBudget = amountSpent.isGreaterThan(limitAmount);
    }

    private void when(BudgetConsumptionRecorded e) {
        this.amountSpent = amountSpent.add(e.amount());
    }

    private void when(BudgetExceeded e) {
        this.overBudget = true;
    }

    /** Millisecond precision so the timestamp survives a round trip through the event store unchanged. */
    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }
}
