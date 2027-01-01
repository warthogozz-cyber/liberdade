package br.com.liberdadefamilia.learn.domain;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/**
 * Converts between effective annual percentages and equivalent monthly rates using Newton's method:
 * {@code (1 + a/100)^(1/12) - 1}. Mirrors {@code ventures/domain/MonthlyRoot} while also accepting negative annual
 * rates strictly greater than {@code -100%}.
 */
public final class MonthlyRate {

    public static final MathContext MC = new MathContext(20, RoundingMode.HALF_EVEN);
    private static final BigDecimal TOLERANCE = new BigDecimal("1E-19");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal NEGATIVE_HUNDRED = BigDecimal.valueOf(-100);
    private static final BigDecimal TWELVE_HUNDRED = BigDecimal.valueOf(1200);
    private static final BigDecimal TWELVE = BigDecimal.valueOf(12);
    private static final BigDecimal ELEVEN = BigDecimal.valueOf(11);
    private static final int MAX_ROUNDS = 100;

    private MonthlyRate() {}

    /** Returns the equivalent monthly decimal rate for {@code annualPercent > -100}. Zero yields exact zero. */
    public static BigDecimal ofAnnualPercent(BigDecimal annualPercent) {
        if (annualPercent.compareTo(NEGATIVE_HUNDRED) <= 0) {
            throw new IllegalArgumentException("annualPercent must be greater than -100");
        }
        if (annualPercent.signum() == 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal target = BigDecimal.ONE.add(annualPercent.divide(HUNDRED, MC), MC);
        BigDecimal x = BigDecimal.ONE.add(annualPercent.divide(TWELVE_HUNDRED, MC), MC);
        for (int round = 0; round < MAX_ROUNDS; round++) {
            BigDecimal x11 = x.pow(11, MC);
            BigDecimal next =
                    ELEVEN.multiply(x, MC).add(target.divide(x11, MC), MC).divide(TWELVE, MC);
            boolean done = next.subtract(x, MC).abs().compareTo(TOLERANCE) < 0;
            x = next;
            if (done) {
                break;
            }
        }
        return x.subtract(BigDecimal.ONE, MC);
    }

    /** Converts a monthly decimal rate to the equivalent effective annual percentage: {@code ((1 + i_m)^12 - 1) * 100}. */
    public static BigDecimal annualFromMonthly(BigDecimal monthlyRate) {
        if (monthlyRate.signum() == 0) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.ONE
                .add(monthlyRate, MC)
                .pow(12, MC)
                .subtract(BigDecimal.ONE, MC)
                .multiply(HUNDRED, MC);
    }
}
