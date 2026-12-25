package budget.budgets;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Architecture checks (source scan) for the budgets context: application never imports infrastructure; the
 * service contains no invariant checks; only the projection handler uses the write port; only the infrastructure
 * adapter touches the projection repository; the row is a flat data carrier (AC4, AC6, AC7, AC12, AC13).
 */
class BudgetsCqrsLayeringTest {

    private static final Path BUDGETS = Path.of("src/main/java/budget/budgets");

    @Test
    void applicationLayerNeverImportsInfrastructure() throws IOException {
        for (Path file : javaFiles(BUDGETS.resolve("application"))) {
            assertThat(Files.readString(file)).as(file.toString()).doesNotContain(".infrastructure.");
        }
    }

    @Test
    void budgetServiceHoldsNoInvariantCheckAndGetsItsDependenciesFromOutside() throws IOException {
        String source = Files.readString(BUDGETS.resolve("application/BudgetService.java"));

        assertThat(source)
                .doesNotContain("isGreaterThan").doesNotContain("isLessThan").doesNotContain("limitAmount()")
                .doesNotContain("amountSpent()").doesNotContain("overBudget()").doesNotContain("BudgetExceeded")
                .doesNotContain("MongoTemplate").doesNotContain("JdbcClient").doesNotContain("new Mongo")
                .contains("BudgetRepository repository").contains("BudgetsProjectionHandler projectionHandler")
                .contains("public BudgetService(BudgetRepository repository");
    }

    @Test
    void onlyTheProjectionHandlerUsesTheProjectionWritePort() throws IOException {
        List<String> users = javaFiles(Path.of("src/main/java")).stream()
                .filter(f -> contains(f, "BudgetProjectionStore"))
                .map(f -> f.getFileName().toString())
                .toList();

        assertThat(users).containsExactlyInAnyOrder(
                "BudgetProjectionStore.java", "BudgetsProjectionHandler.java", "BudgetProjectionAdapter.java");
    }

    @Test
    void commandSideAndApiDoNotTouchTheReadModelStore() throws IOException {
        List<Path> files = new ArrayList<>(javaFiles(BUDGETS.resolve("api")));
        files.add(BUDGETS.resolve("application/BudgetService.java"));
        files.add(BUDGETS.resolve("application/BudgetQueryService.java"));
        for (Path file : files) {
            assertThat(Files.readString(file)).as(file.toString())
                    .doesNotContain("BudgetProjectionStore")
                    .doesNotContain("BudgetsProjectionRepository")
                    .doesNotContain("BudgetProjectionAdapter")
                    .doesNotContain("JdbcClient")
                    .doesNotContain("budgets_projection");
        }
    }

    @Test
    void controllerAndQueryServiceDoNotLoadTheAggregateOrReplayEvents() throws IOException {
        assertThat(Files.readString(BUDGETS.resolve("api/BudgetController.java")))
                .doesNotContain("BudgetViews").doesNotContain("BudgetRepository")
                .doesNotContain("Budget.rehydrate").doesNotContain(".infrastructure.");
        assertThat(Files.readString(BUDGETS.resolve("application/BudgetQueryService.java")))
                .doesNotContain("BudgetRepository").doesNotContain("rehydrate").contains("BudgetViews");
    }

    @Test
    void projectionHandlerDependsOnlyOnThePort() throws IOException {
        assertThat(Files.readString(BUDGETS.resolve("application/BudgetsProjectionHandler.java")))
                .doesNotContain("BudgetRepository")
                .doesNotContain("rehydrate")
                .doesNotContain("BudgetsProjectionRepository")
                .doesNotContain("import budget.budgets.domain.Budget;")
                .doesNotContain("budget.accounts")
                .doesNotContain(".infrastructure.");
    }

    @Test
    void onlyTheAdapterTouchesTheProjectionRepositoryAndTheRowIsPureData() throws IOException {
        List<String> users = javaFiles(Path.of("src/main/java")).stream()
                .filter(f -> contains(f, "BudgetsProjectionRepository"))
                .map(f -> f.getFileName().toString())
                .toList();
        assertThat(users).containsExactlyInAnyOrder(
                "BudgetsProjectionRepository.java", "JdbcBudgetsProjectionRepository.java",
                "BudgetProjectionAdapter.java");

        String row = Files.readString(BUDGETS.resolve("infrastructure/persistence/BudgetsProjectionRow.java"));
        assertThat(row).doesNotContain("if (").doesNotContain("throw ").doesNotContain("budget.budgets.domain");
    }

    private static boolean contains(Path file, String text) {
        try {
            return Files.readString(file).contains(text);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<Path> javaFiles(Path root) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(p -> p.toString().endsWith(".java")).toList();
        }
    }
}
