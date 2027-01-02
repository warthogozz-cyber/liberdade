package br.com.liberdadefamilia.builder.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.liberdadefamilia.builder.domain.FormulaError.ErrorCode;
import br.com.liberdadefamilia.builder.domain.FormulaLexer.LexException;
import br.com.liberdadefamilia.builder.domain.FormulaLexer.Token;
import br.com.liberdadefamilia.builder.domain.FormulaLexer.TokenKind;
import java.util.List;
import org.junit.jupiter.api.Test;

class FormulaLexerTest {

    @Test
    void normalizesPtBrCommaDecimalsAndSemicolonArgs() throws Exception {
        List<Token> tokens = FormulaLexer.tokenize("ARRED(12,345 + 0.5; 2)");
        assertThat(tokens)
                .extracting(Token::kind)
                .containsExactly(
                        TokenKind.IDENT,
                        TokenKind.LPAREN,
                        TokenKind.NUMBER,
                        TokenKind.PLUS,
                        TokenKind.NUMBER,
                        TokenKind.SEMICOLON,
                        TokenKind.NUMBER,
                        TokenKind.RPAREN,
                        TokenKind.EOF);
        assertThat(tokens.get(2).text()).isEqualTo("12.345");
        assertThat(tokens.get(4).text()).isEqualTo("0.5");
    }

    @Test
    void parsesTableColumnReferenceAndStringsWithEscapes() throws Exception {
        List<Token> tokens = FormulaLexer.tokenize("SE(despesas.valor <> 0; \"ok \\\"sim\\\"\"; \"não\")");
        assertThat(tokens)
                .extracting(Token::kind)
                .containsExactly(
                        TokenKind.IDENT,
                        TokenKind.LPAREN,
                        TokenKind.QUALIFIED_IDENT,
                        TokenKind.NEQ,
                        TokenKind.NUMBER,
                        TokenKind.SEMICOLON,
                        TokenKind.STRING,
                        TokenKind.SEMICOLON,
                        TokenKind.STRING,
                        TokenKind.RPAREN,
                        TokenKind.EOF);
        assertThat(tokens.get(2).text()).isEqualTo("despesas.valor");
        assertThat(tokens.get(6).text()).isEqualTo("ok \"sim\"");
    }

    @Test
    void rejectsOverMaxLengthAndUnterminatedString() {
        assertThatThrownBy(() -> FormulaLexer.tokenize("1".repeat(BoardLimits.MAX_FORMULA_LENGTH + 1)))
                .isInstanceOf(LexException.class)
                .extracting(e -> ((LexException) e).error().code())
                .isEqualTo(ErrorCode.LIMIT_EXCEEDED);
        assertThatThrownBy(() -> FormulaLexer.tokenize("\"unterminated"))
                .isInstanceOf(LexException.class)
                .extracting(e -> ((LexException) e).error().code())
                .isEqualTo(ErrorCode.SYNTAX_ERROR);
        assertThatThrownBy(() -> FormulaLexer.tokenize("1.234,56"))
                .isInstanceOf(LexException.class)
                .extracting(e -> ((LexException) e).error().code())
                .isEqualTo(ErrorCode.SYNTAX_ERROR);
        assertThatThrownBy(() -> FormulaLexer.tokenize("a.b.c"))
                .isInstanceOf(LexException.class)
                .extracting(e -> ((LexException) e).error().code())
                .isEqualTo(ErrorCode.SYNTAX_ERROR);
        assertThatThrownBy(() -> FormulaLexer.tokenize(null)).isInstanceOf(LexException.class);
        assertThatThrownBy(() -> FormulaLexer.tokenize("12.")).isInstanceOf(LexException.class);
        assertThatThrownBy(() -> FormulaLexer.tokenize("12abc")).isInstanceOf(LexException.class);
        assertThatThrownBy(() -> FormulaLexer.tokenize("\"abc\\")).isInstanceOf(LexException.class);
        assertThatThrownBy(() -> FormulaLexer.tokenize("\"\\n\"")).isInstanceOf(LexException.class);
        assertThatThrownBy(() -> FormulaLexer.tokenize("\"" + "a".repeat(121) + "\""))
                .isInstanceOf(LexException.class)
                .extracting(e -> ((LexException) e).error().code())
                .isEqualTo(ErrorCode.LIMIT_EXCEEDED);
        assertThatThrownBy(() -> FormulaLexer.tokenize("a.")).isInstanceOf(LexException.class);
        assertThatThrownBy(() -> FormulaLexer.tokenize("!1")).isInstanceOf(LexException.class);
        assertThatThrownBy(() -> FormulaLexer.tokenize("@")).isInstanceOf(LexException.class);
    }

    @Test
    void tokenizesAllComparisonAndArithmeticOperators() throws Exception {
        List<Token> tokens = FormulaLexer.tokenize("1 + 2 - 3 * 4 / 5 ^ 6 < 7 <= 8 > 9 >= 10 = 11 != 12");
        assertThat(tokens)
                .extracting(Token::kind)
                .contains(
                        TokenKind.PLUS,
                        TokenKind.MINUS,
                        TokenKind.STAR,
                        TokenKind.SLASH,
                        TokenKind.CARET,
                        TokenKind.LT,
                        TokenKind.LTE,
                        TokenKind.GT,
                        TokenKind.GTE,
                        TokenKind.EQ,
                        TokenKind.NEQ);
    }
}
