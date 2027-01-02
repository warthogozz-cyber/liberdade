package br.com.liberdadefamilia.builder.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.util.List;
import org.junit.jupiter.api.Test;

class BoardTemplatesTest {

    @Test
    void allFiveTemplatesAreValidAndEvaluateCleanly() {
        List<BoardTemplates.BoardTemplate> all = BoardTemplates.all();
        assertThat(all).hasSize(5);
        assertThat(all)
                .extracting(BoardTemplates.BoardTemplate::slug)
                .containsExactly(
                        "rateio-despesas-casa",
                        "viagem-em-familia",
                        "reforma-ou-obra",
                        "festa-ou-evento",
                        "comparador-compras-financiamento");
        assertThat(all).extracting(BoardTemplates.BoardTemplate::slug).allMatch(s -> s.matches("^[a-z0-9-]{1,64}$"));

        for (BoardTemplates.BoardTemplate t : all) {
            assertThatCode(() -> BoardValidator.validate(t.definition()))
                    .as("validate %s", t.slug())
                    .doesNotThrowAnyException();
            EvaluationResult eval = BoardEvaluator.evaluate(t.definition());
            assertThat(eval.hasErrors()).as("eval %s", t.slug()).isFalse();
            assertThat(eval.cycleNodes()).isEmpty();
        }
    }

    @Test
    void templateNumericOutputsMatchExpectedValues() {
        EvaluationResult rateio = BoardEvaluator.evaluate(
                BoardTemplates.find("rateio-despesas-casa").orElseThrow().definition());
        assertThat(rateio.summaries().get("total_casa").formatted()).isEqualTo("2600.00");
        assertThat(rateio.summaries().get("por_pessoa_igual").formatted()).isEqualTo("1300.00");
        assertThat(rateio.summaries().get("peso_p1_pct").formatted()).isEqualTo("60.00");
        assertThat(rateio.tables()
                        .get("despesas")
                        .rows()
                        .get("r1")
                        .get("parte_p1")
                        .formatted())
                .isEqualTo("1320.00");

        EvaluationResult viagem = BoardEvaluator.evaluate(
                BoardTemplates.find("viagem-em-familia").orElseThrow().definition());
        assertThat(viagem.summaries().get("total_viagem").formatted()).isEqualTo("4400.00");
        assertThat(viagem.summaries().get("custo_por_pessoa").formatted()).isEqualTo("1100.00");

        EvaluationResult reforma = BoardEvaluator.evaluate(
                BoardTemplates.find("reforma-ou-obra").orElseThrow().definition());
        assertThat(reforma.summaries().get("total_com_margem").formatted()).isEqualTo("18400.00");
        assertThat(reforma.summaries().get("diferenca_orcamento").formatted()).isEqualTo("1600.00");

        EvaluationResult festa = BoardEvaluator.evaluate(
                BoardTemplates.find("festa-ou-evento").orElseThrow().definition());
        assertThat(festa.summaries().get("total_evento").formatted()).isEqualTo("4400.00");
        assertThat(festa.summaries().get("custo_por_convidado").formatted()).isEqualTo("110.00");

        BoardTemplates.BoardTemplate compTemplate =
                BoardTemplates.find("comparador-compras-financiamento").orElseThrow();
        assertThat(compTemplate.educationalNotice()).isTrue();
        EvaluationResult comp = BoardEvaluator.evaluate(compTemplate.definition());
        assertThat(comp.summaries().get("menor_avista").formatted()).isEqualTo("18000.00");
        assertThat(comp.summaries().get("menor_total_prazo").formatted()).isEqualTo("21774.56");
        assertThat(comp.summaries().get("maior_diferenca").formatted()).isEqualTo("4972.64");
        assertThat(BoardTemplates.find("inexistente")).isEmpty();
    }
}
