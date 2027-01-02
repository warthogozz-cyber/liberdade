package br.com.liberdadefamilia.builder.domain;

import java.math.BigDecimal;
import java.util.List;

/** Immutable AST nodes produced by {@link FormulaParser}. */
public sealed interface FormulaNode {

    enum UnaryOp {
        PLUS,
        MINUS,
        NOT
    }

    enum BinaryOp {
        ADD,
        SUB,
        MUL,
        DIV,
        POW,
        EQ,
        NEQ,
        LT,
        LTE,
        GT,
        GTE,
        AND,
        OR
    }

    record NumberLiteral(BigDecimal value) implements FormulaNode {}

    record StringLiteral(String value) implements FormulaNode {}

    record BoolLiteral(boolean value) implements FormulaNode {}

    record RefNode(String slug) implements FormulaNode {}

    record ColumnRefNode(String tableSlug, String columnSlug) implements FormulaNode {}

    record UnaryNode(UnaryOp op, FormulaNode operand) implements FormulaNode {}

    record BinaryNode(BinaryOp op, FormulaNode left, FormulaNode right) implements FormulaNode {}

    record CallNode(String function, List<FormulaNode> args) implements FormulaNode {}
}
