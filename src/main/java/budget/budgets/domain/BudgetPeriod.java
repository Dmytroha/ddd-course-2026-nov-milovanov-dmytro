package budget.budgets.domain;

import java.util.regex.Pattern;

/**
 * Value Object: a calendar month (year plus month 1..12), written {@code YYYY-MM}, e.g. {@code 2026-05}.
 * Immutable, equal by value, and an invalid month is refused when the period is created.
 */
public record BudgetPeriod(int year, int month) {

    private static final Pattern FORMAT = Pattern.compile("(\\d{4})-(\\d{2})");

    public BudgetPeriod {
        if (year < 1 || year > 9999) {
            throw new IllegalArgumentException("year must be in 1..9999: " + year);
        }
        if (month < 1 || month > 12) {
            throw new IllegalArgumentException("month must be in 1..12: " + month);
        }
    }

    /** Parses {@code YYYY-MM}; anything else (wrong shape, month 00 or 13) is an {@link IllegalArgumentException}. */
    public static BudgetPeriod parse(String text) {
        if (text == null) {
            throw new IllegalArgumentException("period is required");
        }
        var matcher = FORMAT.matcher(text);
        if (!matcher.matches()) {
            throw new IllegalArgumentException("period must look like YYYY-MM: " + text);
        }
        return new BudgetPeriod(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)));
    }

    @Override
    public String toString() {
        return String.format("%04d-%02d", year, month);
    }
}
