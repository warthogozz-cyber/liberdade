package br.com.liberdadefamilia.markets.domain;

import java.math.BigDecimal;

/**
 * Exact decimal conversions inside the mass ({@code G} ↔ {@code KG}) and volume ({@code ML} ↔ {@code L}) dimensions.
 * Conversions shift the decimal point by 3 places so no division or intermediate rounding ever happens.
 */
public final class UnitNormalizer {

    private static final int KILO_SHIFT = 3;

    private UnitNormalizer() {}

    /** Physical dimension shared by compatible units; {@code EXACT} units only match themselves. */
    public enum Dimension {
        MASS,
        VOLUME,
        EXACT
    }

    /** Result of normalizing a unit price to its canonical unit. */
    public record NormalizedPrice(BigDecimal unitPrice, ProductUnit unit, boolean converted) {}

    public static Dimension dimensionOf(ProductUnit unit) {
        return switch (unit) {
            case G, KG -> Dimension.MASS;
            case ML, L -> Dimension.VOLUME;
            case UN, CX, PCT, DZ -> Dimension.EXACT;
        };
    }

    public static ProductUnit canonicalUnit(ProductUnit unit) {
        return switch (unit) {
            case G -> ProductUnit.KG;
            case ML -> ProductUnit.L;
            case KG, L, UN, CX, PCT, DZ -> unit;
        };
    }

    public static boolean compatible(ProductUnit a, ProductUnit b) {
        if (a == b) {
            return true;
        }
        Dimension dimA = dimensionOf(a);
        return dimA != Dimension.EXACT && dimA == dimensionOf(b);
    }

    /** Converts {@code G → KG} and {@code ML → L} by shifting the decimal point right by 3 places. */
    public static NormalizedPrice normalizePrice(BigDecimal unitPrice, ProductUnit unit) {
        return switch (unit) {
            case G -> new NormalizedPrice(unitPrice.movePointRight(KILO_SHIFT), ProductUnit.KG, true);
            case ML -> new NormalizedPrice(unitPrice.movePointRight(KILO_SHIFT), ProductUnit.L, true);
            case KG, L, UN, CX, PCT, DZ -> new NormalizedPrice(unitPrice, unit, false);
        };
    }

    /** Converts {@code G → KG} and {@code ML → L} by shifting the decimal point left by 3 places. */
    public static BigDecimal normalizeQuantity(BigDecimal quantity, ProductUnit unit) {
        return switch (unit) {
            case G, ML -> quantity.movePointLeft(KILO_SHIFT);
            case KG, L, UN, CX, PCT, DZ -> quantity;
        };
    }
}
