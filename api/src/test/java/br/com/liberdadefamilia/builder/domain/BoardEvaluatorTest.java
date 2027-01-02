package br.com.liberdadefamilia.builder.domain;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.builder.domain.BoardDefinition.BindingSnapshot;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.BindingSource;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.ColumnDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.RowDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.SummaryDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.TableDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.ValueType;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.VariableBinding;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.VariableDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.VariableMode;
import br.com.liberdadefamilia.builder.domain.FormulaError.ErrorCode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BoardEvaluatorTest {

    @Test
    void directAndIndirectCyclesReturnCycleErrorWithoutStackOverflow() {
        BoardDefinition def = new BoardDefinition(
                1,
                List.of(
                        new VariableDef("a", "A", ValueType.NUMBER, VariableMode.FORMULA, null, "b + 1", null),
                        new VariableDef("b", "B", ValueType.NUMBER, VariableMode.FORMULA, null, "c + 1", null),
                        new VariableDef("c", "C", ValueType.NUMBER, VariableMode.FORMULA, null, "a + 1", null),
                        new VariableDef("ok", "Ok", ValueType.NUMBER, VariableMode.MANUAL, "10", null, null)),
                List.of(),
                List.of(),
                null);

        EvaluationResult res = BoardEvaluator.evaluate(def);
        assertThat(res.hasErrors()).isTrue();
        assertThat(res.cycleNodes()).containsExactlyInAnyOrder("var:a", "var:b", "var:c");
        assertThat(res.variables().get("a").error().code()).isEqualTo(ErrorCode.CYCLE);
        assertThat(res.variables().get("b").error().code()).isEqualTo(ErrorCode.CYCLE);
        assertThat(res.variables().get("c").error().code()).isEqualTo(ErrorCode.CYCLE);
        assertThat(res.variables().get("ok").formatted()).isEqualTo("10");
        assertThat(res.variables().get("ok").error()).isNull();
    }

    @Test
    void ifErrorCatchesDivZeroButPropagatesCycleAndLimit() {
        BoardDefinition def = new BoardDefinition(
                1,
                List.of(
                        new VariableDef("a", "A", ValueType.NUMBER, VariableMode.FORMULA, null, "b + 1", null),
                        new VariableDef("b", "B", ValueType.NUMBER, VariableMode.FORMULA, null, "a + 1", null)),
                List.of(),
                List.of(
                        new SummaryDef("safe_div", "Div", "SEERRO(10 / 0; 99)", ValueType.NUMBER),
                        new SummaryDef("try_cycle", "Ciclo", "SEERRO(a; 0)", ValueType.NUMBER)),
                null);

        EvaluationResult res = BoardEvaluator.evaluate(def);
        assertThat(res.summaries().get("safe_div").formatted()).isEqualTo("99");
        assertThat(res.summaries().get("safe_div").error()).isNull();
        assertThat(res.summaries().get("try_cycle").error().code()).isEqualTo(ErrorCode.CYCLE);

        // Tight budget: SEERRO must never swallow LIMIT_EXCEEDED
        BoardDefinition budgetDef = new BoardDefinition(
                1,
                List.of(),
                List.of(),
                List.of(new SummaryDef("s", "S", "SEERRO(1 + 2 + 3 + 4; 0)", ValueType.NUMBER)),
                null);
        EvaluationResult budgetRes = BoardEvaluator.evaluate(budgetDef, new FormulaEngine.Budget(3, 200));
        assertThat(budgetRes.summaries().get("s").error().code()).isEqualTo(ErrorCode.LIMIT_EXCEEDED);
    }

    @Test
    void shortCircuitsIfAndOr() {
        BoardDefinition def = new BoardDefinition(
                1,
                List.of(),
                List.of(),
                List.of(
                        new SummaryDef("s_if", "If", "SE(0 > 0; 1 / 0; 42)", ValueType.NUMBER),
                        new SummaryDef("s_and", "And", "FALSO E (1 / 0 = 1)", ValueType.TEXT),
                        new SummaryDef("s_or", "Or", "VERDADEIRO OU (1 / 0 = 1)", ValueType.TEXT)),
                null);

        EvaluationResult res = BoardEvaluator.evaluate(def);
        assertThat(res.hasErrors()).isFalse();
        assertThat(res.summaries().get("s_if").formatted()).isEqualTo("42");
        assertThat(res.summaries().get("s_and").formatted()).isEqualTo("false");
        assertThat(res.summaries().get("s_or").formatted()).isEqualTo("true");
    }

    @Test
    void evaluatesTableRowFormulasAndAggregates() {
        Map<String, String> row2 = new HashMap<>();
        row2.put("material", "100.00");
        row2.put("mao_de_obra", "");

        BoardDefinition def = new BoardDefinition(
                1,
                List.of(new VariableDef("fator", "Fator", ValueType.NUMBER, VariableMode.MANUAL, "2", null, null)),
                List.of(new TableDef(
                        "etapas",
                        "Etapas",
                        List.of(
                                new ColumnDef("material", "Material", ValueType.MONEY, null, null),
                                new ColumnDef("mao_de_obra", "Mão de obra", ValueType.MONEY, null, null),
                                new ColumnDef(
                                        "subtotal",
                                        "Subtotal",
                                        ValueType.FORMULA,
                                        "(material + mao_de_obra) * fator",
                                        ValueType.MONEY)),
                        List.of(
                                new RowDef("r1", Map.of("material", "50.00", "mao_de_obra", "25.00")),
                                new RowDef("r2", row2)))),
                List.of(
                        new SummaryDef("soma_mo", "Soma MO", "SOMA(etapas.mao_de_obra)", ValueType.MONEY),
                        new SummaryDef("media_mo", "Media MO", "MEDIA(etapas.mao_de_obra)", ValueType.MONEY),
                        new SummaryDef("contar_mo", "Contar MO", "CONTAR(etapas.mao_de_obra)", ValueType.NUMBER),
                        new SummaryDef("total", "Total", "SOMA(etapas.subtotal)", ValueType.MONEY)),
                null);

        EvaluationResult res = BoardEvaluator.evaluate(def);
        assertThat(res.hasErrors()).isFalse();
        assertThat(res.tables().get("etapas").rows().get("r1").get("subtotal").formatted())
                .isEqualTo("150.00");
        assertThat(res.tables().get("etapas").rows().get("r2").get("subtotal").formatted())
                .isEqualTo("200.00");
        assertThat(res.tables()
                        .get("etapas")
                        .rows()
                        .get("r2")
                        .get("mao_de_obra")
                        .formatted())
                .isNull();
        assertThat(res.summaries().get("soma_mo").formatted()).isEqualTo("25.00");
        assertThat(res.summaries().get("media_mo").formatted()).isEqualTo("25.00");
        assertThat(res.summaries().get("contar_mo").formatted()).isEqualTo("1");
        assertThat(res.summaries().get("total").formatted()).isEqualTo("350.00");
    }

    @Test
    void resolvesConnectedSnapshotFallbackAndDisconnectedBinding() {
        BoardDefinition def = new BoardDefinition(
                1,
                List.of(
                        new VariableDef(
                                "selic",
                                "Selic",
                                ValueType.PERCENT,
                                VariableMode.CONNECTED,
                                null,
                                null,
                                new VariableBinding(
                                        BindingSource.INDICATOR_SELIC_TARGET,
                                        "10.00",
                                        new BindingSnapshot("11.25", null, "BCB", null, null, false, false))),
                        new VariableDef(
                                "saldo",
                                "Saldo",
                                ValueType.MONEY,
                                VariableMode.CONNECTED,
                                null,
                                null,
                                new VariableBinding(BindingSource.LEDGER_ACTIVE_BALANCE, "500.00", null)),
                        new VariableDef(
                                "sem_valor",
                                "Sem valor",
                                ValueType.MONEY,
                                VariableMode.CONNECTED,
                                null,
                                null,
                                new VariableBinding(BindingSource.LEDGER_MONTH_INCOME, null, null))),
                List.of(),
                List.of(),
                null);

        EvaluationResult res = BoardEvaluator.evaluate(def);
        assertThat(res.hasOfficialIndicators()).isTrue();
        assertThat(res.variables().get("selic").formatted()).isEqualTo("11.25");
        assertThat(res.variables().get("saldo").formatted()).isEqualTo("500.00");
        assertThat(res.variables().get("sem_valor").error().code()).isEqualTo(ErrorCode.DISCONNECTED_BINDING);
    }

    @Test
    void rejectsExcessiveEvalOps() {
        BoardDefinition def = new BoardDefinition(
                1,
                List.of(),
                List.of(),
                List.of(new SummaryDef("s", "S", "1 + 2 + 3 + 4 + 5 + 6 + 7 + 8", ValueType.NUMBER)),
                null);
        EvaluationResult res = BoardEvaluator.evaluate(def, new FormulaEngine.Budget(4, 200));
        assertThat(res.hasErrors()).isTrue();
        assertThat(res.summaries().get("s").error().code()).isEqualTo(ErrorCode.LIMIT_EXCEEDED);
    }

    @Test
    void coversTypeErrorsArityChecksColumnCyclesAndLogicalEdgeCases() {
        BoardDefinition def = new BoardDefinition(
                1,
                List.of(
                        new VariableDef("txt", "Txt", ValueType.TEXT, VariableMode.MANUAL, "ola", null, null),
                        new VariableDef("bad_num", "Bad", ValueType.NUMBER, VariableMode.MANUAL, "xyz", null, null)),
                List.of(new TableDef(
                        "t",
                        "T",
                        List.of(
                                new ColumnDef("a", "A", ValueType.FORMULA, "b + 1", ValueType.NUMBER),
                                new ColumnDef("b", "B", ValueType.FORMULA, "a + 1", ValueType.NUMBER),
                                new ColumnDef("c", "C", ValueType.NUMBER, null, null)),
                        List.of(new RowDef("r1", Map.of("c", "1"))))),
                List.of(
                        new SummaryDef("u_plus", "U+", "+txt", ValueType.NUMBER),
                        new SummaryDef("u_minus", "U-", "-txt", ValueType.NUMBER),
                        new SummaryDef("u_not", "UN", "NAO 1", ValueType.TEXT),
                        new SummaryDef("bad_and", "And", "1 E VERDADEIRO", ValueType.TEXT),
                        new SummaryDef("bad_or", "Or", "1 OU FALSO", ValueType.TEXT),
                        new SummaryDef("bad_eq", "Eq", "1 = \"1\"", ValueType.TEXT),
                        new SummaryDef("bool_eq", "BEq", "VERDADEIRO = FALSO", ValueType.TEXT),
                        new SummaryDef("bad_ord", "Ord", "\"a\" < \"b\"", ValueType.TEXT),
                        new SummaryDef("bad_if", "If", "SE(1; 2; 3)", ValueType.NUMBER),
                        new SummaryDef("bad_if_arity", "IfA", "SE(VERDADEIRO; 1)", ValueType.NUMBER),
                        new SummaryDef("bad_round", "Rnd", "ARRED(\"a\"; 2)", ValueType.NUMBER),
                        new SummaryDef("bad_round_arity", "RndA", "ARRED(1)", ValueType.NUMBER),
                        new SummaryDef("bad_abs", "Abs", "ABS(\"a\")", ValueType.NUMBER),
                        new SummaryDef("bad_abs_arity", "AbsA", "ABS(1; 2)", ValueType.NUMBER),
                        new SummaryDef("bad_seerro", "SeE", "SEERRO(1)", ValueType.NUMBER),
                        new SummaryDef("bad_e_arity", "EA", "E(VERDADEIRO)", ValueType.TEXT),
                        new SummaryDef("bad_ou_arity", "OA", "OU(FALSO)", ValueType.TEXT),
                        new SummaryDef("bad_nao_arity", "NA", "NAO(VERDADEIRO; FALSO)", ValueType.TEXT),
                        new SummaryDef("unknown_fn", "Unk", "FOO(1)", ValueType.NUMBER),
                        new SummaryDef("bare_col", "Col", "t.c + 1", ValueType.NUMBER),
                        new SummaryDef("missing_col", "MCol", "SOMA(nao_existe.x)", ValueType.NUMBER),
                        new SummaryDef("agg_text", "ATxt", "SOMA(\"abc\")", ValueType.NUMBER)),
                null);

        EvaluationResult res = BoardEvaluator.evaluate(def);
        assertThat(res.hasErrors()).isTrue();
        assertThat(res.variables().get("bad_num").error().code()).isEqualTo(ErrorCode.TYPE_ERROR);
        assertThat(res.tables().get("t").rows().get("r1").get("a").error().code())
                .isEqualTo(ErrorCode.CYCLE);
        assertThat(res.summaries().get("u_plus").error().code()).isEqualTo(ErrorCode.TYPE_ERROR);
        assertThat(res.summaries().get("u_minus").error().code()).isEqualTo(ErrorCode.TYPE_ERROR);
        assertThat(res.summaries().get("u_not").error().code()).isEqualTo(ErrorCode.TYPE_ERROR);
        assertThat(res.summaries().get("bad_and").error().code()).isEqualTo(ErrorCode.TYPE_ERROR);
        assertThat(res.summaries().get("bad_or").error().code()).isEqualTo(ErrorCode.TYPE_ERROR);
        assertThat(res.summaries().get("bad_eq").error().code()).isEqualTo(ErrorCode.TYPE_ERROR);
        assertThat(res.summaries().get("bool_eq").formatted()).isEqualTo("false");
        assertThat(res.summaries().get("bad_ord").error().code()).isEqualTo(ErrorCode.TYPE_ERROR);
        assertThat(res.summaries().get("bad_if").error().code()).isEqualTo(ErrorCode.TYPE_ERROR);
        assertThat(res.summaries().get("bad_if_arity").error().code()).isEqualTo(ErrorCode.SYNTAX_ERROR);
        assertThat(res.summaries().get("bad_round").error().code()).isEqualTo(ErrorCode.TYPE_ERROR);
        assertThat(res.summaries().get("bad_round_arity").error().code()).isEqualTo(ErrorCode.SYNTAX_ERROR);
        assertThat(res.summaries().get("bad_abs").error().code()).isEqualTo(ErrorCode.TYPE_ERROR);
        assertThat(res.summaries().get("bad_abs_arity").error().code()).isEqualTo(ErrorCode.SYNTAX_ERROR);
        assertThat(res.summaries().get("bad_seerro").error().code()).isEqualTo(ErrorCode.SYNTAX_ERROR);
        assertThat(res.summaries().get("bad_e_arity").error().code()).isEqualTo(ErrorCode.SYNTAX_ERROR);
        assertThat(res.summaries().get("bad_ou_arity").error().code()).isEqualTo(ErrorCode.SYNTAX_ERROR);
        assertThat(res.summaries().get("bad_nao_arity").error().code()).isEqualTo(ErrorCode.SYNTAX_ERROR);
        assertThat(res.summaries().get("unknown_fn").error().code()).isEqualTo(ErrorCode.SYNTAX_ERROR);
        assertThat(res.summaries().get("bare_col").error().code()).isEqualTo(ErrorCode.TYPE_ERROR);
        assertThat(res.summaries().get("missing_col").error().code()).isEqualTo(ErrorCode.UNKNOWN_REF);
        assertThat(res.summaries().get("agg_text").error().code()).isEqualTo(ErrorCode.TYPE_ERROR);
    }
}
