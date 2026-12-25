package budget.budgets.domain;

import static org.assertj.core.api.Assertions.assertThat;

import budget.budgets.domain.event.BudgetConsumptionRecorded;
import budget.budgets.domain.event.BudgetDefined;
import budget.budgets.domain.event.BudgetExceeded;
import budget.shared.domain.DomainEvent;
import budget.shared.domain.Money;
import java.lang.reflect.Modifier;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The three events are immutable data carriers with the documented fields (AC2, AC10). */
class BudgetEventsTest {

    private static final Instant T = Instant.parse("2026-05-01T10:00:00Z");
    private static final BudgetId ID = BudgetId.generate();
    private static final BudgetPeriod MAY = new BudgetPeriod(2026, 5);

    @Test
    void eventsCarryTheDocumentedFields() {
        BudgetDefined defined = new BudgetDefined(ID, MAY, Money.of(1000), T);
        BudgetConsumptionRecorded consumed = new BudgetConsumptionRecorded(ID, MAY, Money.of(150), T);
        BudgetExceeded exceeded = new BudgetExceeded(ID, MAY, Money.of(100), T);

        assertThat(defined.budgetId()).isEqualTo(ID);
        assertThat(defined.period()).isEqualTo(MAY);
        assertThat(defined.limitAmount()).isEqualTo(Money.of(1000));
        assertThat(defined.occurredAt()).isEqualTo(T);
        assertThat(consumed.budgetId()).isEqualTo(ID);
        assertThat(consumed.period()).isEqualTo(MAY);
        assertThat(consumed.amount()).isEqualTo(Money.of(150));
        assertThat(consumed.occurredAt()).isEqualTo(T);
        assertThat(exceeded.budgetId()).isEqualTo(ID);
        assertThat(exceeded.period()).isEqualTo(MAY);
        assertThat(exceeded.amountOver()).isEqualTo(Money.of(100));
        assertThat(exceeded.occurredAt()).isEqualTo(T);
    }

    @Test
    void eventsAreImmutableRecordsOfPlainValues() {
        for (Class<?> type : List.of(BudgetDefined.class, BudgetConsumptionRecorded.class, BudgetExceeded.class)) {
            assertThat(type.isRecord()).as(type.getSimpleName()).isTrue();
            assertThat(DomainEvent.class).isAssignableFrom(type);
            for (var component : type.getRecordComponents()) {
                assertThat(component.getType()).isIn(BudgetId.class, BudgetPeriod.class, Money.class, Instant.class);
            }
            for (var field : type.getDeclaredFields()) {
                assertThat(Modifier.isFinal(field.getModifiers())).as(field.getName()).isTrue();
            }
        }
    }

    @Test
    void aSpendingSequenceThatCrossesTheLimitRecordsConsumptionThenExceeded() {
        Budget budget = Budget.empty();
        budget.setBudget(MAY, Money.of(1000));
        budget.recordSpending(Money.of(600));
        budget.recordSpending(Money.of(500));

        List<DomainEvent> events = budget.getDomainEvents();

        assertThat(events).extracting(e -> e.getClass().getSimpleName()).containsExactly(
                "BudgetDefined", "BudgetConsumptionRecorded", "BudgetConsumptionRecorded", "BudgetExceeded");
        BudgetId id = budget.budgetId();
        assertThat(events).allSatisfy(e -> assertThat(e.occurredAt()).isNotNull());
        assertThat(((BudgetExceeded) events.get(3)).budgetId()).isEqualTo(id);
        assertThat(((BudgetExceeded) events.get(3)).period()).isEqualTo(MAY);
    }
}
