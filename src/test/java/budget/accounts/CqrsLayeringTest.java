package budget.accounts;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Architecture checks (source scan) for the CQRS boundaries of Lab 3:
 * application never imports infrastructure; only the projection handler writes the read model (through the
 * port); only the infrastructure adapter touches the projection store; the row is a flat data carrier.
 */
class CqrsLayeringTest {

    private static final Path ACCOUNTS = Path.of("src/main/java/budget/accounts");

    @Test
    void applicationLayerNeverImportsInfrastructure() throws IOException {
        for (Path file : javaFiles(ACCOUNTS.resolve("application"))) {
            assertThat(Files.readString(file)).as(file.toString()).doesNotContain(".infrastructure.");
        }
    }

    @Test
    void onlyTheProjectionHandlerUsesTheProjectionWritePort() throws IOException {
        List<String> users = javaFiles(Path.of("src/main/java")).stream()
                .filter(f -> contains(f, "AccountProjectionStore"))
                .map(f -> f.getFileName().toString())
                .toList();

        assertThat(users).containsExactlyInAnyOrder(
                "AccountProjectionStore.java", "AccountsProjectionHandler.java", "AccountProjectionAdapter.java");
    }

    @Test
    void commandSideAndApiDoNotTouchTheReadModelStore() throws IOException {
        List<Path> files = new java.util.ArrayList<>(javaFiles(ACCOUNTS.resolve("api")));
        files.add(ACCOUNTS.resolve("application/service/AccountService.java"));
        files.add(ACCOUNTS.resolve("application/AccountQueryService.java"));
        for (Path file : files) {
            String source = Files.readString(file);
            assertThat(source).as(file.toString())
                    .doesNotContain("AccountProjectionStore")
                    .doesNotContain("AccountProjectionRepository")
                    .doesNotContain("AccountProjectionAdapter")
                    .doesNotContain("JdbcTemplate")
                    .doesNotContain("JdbcClient")
                    .doesNotContain("accounts_projection");
        }
    }

    @Test
    void controllerAndQueryServiceDoNotDependOnTheEventStoreOrPersistence() throws IOException {
        assertThat(Files.readString(ACCOUNTS.resolve("api/AccountController.java")))
                .doesNotContain("AccountViews")
                .doesNotContain("AccountEventStoreRepository")
                .doesNotContain(".infrastructure.");
        assertThat(Files.readString(ACCOUNTS.resolve("application/AccountQueryService.java")))
                .doesNotContain("AccountEventStoreRepository")
                .doesNotContain("Account.rehydrate")
                .contains("AccountViews");
    }

    @Test
    void projectionHandlerDoesNotReadTheAggregateOrTheEventStore() throws IOException {
        assertThat(Files.readString(ACCOUNTS.resolve("application/AccountsProjectionHandler.java")))
                .doesNotContain("AccountEventStoreRepository")
                .doesNotContain("import budget.accounts.domain.Account;")
                .doesNotContain("rehydrate")
                .doesNotContain(".infrastructure.");
    }

    @Test
    void onlyTheAdapterTouchesTheProjectionRepositoryAndTheRowIsPureData() throws IOException {
        List<String> repositoryUsers = javaFiles(Path.of("src/main/java")).stream()
                .filter(f -> contains(f, "AccountProjectionRepository"))
                .map(f -> f.getFileName().toString())
                .toList();
        assertThat(repositoryUsers).containsExactlyInAnyOrder(
                "AccountProjectionRepository.java", "JdbcAccountProjectionRepository.java",
                "AccountProjectionAdapter.java");

        String row = Files.readString(ACCOUNTS.resolve("infrastructure/persistence/AccountProjectionRow.java"));
        assertThat(row).doesNotContain("if (").doesNotContain("throw ").doesNotContain("budget.accounts.domain");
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
