package budget.accounts.api.health;

/** HTTP response DTO for the health endpoint. */
public record HealthStatus(String status) {
    public static HealthStatus up() {
        return new HealthStatus("UP");
    }
}
