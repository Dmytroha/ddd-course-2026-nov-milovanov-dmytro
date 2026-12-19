package budget.support;

import com.jayway.jsonpath.JsonPath;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.springframework.boot.test.web.server.LocalServerPort;

/** Integration base that calls the running application over real HTTP on its random port. */
public abstract class ApiIntegrationTest extends StoresIntegrationTest {

    @LocalServerPort protected int port;
    private final HttpClient http = HttpClient.newHttpClient();

    protected HttpResponse<String> post(String path, String json) {
        return send(HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)).build());
    }

    protected HttpResponse<String> get(String path) {
        return send(HttpRequest.newBuilder(uri(path)).GET().build());
    }

    /** Opens an account over HTTP and returns its id. */
    protected String openAccount(String owner, String initialDeposit) {
        HttpResponse<String> created =
                post("/accounts", "{\"owner\":\"" + owner + "\",\"initialDeposit\":" + initialDeposit + "}");
        if (created.statusCode() != 201) {
            throw new AssertionError("expected 201 but got " + created.statusCode() + ": " + created.body());
        }
        return json(created, "$.id");
    }

    protected static String json(HttpResponse<String> response, String path) {
        Object value = JsonPath.read(response.body(), path);
        return String.valueOf(value);
    }

    protected static BigDecimal number(HttpResponse<String> response, String path) {
        return new BigDecimal(json(response, path));
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private HttpResponse<String> send(HttpRequest request) {
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
