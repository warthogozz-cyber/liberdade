package br.com.liberdadefamilia.builder.domain;

import br.com.liberdadefamilia.builder.domain.FormulaError.ErrorCode;
import br.com.liberdadefamilia.builder.domain.FormulaLexer.Token;
import br.com.liberdadefamilia.builder.domain.FormulaLexer.TokenKind;
import br.com.liberdadefamilia.builder.domain.FormulaNode.BinaryNode;
import br.com.liberdadefamilia.builder.domain.FormulaNode.BinaryOp;
import br.com.liberdadefamilia.builder.domain.FormulaNode.BoolLiteral;
import br.com.liberdadefamilia.builder.domain.FormulaNode.CallNode;
import br.com.liberdadefamilia.builder.domain.FormulaNode.ColumnRefNode;
import br.com.liberdadefamilia.builder.domain.FormulaNode.NumberLiteral;
import br.com.liberdadefamilia.builder.domain.FormulaNode.RefNode;
import br.com.liberdadefamilia.builder.domain.FormulaNode.StringLiteral;
import br.com.liberdadefamilia.builder.domain.FormulaNode.UnaryNode;
import br.com.liberdadefamilia.builder.domain.FormulaNode.UnaryOp;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Recursive-descent AST parser enforcing precedence (§5.3.2) and anti-DoS AST depth/node caps (D1–D3).
 *
 * <p>Precedence (lowest to highest): {@code OU/OR} &lt; {@code E/AND} &lt; {@code NAO/NOT} &lt; comparisons &lt;
 * {@code + -} &lt; {@code * /} &lt; unary {@code + -} &lt; {@code ^} (right-associative with unary RHS) &lt; primary.
 */
public final class FormulaParser {

    public record ParsedFormula(FormulaNode root, Set<String> refs, Set<String> columnRefs) {}

    public static final class ParseException extends Exception {
        private final FormulaError error;

        public ParseException(ErrorCode code, String detail) {
            super(detail);
            this.error = new FormulaError(code, detail);
        }

        public ParseException(FormulaError error) {
            super(error.detail());
            this.error = error;
        }

        public FormulaError error() {
            return error;
        }
    }

    private final List<Token> tokens;
    private final Set<String> refs = new LinkedHashSet<>();
    private final Set<String> columnRefs = new LinkedHashSet<>();
    private int pos;
    private int nodeCount;

    private FormulaParser(List<Token> tokens) {
        this.tokens = tokens;
    }

    public static ParsedFormula parse(String source) throws ParseException {
        List<Token> tokens;
        try {
            tokens = FormulaLexer.tokenize(source);
        } catch (FormulaLexer.LexException ex) {
            throw new ParseException(ex.error());
        }
        FormulaParser parser = new FormulaParser(tokens);
        if (parser.peek().kind() == TokenKind.EOF) {
            throw new ParseException(ErrorCode.SYNTAX_ERROR, "Fórmula vazia");
        }
        FormulaNode root = parser.parseOr(1);
        if (parser.peek().kind() != TokenKind.EOF) {
            throw new ParseException(
                    ErrorCode.SYNTAX_ERROR,
                    "Trecho inesperado na posição " + parser.peek().position());
        }
        return new ParsedFormula(root, Set.copyOf(parser.refs), Set.copyOf(parser.columnRefs));
    }

    private FormulaNode parseOr(int depth) throws ParseException {
        checkDepth(depth);
        FormulaNode left = parseAnd(depth);
        while (peek().kind() == TokenKind.OR) {
            advance();
            FormulaNode right = parseAnd(depth + 1);
            left = countNode(new BinaryNode(BinaryOp.OR, left, right));
        }
        return left;
    }

    private FormulaNode parseAnd(int depth) throws ParseException {
        checkDepth(depth);
        FormulaNode left = parseNot(depth);
        while (peek().kind() == TokenKind.AND) {
            advance();
            FormulaNode right = parseNot(depth + 1);
            left = countNode(new BinaryNode(BinaryOp.AND, left, right));
        }
        return left;
    }

    private FormulaNode parseNot(int depth) throws ParseException {
        checkDepth(depth);
        if (peek().kind() == TokenKind.NOT && peekNext().kind() != TokenKind.LPAREN) {
            advance();
            FormulaNode operand = parseNot(depth + 1);
            return countNode(new UnaryNode(UnaryOp.NOT, operand));
        }
        return parseComparison(depth);
    }

    private FormulaNode parseComparison(int depth) throws ParseException {
        checkDepth(depth);
        FormulaNode left = parseAdditive(depth);
        BinaryOp op = comparisonOp(peek().kind());
        if (op != null) {
            advance();
            FormulaNode right = parseAdditive(depth + 1);
            if (comparisonOp(peek().kind()) != null) {
                throw new ParseException(ErrorCode.SYNTAX_ERROR, "Comparações encadeadas não são suportadas");
            }
            return countNode(new BinaryNode(op, left, right));
        }
        return left;
    }

    private FormulaNode parseAdditive(int depth) throws ParseException {
        checkDepth(depth);
        FormulaNode left = parseMultiplicative(depth);
        while (peek().kind() == TokenKind.PLUS || peek().kind() == TokenKind.MINUS) {
            BinaryOp op = advance().kind() == TokenKind.PLUS ? BinaryOp.ADD : BinaryOp.SUB;
            FormulaNode right = parseMultiplicative(depth + 1);
            left = countNode(new BinaryNode(op, left, right));
        }
        return left;
    }

    private FormulaNode parseMultiplicative(int depth) throws ParseException {
        checkDepth(depth);
        FormulaNode left = parseUnary(depth);
        while (peek().kind() == TokenKind.STAR || peek().kind() == TokenKind.SLASH) {
            BinaryOp op = advance().kind() == TokenKind.STAR ? BinaryOp.MUL : BinaryOp.DIV;
            FormulaNode right = parseUnary(depth + 1);
            left = countNode(new BinaryNode(op, left, right));
        }
        return left;
    }

    private FormulaNode parseUnary(int depth) throws ParseException {
        checkDepth(depth);
        if (peek().kind() == TokenKind.PLUS) {
            advance();
            return countNode(new UnaryNode(UnaryOp.PLUS, parseUnary(depth + 1)));
        }
        if (peek().kind() == TokenKind.MINUS) {
            advance();
            return countNode(new UnaryNode(UnaryOp.MINUS, parseUnary(depth + 1)));
        }
        return parsePower(depth);
    }

    private FormulaNode parsePower(int depth) throws ParseException {
        checkDepth(depth);
        FormulaNode base = parsePrimary(depth);
        if (peek().kind() == TokenKind.CARET) {
            advance();
            FormulaNode exponent = parseUnary(depth + 1);
            return countNode(new BinaryNode(BinaryOp.POW, base, exponent));
        }
        return base;
    }

    private FormulaNode parsePrimary(int depth) throws ParseException {
        checkDepth(depth);
        Token token = peek();
        return switch (token.kind()) {
            case NUMBER -> {
                advance();
                try {
                    yield countNode(new NumberLiteral(new BigDecimal(token.text())));
                } catch (NumberFormatException ex) {
                    throw new ParseException(ErrorCode.SYNTAX_ERROR, "Número inválido na posição " + token.position());
                }
            }
            case STRING -> {
                advance();
                yield countNode(new StringLiteral(token.text()));
            }
            case BOOLEAN -> {
                advance();
                yield countNode(new BoolLiteral("true".equals(token.text())));
            }
            case QUALIFIED_IDENT -> {
                advance();
                int dot = token.text().indexOf('.');
                String table = token.text().substring(0, dot);
                String col = token.text().substring(dot + 1);
                columnRefs.add(token.text());
                yield countNode(new ColumnRefNode(table, col));
            }
            case IDENT, AND, OR, NOT -> {
                if (peekNext().kind() == TokenKind.LPAREN) {
                    yield parseCall(depth);
                }
                if (token.kind() != TokenKind.IDENT) {
                    throw new ParseException(
                            ErrorCode.SYNTAX_ERROR, "Operador inesperado na posição " + token.position());
                }
                advance();
                refs.add(token.text());
                yield countNode(new RefNode(token.text()));
            }
            case LPAREN -> {
                advance();
                FormulaNode inner = parseOr(depth + 1);
                if (peek().kind() != TokenKind.RPAREN) {
                    throw new ParseException(
                            ErrorCode.SYNTAX_ERROR, "Parêntese ')' esperado na posição " + peek().position());
                }
                advance();
                yield inner;
            }
            default -> throw new ParseException(
                    ErrorCode.SYNTAX_ERROR, "Expressão inesperada na posição " + token.position());
        };
    }

    private FormulaNode parseCall(int depth) throws ParseException {
        Token name = advance();
        advance(); // consume '('
        List<FormulaNode> args = new ArrayList<>();
        if (peek().kind() != TokenKind.RPAREN) {
            args.add(parseOr(depth + 1));
            while (peek().kind() == TokenKind.SEMICOLON) {
                advance();
                args.add(parseOr(depth + 1));
            }
        }
        if (peek().kind() != TokenKind.RPAREN) {
            throw new ParseException(
                    ErrorCode.SYNTAX_ERROR, "Parêntese ')' esperado na posição " + peek().position());
        }
        advance();
        return countNode(new CallNode(name.text(), List.copyOf(args)));
    }

    private static BinaryOp comparisonOp(TokenKind kind) {
        return switch (kind) {
            case EQ -> BinaryOp.EQ;
            case NEQ -> BinaryOp.NEQ;
            case LT -> BinaryOp.LT;
            case LTE -> BinaryOp.LTE;
            case GT -> BinaryOp.GT;
            case GTE -> BinaryOp.GTE;
            default -> null;
        };
    }

    private void checkDepth(int depth) throws ParseException {
        if (depth > BoardLimits.MAX_AST_DEPTH) {
            throw new ParseException(ErrorCode.LIMIT_EXCEEDED, "Fórmula muito aninhada");
        }
    }

    private <T extends FormulaNode> T countNode(T node) throws ParseException {
        nodeCount++;
        if (nodeCount > BoardLimits.MAX_AST_NODES) {
            throw new ParseException(ErrorCode.LIMIT_EXCEEDED, "Fórmula excede o limite de operações");
        }
        return node;
    }

    private Token peek() {
        return tokens.get(pos);
    }

    private Token peekNext() {
        return pos + 1 < tokens.size() ? tokens.get(pos + 1) : tokens.get(tokens.size() - 1);
    }

    private Token advance() {
        Token current = tokens.get(pos);
        if (pos < tokens.size() - 1) {
            pos++;
        }
        return current;
    }
}
