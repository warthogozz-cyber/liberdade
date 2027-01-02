package br.com.liberdadefamilia.builder.domain;

/** A deterministic formula evaluation or validation error. */
public record FormulaError(ErrorCode code, String detail) {

    public enum ErrorCode {
        SYNTAX_ERROR,
        UNKNOWN_REF,
        CYCLE,
        DIV_ZERO,
        TYPE_ERROR,
        DOMAIN_ERROR,
        OVERFLOW,
        LIMIT_EXCEEDED,
        DISCONNECTED_BINDING;

        /** Whether {@code SEERRO} / {@code IFERROR} is allowed to catch this error (D4). */
        public boolean isRecoverable() {
            return this != CYCLE && this != LIMIT_EXCEEDED && this != SYNTAX_ERROR;
        }
    }
}
