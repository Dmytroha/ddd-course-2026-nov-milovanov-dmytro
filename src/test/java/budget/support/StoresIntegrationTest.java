package budget.support;

import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Base for integration tests of the fully wired application (HTTP on a random port) against real stores:
 * MongoDB (event store) and PostgreSQL (read model).
 *
 * <p>Where Docker is available (a developer machine) the test starts both containers itself and
 * points the application at them; Testcontainers' Ryuk stops them when the JVM exits. In CI the job already
 * runs inside a container without a Docker socket and provides MongoDB and PostgreSQL services
 * (MONGO_URI, POSTGRES_URL); there the tests use those servers (MongoDB with a random database name), so every
 * run is isolated as well. Tests use fresh random account ids and never depend on rows of other tests.
 */
@Tag("integration")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class StoresIntegrationTest {

    private static final boolean DOCKER = DockerClientFactory.instance().isDockerAvailable();
    private static final MongoDBContainer MONGO = DOCKER ? new MongoDBContainer("mongo:7.0.14") : null;
    private static final PostgreSQLContainer POSTGRES = DOCKER ? new PostgreSQLContainer("postgres:16.4") : null;

    static {
        if (DOCKER) {
            MONGO.start();
            POSTGRES.start();
        }
    }

    @DynamicPropertySource
    static void storeProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.mongodb.uri", StoresIntegrationTest::mongoUri);
        if (POSTGRES != null) {
            registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
            registry.add("spring.datasource.username", POSTGRES::getUsername);
            registry.add("spring.datasource.password", POSTGRES::getPassword);
        }
    }

    private static String mongoUri() {
        String database = "budget_it_" + UUID.randomUUID().toString().replace("-", "");
        if (MONGO != null) {
            return MONGO.getConnectionString() + "/" + database;
        }
        String base = System.getenv().getOrDefault("MONGO_URI", "mongodb://localhost:27017/budget");
        return base.replaceFirst("^(mongodb://[^/?]+)(/[^?]*)?", "$1/" + database);
    }
}
