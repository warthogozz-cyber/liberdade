package br.com.liberdadefamilia.learn.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MonthlyRateTest {

    @ParameterizedTest
    @ValueSource(strings = {"0", "10", "12", "100", "-5"})
    void roundTripsAnnualRate(String rate) {
        BigDecimal annual = new BigDecimal(rate);
        BigDecimal monthly = MonthlyRate.ofAnnualPercent(annual);
        assertThat(MonthlyRate.annualFromMonthly(monthly)).isCloseTo(annual, within(new BigDecimal("1E-12")));
    }

    @Test
    void zeroReturnsExactZeroAndMinusHundredThrows() {
        assertThat(MonthlyRate.ofAnnualPercent(BigDecimal.ZERO)).isEqualTo(BigDecimal.ZERO);
        assertThatThrownBy(() -> MonthlyRate.ofAnnualPercent(new BigDecimal("-100")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> MonthlyRate.ofAnnualPercent(new BigDecimal("-120")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
