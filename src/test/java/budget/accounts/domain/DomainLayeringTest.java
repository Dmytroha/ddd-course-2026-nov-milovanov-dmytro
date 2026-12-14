package budget.accounts.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Layering check (import scan): domain code depends only on the JDK and its own domain types. */
class DomainLayeringTest {

    private static final Pattern IMPORT = Pattern.compile("^\\s*import\\s+(?:static\\s+)?([\\w.]+)", Pattern.MULTILINE);
    private static final List<String> FORBIDDEN = List.of(
            "org.springframework", "com.mongodb", "org.bson", "org.apache.kafka", "org.postgresql",
            "jakarta.persistence", "javax.persistence", "java.sql", "javax.sql");

    @Test
    void accountsDomainHasNoInfrastructureImports() throws IOException {
        assertNoForbiddenImports(Path.of("src/main/java/budget/accounts/domain"));
    }

    @Test
    void sharedDomainHasNoInfrastructureImports() throws IOException {
        assertNoForbiddenImports(Path.of("src/main/java/budget/shared/domain"));
    }

    @Test
    void domainDoesNotDependOnApplicationOrInfrastructureLayers() throws IOException {
        for (Path root : List.of(
                Path.of("src/main/java/budget/accounts/domain"), Path.of("src/main/java/budget/shared/domain"))) {
            for (String imported : importsUnder(root)) {
                assertThat(imported)
                        .as("import in %s", root)
                        .doesNotContain(".infrastructure.")
                        .doesNotContain(".application.")
                        .doesNotContain(".api.");
            }
        }
    }

    @Test
    void infrastructureContainsNoBalanceComparisonLogic() throws IOException {
        try (Stream<Path> files = Files.walk(Path.of("src/main/java/budget/accounts/infrastructure"))) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                String source = Files.readString(file);
                assertThat(source).as(file.toString())
                        .doesNotContain("balance")
                        .doesNotContain("isGreaterThan")
                        .doesNotContain("isLessThan");
            }
        }
    }

    private static void assertNoForbiddenImports(Path root) throws IOException {
        List<String> imports = importsUnder(root);
        assertThat(imports).isNotEmpty();
        for (String imported : imports) {
            assertThat(FORBIDDEN).as("import %s", imported).noneMatch(imported::startsWith);
        }
    }

    private static List<String> importsUnder(Path root) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(p -> p.toString().endsWith(".java")).flatMap(p -> {
                try {
                    Matcher m = IMPORT.matcher(Files.readString(p));
                    return m.results().map(r -> r.group(1));
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            }).toList();
        }
    }
}
