package br.com.liberdadefamilia.builder.domain;

import java.math.BigDecimal;

/** A runtime value produced by the Construtor formula engine. */
public sealed interface FormulaValue {

    record NumberValue(BigDecimal value) implements FormulaValue {}

    record TextValue(String value) implements FormulaValue {}

    record BoolValue(boolean value) implements FormulaValue {}

    record EmptyValue() implements FormulaValue {
        public static final EmptyValue INSTANCE = new EmptyValue();
    }

    record ErrorValue(FormulaError error) implements FormulaValue {}
}
