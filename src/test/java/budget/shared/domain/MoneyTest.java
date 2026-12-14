package budget.shared.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void arithmeticIsExact() {
        assertThat(Money.of("0.1").add(Money.of("0.2"))).isEqualTo(Money.of("0.3"));
        assertThat(Money.of("1.00").subtract(Money.of("0.01"))).isEqualTo(Money.of("0.99"));
    }

    @Test
    void equalityIgnoresScale() {
        assertThat(Money.of("500.00")).isEqualTo(Money.of(500)).hasSameHashCodeAs(Money.of(500));
        assertThat(Money.of("0.00")).isEqualTo(Money.ZERO).hasSameHashCodeAs(Money.ZERO);
    }

    @Test
    void comparisonsAndZero() {
        assertThat(Money.of(2).isGreaterThan(Money.of(1))).isTrue();
        assertThat(Money.of(1).isLessThan(Money.of(2))).isTrue();
        assertThat(Money.of(1).isGreaterThan(Money.of(1))).isFalse();
        assertThat(Money.ZERO.isZero()).isTrue();
        assertThat(Money.of(-1).isNegative()).isTrue();
        assertThat(Money.of(1).isPositive()).isTrue();
    }
}
