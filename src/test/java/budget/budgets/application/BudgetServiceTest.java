package budget.budgets.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import budget.budgets.domain.Budget;
import budget.budgets.domain.BudgetId;
import budget.budgets.domain.BudgetNotFoundException;
import budget.budgets.domain.BudgetPeriod;
import budget.budgets.domain.event.BudgetConsumptionRecorded;
import budget.budgets.domain.event.BudgetDefined;
import budget.budgets.domain.event.BudgetExceeded;
import budget.budgets.domain.repository.BudgetRepository;
import budget.shared.domain.ConcurrencyConflictException;
import budget.shared.domain.DomainEvent;
import budget.shared.domain.Money;
import budget.shared.domain.StoredEvent;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * Load-execute-save with the repository and the projection handler replaced by test doubles (AC4, AC12): the
 * service receives its event-stream dependency through the constructor and holds no invariant of its own.
 */
class BudgetServiceTest {

    private static final BudgetPeriod MAY = new BudgetPeriod(2026, 5);
    private static final Instant T = Instant.parse("2026-05-02T10:00:00Z");

    private final BudgetRepository repository = mock(BudgetRepository.class);
    private final BudgetsProjectionHandler handler = mock(BudgetsProjectionHandler.class);
    private final BudgetService service = new BudgetService(repository, handler);

    private static List<StoredEvent> asStored(List<? extends DomainEvent> events, long from) {
        List<StoredEvent> stored = new ArrayList<>();
        long seq = from;
        for (DomainEvent e : events) {
            stored.add(new StoredEvent(e, ++seq, T));
        }
        return stored;
    }

    private Budget existing(long limit) {
        Budget budget = Budget.empty();
        budget.setBudget(MAY, Money.of(limit));
        Budget loaded = Budget.rehydrate(asStored(budget.getDomainEvents(), 0));
        when(repository.loadByPeriod(MAY)).thenReturn(Optional.of(loaded));
        return loaded;
    }

    @SuppressWarnings("unchecked")
    private ArgumentCaptor<List<DomainEvent>> eventsCaptor() {
        return ArgumentCaptor.forClass(List.class);
    }

    private void echoAppend() {
        when(repository.append(any(), anyList(), anyLong())).thenAnswer(inv ->
                asStored(inv.getArgument(1), inv.getArgument(2)));
    }

    @Test
    void defineBudgetForANewPeriodSavesBudgetDefinedAtVersionZeroAndProjectsIt() {
        when(repository.loadByPeriod(MAY)).thenReturn(Optional.empty());
        echoAppend();

        BudgetId id = service.defineBudget(MAY, Money.of(1000));

        ArgumentCaptor<List<DomainEvent>> events = eventsCaptor();
        verify(repository).append(eq(id), events.capture(), eq(0L));
        assertThat(events.getValue()).singleElement().isInstanceOf(BudgetDefined.class);
        ArgumentCaptor<StoredEvent> projected = ArgumentCaptor.forClass(StoredEvent.class);
        verify(handler).on(projected.capture());
        assertThat(projected.getValue().event()).isEqualTo(events.getValue().get(0));
        assertThat(projected.getValue().sequenceNumber()).isEqualTo(1);
    }

    @Test
    void defineBudgetForAnExistingPeriodRedefinesTheSameBudgetAtTheLoadedVersion() {
        Budget loaded = existing(1000);
        echoAppend();

        BudgetId id = service.defineBudget(MAY, Money.of(1500));

        assertThat(id).isEqualTo(loaded.budgetId());
        ArgumentCaptor<List<DomainEvent>> events = eventsCaptor();
        verify(repository).append(eq(id), events.capture(), eq(1L));
        assertThat(events.getValue()).singleElement().isInstanceOf(BudgetDefined.class);
        verify(handler).on(any());
    }

    @Test
    void recordSpendingLoadsExecutesSavesAndProjectsEveryNewEvent() {
        Budget loaded = existing(1000);
        echoAppend();

        service.recordSpending(MAY, Money.of(1200));

        ArgumentCaptor<List<DomainEvent>> events = eventsCaptor();
        verify(repository).append(eq(loaded.budgetId()), events.capture(), eq(1L));
        assertThat(events.getValue()).hasSize(2);
        assertThat(events.getValue().get(0)).isInstanceOf(BudgetConsumptionRecorded.class);
        assertThat(events.getValue().get(1)).isInstanceOf(BudgetExceeded.class);
        ArgumentCaptor<StoredEvent> projected = ArgumentCaptor.forClass(StoredEvent.class);
        verify(handler, org.mockito.Mockito.times(2)).on(projected.capture());
        assertThat(projected.getAllValues()).extracting(StoredEvent::sequenceNumber).containsExactly(2L, 3L);
    }

    @Test
    void recordSpendingForAnUndefinedPeriodFailsAndPersistsAndProjectsNothing() {
        when(repository.loadByPeriod(MAY)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.recordSpending(MAY, Money.of(10)))
                .isInstanceOf(BudgetNotFoundException.class);

        verify(repository, never()).append(any(), anyList(), anyLong());
        verifyNoInteractions(handler);
    }

    @Test
    void aBusinessRuleViolationInTheAggregateSavesAndProjectsNothing() {
        existing(1000);

        assertThatThrownBy(() -> service.recordSpending(MAY, Money.of(-5)))
                .isInstanceOf(IllegalArgumentException.class);

        verify(repository, never()).append(any(), anyList(), anyLong());
        verifyNoInteractions(handler);
    }

    @Test
    void aConcurrencyConflictFromTheRepositoryPropagatesAndNothingIsProjected() {
        existing(1000);
        when(repository.append(any(), anyList(), anyLong())).thenThrow(new ConcurrencyConflictException("stale"));

        assertThatThrownBy(() -> service.recordSpending(MAY, Money.of(10)))
                .isInstanceOf(ConcurrencyConflictException.class);

        verifyNoInteractions(handler);
    }

    @Test
    void theServiceOnlyTalksToItsTwoCollaborators() {
        when(repository.loadByPeriod(MAY)).thenReturn(Optional.empty());
        echoAppend();

        service.defineBudget(MAY, Money.of(1));

        verify(repository).loadByPeriod(MAY);
        verify(repository).append(any(), anyList(), anyLong());
        verifyNoMoreInteractions(repository);
    }
}
