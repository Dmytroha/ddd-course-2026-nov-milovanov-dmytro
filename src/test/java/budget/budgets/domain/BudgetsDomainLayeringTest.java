package budget.budgets.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Layering and encapsulation checks (source scan) for the Budget domain (AC4, AC9, AC10). */
class BudgetsDomainLayeringTest {

    private static final Path DOMAIN = Path.of("src/main/java/budget/budgets/domain");
    private static final Pattern IMPORT = Pattern.compile("^\\s*import\\s+(?:static\\s+)?([\\w.]+)", Pattern.MULTILINE);
    private static final List<String> FORBIDDEN = List.of(
            "org.springframework", "com.mongodb", "org.bson", "org.apache.kafka", "org.postgresql",
            "jakarta.persistence", "javax.persistence", "java.sql", "javax.sql");

    @Test
    void domainDependsOnlyOnTheJdkAndDomainTypes() throws IOException {
        for (Path file : javaFiles(DOMAIN)) {
            Matcher m = IMPORT.matcher(Files.readString(file));
            while (m.find()) {
                String imported = m.group(1);
                assertThat(FORBIDDEN).as("%s imports %s", file, imported).noneMatch(imported::startsWith);
                assertThat(imported).as(file.toString())
                        .doesNotContain(".infrastructure.").doesNotContain(".application.").doesNotContain(".api.");
            }
        }
    }

    @Test
    void theAggregateExposesNoSetterAndKeepsStateInPrivateFields() throws IOException {
        String source = Files.readString(DOMAIN.resolve("Budget.java"));

        assertThat(source).doesNotContain("public void setAmountSpent").doesNotContain("public void setOverBudget");
        assertThat(source).contains("private Money amountSpent").contains("private boolean overBudget");
        assertThat(source).contains("private void apply(DomainEvent event)");
        // every assignment of the two guarded fields happens in a when(...) method (the apply path)
        long assignments = source.lines().filter(l -> l.contains("this.amountSpent =")).count();
        assertThat(assignments).isEqualTo(1);
        assertThat(source).contains("Design choice:");
    }

    @Test
    void infrastructureContainsNoSpendingLimitRule() throws IOException {
        for (Path file : javaFiles(Path.of("src/main/java/budget/budgets/infrastructure"))) {
            assertThat(Files.readString(file)).as(file.toString())
                    .doesNotContain("isGreaterThan").doesNotContain("isLessThan");
        }
    }

    private static List<Path> javaFiles(Path root) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(p -> p.toString().endsWith(".java")).toList();
        }
    }
}
