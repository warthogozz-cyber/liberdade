package br.com.liberdadefamilia.builder.domain;

import br.com.liberdadefamilia.builder.domain.FormulaError.ErrorCode;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;

/**
 * Deterministic decimal arithmetic for the Construtor engine (D1, D3). Uses {@link MathContext#DECIMAL128} (34 digits,
 * {@link RoundingMode#HALF_EVEN}) and zero IEEE-754 floating point.
 */
public final class DecimalMath {

    public static final MathContext MC = MathContext.DECIMAL128;

    private static final MathContext INTERNAL_MC = new MathContext(38, RoundingMode.HALF_EVEN);
    private static final BigDecimal TWO = BigDecimal.valueOf(2);
    private static final BigDecimal THREE_QUARTERS = new BigDecimal("0.75");
    private static final BigDecimal THREE_HALVES = new BigDecimal("1.5");
    private static final BigDecimal LN2 = new BigDecimal("0.6931471805599453094172321214581765680755");
    private static final BigDecimal EPSILON = new BigDecimal("1E-38");
    private static final BigDecimal MAX_EXP_ARG = BigDecimal.valueOf(60);
    private static final int MAX_SERIES_ITERATIONS = 500;

    private DecimalMath() {}

    /** Checked math error carrying the exact {@link ErrorCode}. */
    public static final class MathFailure extends Exception {
        private final FormulaError error;

        public MathFailure(ErrorCode code, String detail) {
            super(detail);
            this.error = new FormulaError(code, detail);
        }

        public FormulaError error() {
            return error;
        }
    }

    public static BigDecimal add(BigDecimal a, BigDecimal b) throws MathFailure {
        return checkMagnitude(a.add(b, MC));
    }

    public static BigDecimal subtract(BigDecimal a, BigDecimal b) throws MathFailure {
        return checkMagnitude(a.subtract(b, MC));
    }

    public static BigDecimal multiply(BigDecimal a, BigDecimal b) throws MathFailure {
        return checkMagnitude(a.multiply(b, MC));
    }

    public static BigDecimal divide(BigDecimal a, BigDecimal b) throws MathFailure {
        if (b.signum() == 0) {
            throw new MathFailure(ErrorCode.DIV_ZERO, "Divisão por zero");
        }
        return checkMagnitude(a.divide(b, MC));
    }

    public static BigDecimal negate(BigDecimal a) throws MathFailure {
        return checkMagnitude(a.negate(MC));
    }

    public static BigDecimal abs(BigDecimal a) throws MathFailure {
        return checkMagnitude(a.abs(MC));
    }

    public static BigDecimal round(BigDecimal value, BigDecimal places) throws MathFailure {
        BigDecimal stripped = places.stripTrailingZeros();
        if (stripped.scale() > 0) {
            throw new MathFailure(ErrorCode.DOMAIN_ERROR, "Casas decimais devem ser um número inteiro entre 0 e 6");
        }
        int scale;
        try {
            scale = stripped.intValueExact();
        } catch (ArithmeticException ex) {
            throw new MathFailure(ErrorCode.DOMAIN_ERROR, "Casas decimais devem ser um número inteiro entre 0 e 6");
        }
        if (scale < 0 || scale > 6) {
            throw new MathFailure(ErrorCode.DOMAIN_ERROR, "Casas decimais devem estar entre 0 e 6");
        }
        return checkMagnitude(value.setScale(scale, RoundingMode.HALF_EVEN));
    }

    public static BigDecimal pow(BigDecimal base, BigDecimal exponent) throws MathFailure {
        BigDecimal strippedExp = exponent.stripTrailingZeros();
        if (strippedExp.scale() <= 0) {
            BigInteger intExp = strippedExp.toBigIntegerExact();
            if (intExp.abs().compareTo(BigInteger.valueOf(BoardLimits.MAX_INT_EXPONENT)) > 0) {
                throw new MathFailure(ErrorCode.OVERFLOW, "Expoente fora do limite permitido");
            }
            int n = intExp.intValueExact();
            if (base.signum() == 0 && n <= 0) {
                throw new MathFailure(ErrorCode.DOMAIN_ERROR, "Potência indefinida para base zero");
            }
            if (n == 0) {
                return BigDecimal.ONE;
            }
            if (base.signum() == 0) {
                return BigDecimal.ZERO;
            }
            BigDecimal positive = intPow(base, Math.abs(n));
            if (n < 0) {
                return checkMagnitude(BigDecimal.ONE.divide(positive, MC));
            }
            return positive;
        }
        if (base.signum() < 0 || (base.signum() == 0 && exponent.signum() <= 0)) {
            throw new MathFailure(ErrorCode.DOMAIN_ERROR, "Potência fracionária exige base positiva");
        }
        if (base.signum() == 0) {
            return BigDecimal.ZERO;
        }
        if (exponent.abs().compareTo(BigDecimal.valueOf(BoardLimits.MAX_FRAC_EXPONENT)) > 0) {
            throw new MathFailure(ErrorCode.OVERFLOW, "Expoente fracionário fora do limite permitido");
        }
        BigDecimal lnBase = ln(base);
        BigDecimal y = exponent.multiply(lnBase, INTERNAL_MC);
        if (y.abs().compareTo(MAX_EXP_ARG) > 0) {
            throw new MathFailure(ErrorCode.OVERFLOW, "Resultado fora do limite permitido");
        }
        return checkMagnitude(exp(y).round(MC));
    }

    public static BigDecimal checkMagnitude(BigDecimal value) throws MathFailure {
        if (value.abs().compareTo(BoardLimits.MAX_MAGNITUDE) > 0) {
            throw new MathFailure(ErrorCode.OVERFLOW, "Resultado fora do limite permitido");
        }
        return value;
    }

    /** Plain decimal text with no scientific notation and no trailing zeros (e.g. {@code 0}, {@code 12.5}). */
    public static String toPlainRaw(BigDecimal value) {
        if (value.signum() == 0) {
            return "0";
        }
        BigDecimal stripped = value.stripTrailingZeros();
        if (stripped.scale() < 0) {
            stripped = stripped.setScale(0, RoundingMode.UNNECESSARY);
        }
        return stripped.toPlainString();
    }

    /** Plain decimal text rounded to the target display type's scale. */
    public static String formatNumber(BigDecimal value, BoardDefinition.ValueType type) {
        return switch (type) {
            case MONEY, PERCENT -> {
                BigDecimal scaled = value.setScale(2, RoundingMode.HALF_EVEN);
                yield scaled.signum() == 0 ? "0.00" : scaled.toPlainString();
            }
            case NUMBER -> {
                BigDecimal scaled = value.setScale(4, RoundingMode.HALF_EVEN);
                yield toPlainRaw(scaled);
            }
            case TEXT, FORMULA -> toPlainRaw(value);
        };
    }

    private static BigDecimal intPow(BigDecimal base, int n) throws MathFailure {
        BigDecimal result = BigDecimal.ONE;
        BigDecimal factor = base.round(MC);
        int exp = n;
        while (exp > 0) {
            if ((exp & 1) == 1) {
                result = checkMagnitude(result.multiply(factor, MC));
            }
            exp >>= 1;
            if (exp > 0) {
                factor = checkMagnitude(factor.multiply(factor, MC));
            }
        }
        return result;
    }

    private static BigDecimal ln(BigDecimal x) {
        BigDecimal m = x.round(INTERNAL_MC);
        int k = 0;
        while (m.compareTo(THREE_HALVES) > 0) {
            m = m.divide(TWO, INTERNAL_MC);
            k++;
        }
        while (m.compareTo(THREE_QUARTERS) < 0) {
            m = m.multiply(TWO, INTERNAL_MC);
            k--;
        }
        BigDecimal t = m.subtract(BigDecimal.ONE, INTERNAL_MC)
                .divide(m.add(BigDecimal.ONE, INTERNAL_MC), INTERNAL_MC);
        BigDecimal t2 = t.multiply(t, INTERNAL_MC);
        BigDecimal term = t;
        BigDecimal sum = t;
        for (int i = 3; i < MAX_SERIES_ITERATIONS * 2; i += 2) {
            term = term.multiply(t2, INTERNAL_MC);
            BigDecimal addend = term.divide(BigDecimal.valueOf(i), INTERNAL_MC);
            sum = sum.add(addend, INTERNAL_MC);
            if (addend.abs().compareTo(EPSILON) < 0) {
                break;
            }
        }
        BigDecimal lnM = sum.multiply(TWO, INTERNAL_MC);
        if (k == 0) {
            return lnM;
        }
        return lnM.add(LN2.multiply(BigDecimal.valueOf(k), INTERNAL_MC), INTERNAL_MC);
    }

    private static BigDecimal exp(BigDecimal y) throws MathFailure {
        int k = y.divide(LN2, 0, RoundingMode.HALF_EVEN).intValueExact();
        BigDecimal r = y.subtract(LN2.multiply(BigDecimal.valueOf(k), INTERNAL_MC), INTERNAL_MC);
        BigDecimal sum = BigDecimal.ONE;
        BigDecimal term = BigDecimal.ONE;
        for (int i = 1; i < MAX_SERIES_ITERATIONS; i++) {
            term = term.multiply(r, INTERNAL_MC).divide(BigDecimal.valueOf(i), INTERNAL_MC);
            sum = sum.add(term, INTERNAL_MC);
            if (term.abs().compareTo(EPSILON) < 0) {
                break;
            }
        }
        if (k == 0) {
            return sum;
        }
        BigDecimal scale = intPowInternal(TWO, Math.abs(k));
        return k > 0 ? sum.multiply(scale, INTERNAL_MC) : sum.divide(scale, INTERNAL_MC);
    }

    private static BigDecimal intPowInternal(BigDecimal base, int n) {
        BigDecimal result = BigDecimal.ONE;
        BigDecimal factor = base;
        int exp = n;
        while (exp > 0) {
            if ((exp & 1) == 1) {
                result = result.multiply(factor, INTERNAL_MC);
            }
            exp >>= 1;
            if (exp > 0) {
                factor = factor.multiply(factor, INTERNAL_MC);
            }
        }
        return result;
    }
}
