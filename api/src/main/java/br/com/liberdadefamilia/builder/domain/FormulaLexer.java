package br.com.liberdadefamilia.builder.domain;

import br.com.liberdadefamilia.builder.domain.FormulaError.ErrorCode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Lexer for Construtor formulas: accepts PT-BR comma or dot decimals, semicolon argument separators, and strings. */
public final class FormulaLexer {

    public enum TokenKind {
        NUMBER,
        STRING,
        BOOLEAN,
        IDENT,
        QUALIFIED_IDENT,
        PLUS,
        MINUS,
        STAR,
        SLASH,
        CARET,
        LPAREN,
        RPAREN,
        SEMICOLON,
        EQ,
        NEQ,
        LT,
        LTE,
        GT,
        GTE,
        AND,
        OR,
        NOT,
        EOF
    }

    public record Token(TokenKind kind, String text, int position) {}

    public static final class LexException extends Exception {
        private final FormulaError error;

        public LexException(ErrorCode code, String detail) {
            super(detail);
            this.error = new FormulaError(code, detail);
        }

        public FormulaError error() {
            return error;
        }
    }

    private FormulaLexer() {}

    public static List<Token> tokenize(String source) throws LexException {
        if (source == null) {
            throw new LexException(ErrorCode.SYNTAX_ERROR, "Fórmula vazia");
        }
        if (source.length() > BoardLimits.MAX_FORMULA_LENGTH) {
            throw new LexException(ErrorCode.LIMIT_EXCEEDED, "Fórmula excede o limite de caracteres");
        }
        List<Token> tokens = new ArrayList<>();
        int i = 0;
        int len = source.length();
        while (i < len) {
            char c = source.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
                continue;
            }
            int start = i;
            if (c >= '0' && c <= '9') {
                StringBuilder num = new StringBuilder();
                boolean seenSep = false;
                while (i < len) {
                    char ch = source.charAt(i);
                    if (ch >= '0' && ch <= '9') {
                        num.append(ch);
                        i++;
                    } else if ((ch == '.' || ch == ',') && !seenSep) {
                        if (i + 1 >= len || !isDigit(source.charAt(i + 1))) {
                            throw new LexException(ErrorCode.SYNTAX_ERROR, "Número malformado na posição " + i);
                        }
                        seenSep = true;
                        num.append('.');
                        i++;
                    } else if (ch == '.' || ch == ',') {
                        throw new LexException(
                                ErrorCode.SYNTAX_ERROR, "Separador decimal repetido na posição " + i);
                    } else {
                        break;
                    }
                }
                if (i < len && isIdentStart(source.charAt(i))) {
                    throw new LexException(ErrorCode.SYNTAX_ERROR, "Número inválido na posição " + start);
                }
                tokens.add(new Token(TokenKind.NUMBER, num.toString(), start));
                continue;
            }
            if (c == '"') {
                i++;
                StringBuilder sb = new StringBuilder();
                boolean closed = false;
                while (i < len) {
                    char ch = source.charAt(i);
                    if (ch == '\\') {
                        if (i + 1 >= len) {
                            throw new LexException(ErrorCode.SYNTAX_ERROR, "Texto sem fechamento");
                        }
                        char next = source.charAt(i + 1);
                        if (next == '"' || next == '\\') {
                            sb.append(next);
                            i += 2;
                            continue;
                        }
                        throw new LexException(ErrorCode.SYNTAX_ERROR, "Escape inválido em texto na posição " + i);
                    }
                    if (ch == '"') {
                        i++;
                        closed = true;
                        break;
                    }
                    sb.append(ch);
                    i++;
                }
                if (!closed) {
                    throw new LexException(ErrorCode.SYNTAX_ERROR, "Texto sem aspas de fechamento");
                }
                if (sb.length() > BoardLimits.MAX_TEXT_LENGTH) {
                    throw new LexException(ErrorCode.LIMIT_EXCEEDED, "Texto excede o limite de caracteres");
                }
                tokens.add(new Token(TokenKind.STRING, sb.toString(), start));
                continue;
            }
            if (isIdentStart(c)) {
                while (i < len && isIdentPart(source.charAt(i))) {
                    i++;
                }
                String first = source.substring(start, i);
                if (i < len && source.charAt(i) == '.') {
                    i++;
                    int secondStart = i;
                    if (i >= len || !isIdentStart(source.charAt(i))) {
                        throw new LexException(
                                ErrorCode.SYNTAX_ERROR, "Referência incompleta após '.' na posição " + start);
                    }
                    while (i < len && isIdentPart(source.charAt(i))) {
                        i++;
                    }
                    String second = source.substring(secondStart, i);
                    if (i < len && source.charAt(i) == '.') {
                        throw new LexException(
                                ErrorCode.SYNTAX_ERROR, "Referência com muitos níveis na posição " + i);
                    }
                    tokens.add(new Token(
                            TokenKind.QUALIFIED_IDENT,
                            (first + "." + second).toLowerCase(Locale.ROOT),
                            start));
                    continue;
                }
                String lower = first.toLowerCase(Locale.ROOT);
                switch (lower) {
                    case "e", "and" -> tokens.add(new Token(TokenKind.AND, lower, start));
                    case "ou", "or" -> tokens.add(new Token(TokenKind.OR, lower, start));
                    case "nao", "not" -> tokens.add(new Token(TokenKind.NOT, lower, start));
                    case "verdadeiro", "true" -> tokens.add(new Token(TokenKind.BOOLEAN, "true", start));
                    case "falso", "false" -> tokens.add(new Token(TokenKind.BOOLEAN, "false", start));
                    default -> tokens.add(new Token(TokenKind.IDENT, lower, start));
                }
                continue;
            }
            switch (c) {
                case '+' -> {
                    tokens.add(new Token(TokenKind.PLUS, "+", start));
                    i++;
                }
                case '-' -> {
                    tokens.add(new Token(TokenKind.MINUS, "-", start));
                    i++;
                }
                case '*' -> {
                    tokens.add(new Token(TokenKind.STAR, "*", start));
                    i++;
                }
                case '/' -> {
                    tokens.add(new Token(TokenKind.SLASH, "/", start));
                    i++;
                }
                case '^' -> {
                    tokens.add(new Token(TokenKind.CARET, "^", start));
                    i++;
                }
                case '(' -> {
                    tokens.add(new Token(TokenKind.LPAREN, "(", start));
                    i++;
                }
                case ')' -> {
                    tokens.add(new Token(TokenKind.RPAREN, ")", start));
                    i++;
                }
                case ';' -> {
                    tokens.add(new Token(TokenKind.SEMICOLON, ";", start));
                    i++;
                }
                case '=' -> {
                    tokens.add(new Token(TokenKind.EQ, "=", start));
                    i++;
                }
                case '!' -> {
                    if (i + 1 < len && source.charAt(i + 1) == '=') {
                        tokens.add(new Token(TokenKind.NEQ, "!=", start));
                        i += 2;
                    } else {
                        throw new LexException(ErrorCode.SYNTAX_ERROR, "Caractere inesperado '!' na posição " + start);
                    }
                }
                case '<' -> {
                    if (i + 1 < len && source.charAt(i + 1) == '=') {
                        tokens.add(new Token(TokenKind.LTE, "<=", start));
                        i += 2;
                    } else if (i + 1 < len && source.charAt(i + 1) == '>') {
                        tokens.add(new Token(TokenKind.NEQ, "<>", start));
                        i += 2;
                    } else {
                        tokens.add(new Token(TokenKind.LT, "<", start));
                        i++;
                    }
                }
                case '>' -> {
                    if (i + 1 < len && source.charAt(i + 1) == '=') {
                        tokens.add(new Token(TokenKind.GTE, ">=", start));
                        i += 2;
                    } else {
                        tokens.add(new Token(TokenKind.GT, ">", start));
                        i++;
                    }
                }
                default -> throw new LexException(
                        ErrorCode.SYNTAX_ERROR, "Caractere não reconhecido na posição " + start);
            }
        }
        tokens.add(new Token(TokenKind.EOF, "", len));
        return tokens;
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private static boolean isIdentStart(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_';
    }

    private static boolean isIdentPart(char c) {
        return isIdentStart(c) || isDigit(c);
    }
}
