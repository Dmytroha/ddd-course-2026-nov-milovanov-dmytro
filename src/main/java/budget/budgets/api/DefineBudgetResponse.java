package budget.budgets.api;

/** Body of the 201 answer of POST /budgets. */
public record DefineBudgetResponse(String budgetId, String period) {
}
