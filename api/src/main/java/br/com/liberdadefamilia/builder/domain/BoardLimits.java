package br.com.liberdadefamilia.builder.domain;

import java.math.BigDecimal;

/** Shared anti-DoS and structural limits for the Construtor formula engine and board definitions (D1–D5). */
public final class BoardLimits {

    public static final int MAX_DEFINITION_BYTES = 262_144;
    public static final int MAX_FORMULA_LENGTH = 500;
    public static final int MAX_AST_DEPTH = 20;
    public static final int MAX_AST_NODES = 128;
    public static final int MAX_VARIABLES = 50;
    public static final int MAX_TABLES = 5;
    public static final int MAX_COLUMNS_PER_TABLE = 12;
    public static final int MAX_ROWS_PER_TABLE = 100;
    public static final int MAX_SUMMARIES = 12;
    public static final int MAX_EVAL_OPS = 50_000;
    public static final long MAX_EVAL_MS = 200L;
    public static final int MAX_BOARDS_PER_WORKSPACE = 50;
    public static final int FREE_ACTIVE_BOARDS = 2;
    public static final BigDecimal MAX_MAGNITUDE = new BigDecimal("1E24");
    public static final int MAX_INT_EXPONENT = 600;
    public static final int MAX_FRAC_EXPONENT = 100;
    public static final int MAX_TEXT_LENGTH = 120;
    public static final int MAX_LABEL_LENGTH = 80;

    private BoardLimits() {}
}
