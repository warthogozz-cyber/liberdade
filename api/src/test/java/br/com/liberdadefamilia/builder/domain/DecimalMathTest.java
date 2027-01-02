package br.com.liberdadefamilia.builder.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.liberdadefamilia.builder.domain.BoardDefinition.ValueType;
import br.com.liberdadefamilia.builder.domain.DecimalMath.MathFailure;
import br.com.liberdadefamilia.builder.domain.FormulaError.ErrorCode;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class DecimalMathTest {

    @Test
    void halfEvenTieBreaking() throws Exception {
        assertThat(DecimalMath.round(new BigDecimal("2.5"), BigDecimal.ZERO)).isEqualByComparingTo("2");
        assertThat(DecimalMath.round(new BigDecimal("3.5"), BigDecimal.ZERO)).isEqualByComparingTo("4");
        assertThat(DecimalMath.round(new BigDecimal("1.005"), BigDecimal.TWO)).isEqualByComparingTo("1.00");
        assertThat(DecimalMath.round(new BigDecimal("1.015"), BigDecimal.TWO)).isEqualByComparingTo("1.02");
        assertThat(DecimalMath.formatNumber(new BigDecimal("-0.001"), ValueType.MONEY))
                .isEqualTo("0.00");
        assertThat(DecimalMath.formatNumber(new BigDecimal("12.3450"), ValueType.NUMBER))
                .isEqualTo("12.345");
        assertThat(DecimalMath.formatNumber(new BigDecimal("0.0000"), ValueType.NUMBER))
                .isEqualTo("0");
    }

    @Test
    void integerPositiveAndNegativePow() throws Exception {
        BigDecimal rate = new BigDecimal("1.015");
        BigDecimal neg24 = DecimalMath.pow(rate, new BigDecimal("-24"));
        assertThat(neg24.setScale(10, java.math.RoundingMode.HALF_EVEN)).isEqualByComparingTo("0.6995439195");
        assertThat(DecimalMath.pow(new BigDecimal("2"), BigDecimal.ZERO)).isEqualByComparingTo("1");
        assertThat(DecimalMath.pow(BigDecimal.ZERO, new BigDecimal("5"))).isEqualByComparingTo("0");
        assertThat(DecimalMath.pow(new BigDecimal("2"), new BigDecimal("10"))).isEqualByComparingTo("1024");
    }

    @Test
    void fractionalPowMatchesMonthlyRoot() throws Exception {
        BigDecimal oneTwelfth = DecimalMath.divide(BigDecimal.ONE, BigDecimal.valueOf(12));
        BigDecimal root = DecimalMath.pow(new BigDecimal("1.12"), oneTwelfth);
        BigDecimal monthly = DecimalMath.subtract(root, BigDecimal.ONE);
        assertThat(monthly.setScale(12, java.math.RoundingMode.HALF_EVEN)).isEqualByComparingTo("0.009488792935");
        assertThat(DecimalMath.pow(BigDecimal.ZERO, new BigDecimal("0.5"))).isEqualByComparingTo("0");
        assertThat(DecimalMath.pow(new BigDecimal("0.25"), new BigDecimal("0.5"))
                        .setScale(10, java.math.RoundingMode.HALF_EVEN))
                .isEqualByComparingTo("0.5000000000");
        assertThat(DecimalMath.pow(new BigDecimal("10"), new BigDecimal("-0.5"))
                        .setScale(6, java.math.RoundingMode.HALF_EVEN))
                .isEqualByComparingTo("0.316228");
        assertThat(DecimalMath.pow(new BigDecimal("1.01"), new BigDecimal("0.5"))
                        .setScale(6, java.math.RoundingMode.HALF_EVEN))
                .isEqualByComparingTo("1.004988");
        assertThat(DecimalMath.formatNumber(new BigDecimal("5.5"), ValueType.PERCENT))
                .isEqualTo("5.50");
        assertThat(DecimalMath.formatNumber(new BigDecimal("5.5"), ValueType.TEXT))
                .isEqualTo("5.5");
        assertThat(DecimalMath.formatNumber(new BigDecimal("5.5"), ValueType.FORMULA))
                .isEqualTo("5.5");
    }

    @Test
    void zeroPowZeroAndNegativeBaseFracPowFailDomain() {
        assertThatThrownBy(() -> DecimalMath.pow(BigDecimal.ZERO, BigDecimal.ZERO))
                .isInstanceOf(MathFailure.class)
                .extracting(e -> ((MathFailure) e).error().code())
                .isEqualTo(ErrorCode.DOMAIN_ERROR);
        assertThatThrownBy(() -> DecimalMath.pow(BigDecimal.ZERO, new BigDecimal("-2")))
                .isInstanceOf(MathFailure.class)
                .extracting(e -> ((MathFailure) e).error().code())
                .isEqualTo(ErrorCode.DOMAIN_ERROR);
        assertThatThrownBy(() -> DecimalMath.pow(new BigDecimal("-4"), new BigDecimal("0.5")))
                .isInstanceOf(MathFailure.class)
                .extracting(e -> ((MathFailure) e).error().code())
                .isEqualTo(ErrorCode.DOMAIN_ERROR);
        assertThatThrownBy(() -> DecimalMath.round(BigDecimal.TEN, new BigDecimal("7")))
                .isInstanceOf(MathFailure.class)
                .extracting(e -> ((MathFailure) e).error().code())
                .isEqualTo(ErrorCode.DOMAIN_ERROR);
        assertThatThrownBy(() -> DecimalMath.round(BigDecimal.TEN, new BigDecimal("1.5")))
                .isInstanceOf(MathFailure.class)
                .extracting(e -> ((MathFailure) e).error().code())
                .isEqualTo(ErrorCode.DOMAIN_ERROR);
        assertThatThrownBy(() -> DecimalMath.divide(BigDecimal.TEN, BigDecimal.ZERO))
                .isInstanceOf(MathFailure.class)
                .extracting(e -> ((MathFailure) e).error().code())
                .isEqualTo(ErrorCode.DIV_ZERO);
    }

    @Test
    void rejectsLargeExponentsAndMagnitudeOverflow() {
        assertThatThrownBy(() -> DecimalMath.pow(BigDecimal.TWO, new BigDecimal("601")))
                .isInstanceOf(MathFailure.class)
                .extracting(e -> ((MathFailure) e).error().code())
                .isEqualTo(ErrorCode.OVERFLOW);
        assertThatThrownBy(() -> DecimalMath.pow(BigDecimal.TWO, new BigDecimal("100.5")))
                .isInstanceOf(MathFailure.class)
                .extracting(e -> ((MathFailure) e).error().code())
                .isEqualTo(ErrorCode.OVERFLOW);
        assertThatThrownBy(() -> DecimalMath.multiply(new BigDecimal("1E13"), new BigDecimal("1E13")))
                .isInstanceOf(MathFailure.class)
                .extracting(e -> ((MathFailure) e).error().code())
                .isEqualTo(ErrorCode.OVERFLOW);
        assertThatThrownBy(() -> DecimalMath.pow(new BigDecimal("10"), new BigDecimal("25")))
                .isInstanceOf(MathFailure.class)
                .extracting(e -> ((MathFailure) e).error().code())
                .isEqualTo(ErrorCode.OVERFLOW);
    }
}
