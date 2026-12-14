package budget.support;

import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.mongodb.MongoDBContainer;

/**
 * Base for integration tests of the fully wired application against a real, throwaway MongoDB.
 *
 * <p>Where Docker is available (a developer machine) the test starts a MongoDB container itself and
 * points the application at it; Testcontainers' Ryuk stops it when the JVM exits. In CI the job already
 * runs inside a container without a Docker socket and provides a MongoDB service (MONGO_URI); there the
 * tests use that server with a random database name, so every run is isolated and throwaway as well.
 */
@Tag("integration")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
public abstract class MongoIntegrationTest {

    private static final MongoDBContainer MONGO = startContainerIfDockerAvailable();

    private static MongoDBContainer startContainerIfDockerAvailable() {
        if (!DockerClientFactory.instance().isDockerAvailable()) {
            return null;
        }
        MongoDBContainer container = new MongoDBContainer("mongo:7.0.14");
        container.start();
        return container;
    }

    @DynamicPropertySource
    static void mongoProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.mongodb.uri", MongoIntegrationTest::mongoUri);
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
