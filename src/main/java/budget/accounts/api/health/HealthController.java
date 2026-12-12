package budget.accounts.api.health;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Startup signal for CI: process alive, port listening, routing initialised. Does not check databases. */
@RestController
public class HealthController {

    @GetMapping("/health")
    public HealthStatus health() {
        return HealthStatus.up();
    }
}
