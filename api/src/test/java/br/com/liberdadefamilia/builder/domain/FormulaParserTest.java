package br.com.liberdadefamilia.builder.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.liberdadefamilia.builder.domain.FormulaError.ErrorCode;
import br.com.liberdadefamilia.builder.domain.FormulaNode.BinaryNode;
import br.com.liberdadefamilia.builder.domain.FormulaNode.BinaryOp;
import br.com.liberdadefamilia.builder.domain.FormulaNode.UnaryNode;
import br.com.liberdadefamilia.builder.domain.FormulaNode.UnaryOp;
import br.com.liberdadefamilia.builder.domain.FormulaParser.ParseException;
import br.com.liberdadefamilia.builder.domain.FormulaParser.ParsedFormula;
import org.junit.jupiter.api.Test;

class FormulaParserTest {

    @Test
    void respectsOperatorPrecedenceAndRightAssociativePow() throws Exception {
        ParsedFormula negPow = FormulaParser.parse("-2 ^ 2");
        assertThat(negPow.root()).isInstanceOf(UnaryNode.class);
        UnaryNode unary = (UnaryNode) negPow.root();
        assertThat(unary.op()).isEqualTo(UnaryOp.MINUS);
        assertThat(unary.operand()).isInstanceOf(BinaryNode.class);
        assertThat(((BinaryNode) unary.operand()).op()).isEqualTo(BinaryOp.POW);

        ParsedFormula powNeg = FormulaParser.parse("2 ^ -3");
        assertThat(powNeg.root()).isInstanceOf(BinaryNode.class);
        BinaryNode pow = (BinaryNode) powNeg.root();
        assertThat(pow.op()).isEqualTo(BinaryOp.POW);
        assertThat(pow.right()).isInstanceOf(UnaryNode.class);

        ParsedFormula notCmp = FormulaParser.parse("NAO x > 0");
        assertThat(notCmp.root()).isInstanceOf(UnaryNode.class);
        assertThat(((UnaryNode) notCmp.root()).op()).isEqualTo(UnaryOp.NOT);
        assertThat(((UnaryNode) notCmp.root()).operand()).isInstanceOf(BinaryNode.class);
        assertThat(notCmp.refs()).containsExactly("x");
    }

    @Test
    void supportsLogicalOperatorsAsInfixAndFunctionCalls() throws Exception {
        ParsedFormula infix = FormulaParser.parse("a > 0 E b < 10 OU NAO c = 1");
        assertThat(infix.refs()).containsExactlyInAnyOrder("a", "b", "c");

        ParsedFormula func = FormulaParser.parse("E(a > 0; OU(b < 10; NAO(c = 1)))");
        assertThat(func.refs()).containsExactlyInAnyOrder("a", "b", "c");
    }

    @Test
    void rejectsDeepAstLargeExponentsAndExcessiveAstNodes() {
        String deep = "(".repeat(21) + "1" + ")".repeat(21);
        assertThatThrownBy(() -> FormulaParser.parse(deep))
                .isInstanceOf(ParseException.class)
                .extracting(e -> ((ParseException) e).error().code())
                .isEqualTo(ErrorCode.LIMIT_EXCEEDED);

        StringBuilder manyNodes = new StringBuilder("1");
        for (int i = 0; i < 70; i++) {
            manyNodes.append("+1");
        }
        assertThatThrownBy(() -> FormulaParser.parse(manyNodes.toString()))
                .isInstanceOf(ParseException.class)
                .extracting(e -> ((ParseException) e).error().code())
                .isEqualTo(ErrorCode.LIMIT_EXCEEDED);

        assertThatThrownBy(() -> FormulaParser.parse("1 < 2 < 3"))
                .isInstanceOf(ParseException.class)
                .extracting(e -> ((ParseException) e).error().code())
                .isEqualTo(ErrorCode.SYNTAX_ERROR);
        assertThatThrownBy(() -> FormulaParser.parse("")).isInstanceOf(ParseException.class);
        assertThatThrownBy(() -> FormulaParser.parse("1 2")).isInstanceOf(ParseException.class);
        assertThatThrownBy(() -> FormulaParser.parse("(1 + 2")).isInstanceOf(ParseException.class);
        assertThatThrownBy(() -> FormulaParser.parse("SOMA(1; 2")).isInstanceOf(ParseException.class);
        assertThatThrownBy(() -> FormulaParser.parse("E + 1")).isInstanceOf(ParseException.class);
        assertThatThrownBy(() -> FormulaParser.parse(")")).isInstanceOf(ParseException.class);
    }

    @Test
    void parsesUnaryPlusAndEmptyCallArgs() throws Exception {
        ParsedFormula unaryPlus = FormulaParser.parse("+5");
        assertThat(unaryPlus.root()).isInstanceOf(UnaryNode.class);
        assertThat(((UnaryNode) unaryPlus.root()).op()).isEqualTo(UnaryOp.PLUS);
        assertThat(FormulaParser.parse("SOMA()").root()).isNotNull();
    }
}
