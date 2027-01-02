package br.com.liberdadefamilia.builder.domain;

import br.com.liberdadefamilia.builder.domain.DecimalMath.MathFailure;
import br.com.liberdadefamilia.builder.domain.FormulaError.ErrorCode;
import br.com.liberdadefamilia.builder.domain.FormulaNode.BinaryNode;
import br.com.liberdadefamilia.builder.domain.FormulaNode.BinaryOp;
import br.com.liberdadefamilia.builder.domain.FormulaNode.BoolLiteral;
import br.com.liberdadefamilia.builder.domain.FormulaNode.CallNode;
import br.com.liberdadefamilia.builder.domain.FormulaNode.ColumnRefNode;
import br.com.liberdadefamilia.builder.domain.FormulaNode.NumberLiteral;
import br.com.liberdadefamilia.builder.domain.FormulaNode.RefNode;
import br.com.liberdadefamilia.builder.domain.FormulaNode.StringLiteral;
import br.com.liberdadefamilia.builder.domain.FormulaNode.UnaryNode;
import br.com.liberdadefamilia.builder.domain.FormulaValue.BoolValue;
import br.com.liberdadefamilia.builder.domain.FormulaValue.EmptyValue;
import br.com.liberdadefamilia.builder.domain.FormulaValue.ErrorValue;
import br.com.liberdadefamilia.builder.domain.FormulaValue.NumberValue;
import br.com.liberdadefamilia.builder.domain.FormulaValue.TextValue;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * Deterministic AST evaluator with shared operation budget ({@link BoardLimits#MAX_EVAL_OPS}), monotonic deadline
 * ({@link BoardLimits#MAX_EVAL_MS}), lazy short-circuiting ({@code SE}, {@code E}, {@code OU}), and safe {@code SEERRO}
 * that never swallows {@code CYCLE} or {@code LIMIT_EXCEEDED} (D1–D4).
 */
public final class FormulaEngine {

    /** Lookup context for a single formula evaluation. */
    public interface EvalContext {
        @Nullable
        FormulaValue resolveRef(String slug);

        @Nullable
        List<FormulaValue> resolveColumn(String tableSlug, String columnSlug);
    }

    /** Shared execution budget across an entire board evaluation. */
    public static final class Budget {
        private final int maxOps;
        private final long deadlineNanos;
        private int ops;

        public Budget(int maxOps, long maxEvalMs) {
            this.maxOps = maxOps;
            this.deadlineNanos = System.nanoTime() + (maxEvalMs * 1_000_000L);
        }

        public static Budget standard() {
            return new Budget(BoardLimits.MAX_EVAL_OPS, BoardLimits.MAX_EVAL_MS);
        }

        @Nullable
        FormulaError tick() {
            ops++;
            if (ops > maxOps) {
                return new FormulaError(ErrorCode.LIMIT_EXCEEDED, "Limite de operações de cálculo excedido");
            }
            if ((ops & 63) == 0 && System.nanoTime() > deadlineNanos) {
                return new FormulaError(ErrorCode.LIMIT_EXCEEDED, "Tempo limite de cálculo excedido");
            }
            return null;
        }
    }

    private FormulaEngine() {}

    public static FormulaValue evaluate(FormulaNode node, EvalContext context, Budget budget) {
        FormulaError budgetError = budget.tick();
        if (budgetError != null) {
            return new ErrorValue(budgetError);
        }
        return switch (node) {
            case NumberLiteral n -> new NumberValue(n.value());
            case StringLiteral s -> new TextValue(s.value());
            case BoolLiteral b -> new BoolValue(b.value());
            case RefNode r -> {
                FormulaValue resolved = context.resolveRef(r.slug());
                yield resolved != null
                        ? resolved
                        : error(ErrorCode.UNKNOWN_REF, "Referência não encontrada: " + r.slug());
            }
            case ColumnRefNode c ->
                error(
                        ErrorCode.TYPE_ERROR,
                        "Referência de coluna só pode ser usada em função agregadora: " + c.tableSlug() + "."
                                + c.columnSlug());
            case UnaryNode u -> evaluateUnary(u, context, budget);
            case BinaryNode b -> evaluateBinary(b, context, budget);
            case CallNode call -> evaluateCall(call, context, budget);
        };
    }

    private static FormulaValue evaluateUnary(UnaryNode node, EvalContext context, Budget budget) {
        FormulaValue operand = evaluate(node.operand(), context, budget);
        if (operand instanceof ErrorValue err) {
            return err;
        }
        return switch (node.op()) {
            case PLUS -> {
                BigDecimal n = toNumber(operand);
                if (n == null) {
                    yield error(ErrorCode.TYPE_ERROR, "Operador '+' exige número");
                }
                yield new NumberValue(n);
            }
            case MINUS -> {
                BigDecimal n = toNumber(operand);
                if (n == null) {
                    yield error(ErrorCode.TYPE_ERROR, "Operador '-' exige número");
                }
                try {
                    yield new NumberValue(DecimalMath.negate(n));
                } catch (MathFailure f) {
                    yield new ErrorValue(f.error());
                }
            }
            case NOT -> {
                if (operand instanceof BoolValue b) {
                    yield new BoolValue(!b.value());
                }
                yield error(ErrorCode.TYPE_ERROR, "Operador 'NAO' exige valor lógico");
            }
        };
    }

    private static FormulaValue evaluateBinary(BinaryNode node, EvalContext context, Budget budget) {
        if (node.op() == BinaryOp.AND) {
            FormulaValue left = evaluate(node.left(), context, budget);
            if (left instanceof ErrorValue err) {
                return err;
            }
            if (!(left instanceof BoolValue lb)) {
                return error(ErrorCode.TYPE_ERROR, "Operador 'E' exige valores lógicos");
            }
            if (!lb.value()) {
                return new BoolValue(false);
            }
            FormulaValue right = evaluate(node.right(), context, budget);
            if (right instanceof ErrorValue err) {
                return err;
            }
            if (!(right instanceof BoolValue rb)) {
                return error(ErrorCode.TYPE_ERROR, "Operador 'E' exige valores lógicos");
            }
            return new BoolValue(rb.value());
        }
        if (node.op() == BinaryOp.OR) {
            FormulaValue left = evaluate(node.left(), context, budget);
            if (left instanceof ErrorValue err) {
                return err;
            }
            if (!(left instanceof BoolValue lb)) {
                return error(ErrorCode.TYPE_ERROR, "Operador 'OU' exige valores lógicos");
            }
            if (lb.value()) {
                return new BoolValue(true);
            }
            FormulaValue right = evaluate(node.right(), context, budget);
            if (right instanceof ErrorValue err) {
                return err;
            }
            if (!(right instanceof BoolValue rb)) {
                return error(ErrorCode.TYPE_ERROR, "Operador 'OU' exige valores lógicos");
            }
            return new BoolValue(rb.value());
        }

        FormulaValue left = evaluate(node.left(), context, budget);
        if (left instanceof ErrorValue err) {
            return err;
        }
        FormulaValue right = evaluate(node.right(), context, budget);
        if (right instanceof ErrorValue err) {
            return err;
        }

        return switch (node.op()) {
            case ADD, SUB, MUL, DIV, POW -> evaluateArithmetic(node.op(), left, right);
            case EQ, NEQ -> evaluateEquality(node.op() == BinaryOp.EQ, left, right);
            case LT, LTE, GT, GTE -> evaluateOrdering(node.op(), left, right);
            case AND, OR -> throw new IllegalStateException("Handled above");
        };
    }

    private static FormulaValue evaluateArithmetic(BinaryOp op, FormulaValue left, FormulaValue right) {
        BigDecimal a = toNumber(left);
        BigDecimal b = toNumber(right);
        if (a == null || b == null) {
            return error(ErrorCode.TYPE_ERROR, "Operação aritmética exige números");
        }
        try {
            BigDecimal result = switch (op) {
                case ADD -> DecimalMath.add(a, b);
                case SUB -> DecimalMath.subtract(a, b);
                case MUL -> DecimalMath.multiply(a, b);
                case DIV -> DecimalMath.divide(a, b);
                case POW -> DecimalMath.pow(a, b);
                default -> throw new IllegalStateException("Not arithmetic: " + op);
            };
            return new NumberValue(result);
        } catch (MathFailure f) {
            return new ErrorValue(f.error());
        }
    }

    private static FormulaValue evaluateEquality(boolean eq, FormulaValue left, FormulaValue right) {
        if ((left instanceof NumberValue || left instanceof EmptyValue)
                && (right instanceof NumberValue || right instanceof EmptyValue)) {
            BigDecimal a = toNumber(left);
            BigDecimal b = toNumber(right);
            boolean same = a.compareTo(b) == 0;
            return new BoolValue(eq == same);
        }
        if (left instanceof TextValue lt && right instanceof TextValue rt) {
            boolean same = lt.value().equals(rt.value());
            return new BoolValue(eq == same);
        }
        if (left instanceof BoolValue lb && right instanceof BoolValue rb) {
            boolean same = lb.value() == rb.value();
            return new BoolValue(eq == same);
        }
        return error(ErrorCode.TYPE_ERROR, "Comparação entre tipos incompatíveis");
    }

    private static FormulaValue evaluateOrdering(BinaryOp op, FormulaValue left, FormulaValue right) {
        BigDecimal a = toNumber(left);
        BigDecimal b = toNumber(right);
        if (a == null || b == null) {
            return error(ErrorCode.TYPE_ERROR, "Comparação numérica exige números");
        }
        int cmp = a.compareTo(b);
        return new BoolValue(
                switch (op) {
                    case LT -> cmp < 0;
                    case LTE -> cmp <= 0;
                    case GT -> cmp > 0;
                    case GTE -> cmp >= 0;
                    default -> throw new IllegalStateException("Not ordering: " + op);
                });
    }

    private static FormulaValue evaluateCall(CallNode call, EvalContext context, Budget budget) {
        String fn = call.function().toLowerCase(Locale.ROOT);
        List<FormulaNode> args = call.args();
        return switch (fn) {
            case "soma", "sum" -> evalAggregate(args, context, budget, AggKind.SUM);
            case "media", "average", "avg" -> evalAggregate(args, context, budget, AggKind.AVG);
            case "min" -> evalAggregate(args, context, budget, AggKind.MIN);
            case "max" -> evalAggregate(args, context, budget, AggKind.MAX);
            case "contar", "count" -> evalAggregate(args, context, budget, AggKind.COUNT);
            case "se", "if" -> evalIf(args, context, budget);
            case "arred", "round" -> evalRound(args, context, budget);
            case "abs" -> evalAbs(args, context, budget);
            case "seerro", "iferror" -> evalIfError(args, context, budget);
            case "e", "and" -> evalLogicalAll(args, context, budget);
            case "ou", "or" -> evalLogicalAny(args, context, budget);
            case "nao", "not" -> evalLogicalNot(args, context, budget);
            default -> error(ErrorCode.SYNTAX_ERROR, "Função desconhecida: " + call.function());
        };
    }

    private enum AggKind {
        SUM,
        AVG,
        MIN,
        MAX,
        COUNT
    }

    private static FormulaValue evalAggregate(
            List<FormulaNode> args, EvalContext context, Budget budget, AggKind kind) {
        if (args.isEmpty()) {
            return error(ErrorCode.SYNTAX_ERROR, "Função agregadora exige ao menos um argumento");
        }
        List<BigDecimal> numbers = new ArrayList<>();
        for (FormulaNode arg : args) {
            if (arg instanceof ColumnRefNode col) {
                List<FormulaValue> columnValues = context.resolveColumn(col.tableSlug(), col.columnSlug());
                if (columnValues == null) {
                    return error(
                            ErrorCode.UNKNOWN_REF,
                            "Coluna não encontrada: " + col.tableSlug() + "." + col.columnSlug());
                }
                for (FormulaValue v : columnValues) {
                    FormulaError budgetError = budget.tick();
                    if (budgetError != null) {
                        return new ErrorValue(budgetError);
                    }
                    if (v instanceof ErrorValue err) {
                        return err;
                    }
                    if (v instanceof NumberValue n) {
                        numbers.add(n.value());
                    }
                    // EmptyValue and TextValue in columns are ignored by aggregates (§5.3.2)
                }
            } else {
                FormulaValue v = evaluate(arg, context, budget);
                if (v instanceof ErrorValue err) {
                    return err;
                }
                if (v instanceof NumberValue n) {
                    numbers.add(n.value());
                } else if (v instanceof EmptyValue) {
                    // Ignored in aggregates
                } else {
                    return error(ErrorCode.TYPE_ERROR, "Argumento de função agregadora deve ser numérico");
                }
            }
        }
        if (kind == AggKind.COUNT) {
            return new NumberValue(BigDecimal.valueOf(numbers.size()));
        }
        if (numbers.isEmpty()) {
            if (kind == AggKind.AVG) {
                return error(ErrorCode.DIV_ZERO, "Média sem valores numéricos");
            }
            return new NumberValue(BigDecimal.ZERO);
        }
        try {
            return switch (kind) {
                case SUM -> {
                    BigDecimal total = BigDecimal.ZERO;
                    for (BigDecimal n : numbers) {
                        total = DecimalMath.add(total, n);
                    }
                    yield new NumberValue(total);
                }
                case AVG -> {
                    BigDecimal total = BigDecimal.ZERO;
                    for (BigDecimal n : numbers) {
                        total = DecimalMath.add(total, n);
                    }
                    yield new NumberValue(DecimalMath.divide(total, BigDecimal.valueOf(numbers.size())));
                }
                case MIN -> {
                    BigDecimal best = numbers.get(0);
                    for (int i = 1; i < numbers.size(); i++) {
                        if (numbers.get(i).compareTo(best) < 0) {
                            best = numbers.get(i);
                        }
                    }
                    yield new NumberValue(best);
                }
                case MAX -> {
                    BigDecimal best = numbers.get(0);
                    for (int i = 1; i < numbers.size(); i++) {
                        if (numbers.get(i).compareTo(best) > 0) {
                            best = numbers.get(i);
                        }
                    }
                    yield new NumberValue(best);
                }
                case COUNT -> throw new IllegalStateException("Handled above");
            };
        } catch (MathFailure f) {
            return new ErrorValue(f.error());
        }
    }

    private static FormulaValue evalIf(List<FormulaNode> args, EvalContext context, Budget budget) {
        if (args.size() != 3) {
            return error(ErrorCode.SYNTAX_ERROR, "SE exige 3 argumentos");
        }
        FormulaValue cond = evaluate(args.get(0), context, budget);
        if (cond instanceof ErrorValue err) {
            return err;
        }
        if (!(cond instanceof BoolValue b)) {
            return error(ErrorCode.TYPE_ERROR, "A condição de SE deve ser lógica");
        }
        return b.value() ? evaluate(args.get(1), context, budget) : evaluate(args.get(2), context, budget);
    }

    private static FormulaValue evalRound(List<FormulaNode> args, EvalContext context, Budget budget) {
        if (args.size() != 2) {
            return error(ErrorCode.SYNTAX_ERROR, "ARRED exige 2 argumentos");
        }
        FormulaValue val = evaluate(args.get(0), context, budget);
        if (val instanceof ErrorValue err) {
            return err;
        }
        FormulaValue places = evaluate(args.get(1), context, budget);
        if (places instanceof ErrorValue err) {
            return err;
        }
        BigDecimal n = toNumber(val);
        BigDecimal p = toNumber(places);
        if (n == null || p == null) {
            return error(ErrorCode.TYPE_ERROR, "ARRED exige argumentos numéricos");
        }
        try {
            return new NumberValue(DecimalMath.round(n, p));
        } catch (MathFailure f) {
            return new ErrorValue(f.error());
        }
    }

    private static FormulaValue evalAbs(List<FormulaNode> args, EvalContext context, Budget budget) {
        if (args.size() != 1) {
            return error(ErrorCode.SYNTAX_ERROR, "ABS exige 1 argumento");
        }
        FormulaValue val = evaluate(args.get(0), context, budget);
        if (val instanceof ErrorValue err) {
            return err;
        }
        BigDecimal n = toNumber(val);
        if (n == null) {
            return error(ErrorCode.TYPE_ERROR, "ABS exige argumento numérico");
        }
        try {
            return new NumberValue(DecimalMath.abs(n));
        } catch (MathFailure f) {
            return new ErrorValue(f.error());
        }
    }

    private static FormulaValue evalIfError(List<FormulaNode> args, EvalContext context, Budget budget) {
        if (args.size() != 2) {
            return error(ErrorCode.SYNTAX_ERROR, "SEERRO exige 2 argumentos");
        }
        FormulaValue primary = evaluate(args.get(0), context, budget);
        if (primary instanceof ErrorValue err) {
            if (!err.error().code().isRecoverable()) {
                return err;
            }
            return evaluate(args.get(1), context, budget);
        }
        return primary;
    }

    private static FormulaValue evalLogicalAll(List<FormulaNode> args, EvalContext context, Budget budget) {
        if (args.size() < 2) {
            return error(ErrorCode.SYNTAX_ERROR, "E exige ao menos 2 argumentos");
        }
        for (FormulaNode arg : args) {
            FormulaValue v = evaluate(arg, context, budget);
            if (v instanceof ErrorValue err) {
                return err;
            }
            if (!(v instanceof BoolValue b)) {
                return error(ErrorCode.TYPE_ERROR, "E exige argumentos lógicos");
            }
            if (!b.value()) {
                return new BoolValue(false);
            }
        }
        return new BoolValue(true);
    }

    private static FormulaValue evalLogicalAny(List<FormulaNode> args, EvalContext context, Budget budget) {
        if (args.size() < 2) {
            return error(ErrorCode.SYNTAX_ERROR, "OU exige ao menos 2 argumentos");
        }
        for (FormulaNode arg : args) {
            FormulaValue v = evaluate(arg, context, budget);
            if (v instanceof ErrorValue err) {
                return err;
            }
            if (!(v instanceof BoolValue b)) {
                return error(ErrorCode.TYPE_ERROR, "OU exige argumentos lógicos");
            }
            if (b.value()) {
                return new BoolValue(true);
            }
        }
        return new BoolValue(false);
    }

    private static FormulaValue evalLogicalNot(List<FormulaNode> args, EvalContext context, Budget budget) {
        if (args.size() != 1) {
            return error(ErrorCode.SYNTAX_ERROR, "NAO exige 1 argumento");
        }
        FormulaValue v = evaluate(args.get(0), context, budget);
        if (v instanceof ErrorValue err) {
            return err;
        }
        if (!(v instanceof BoolValue b)) {
            return error(ErrorCode.TYPE_ERROR, "NAO exige argumento lógico");
        }
        return new BoolValue(!b.value());
    }

    private static @Nullable BigDecimal toNumber(FormulaValue value) {
        if (value instanceof NumberValue n) {
            return n.value();
        }
        if (value instanceof EmptyValue) {
            return BigDecimal.ZERO;
        }
        return null;
    }

    private static ErrorValue error(ErrorCode code, String detail) {
        return new ErrorValue(new FormulaError(code, detail));
    }
}
