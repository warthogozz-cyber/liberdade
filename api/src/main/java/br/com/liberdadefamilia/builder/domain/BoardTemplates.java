package br.com.liberdadefamilia.builder.domain;

import br.com.liberdadefamilia.builder.domain.BoardDefinition.ChartDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.ChartType;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.ColumnDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.RowDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.SummaryDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.TableDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.ValueType;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.VariableDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.VariableMode;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The 5 Brazil-first ready-to-use Construtor templates (§5.4). Single source of truth delivered via
 * {@code GET /v1/workspaces/{ws}/builder/templates}.
 */
public final class BoardTemplates {

    public record BoardTemplate(
            String slug,
            String title,
            String description,
            String category,
            boolean educationalNotice,
            BoardDefinition definition) {}

    private static final List<BoardTemplate> ALL = List.of(
            rateioDespesasCasa(),
            viagemEmFamilia(),
            reformaOuObra(),
            festaOuEvento(),
            comparadorComprasFinanciamento());

    private BoardTemplates() {}

    public static List<BoardTemplate> all() {
        return ALL;
    }

    public static Optional<BoardTemplate> find(String slug) {
        if (slug == null) {
            return Optional.empty();
        }
        return ALL.stream().filter(t -> t.slug().equals(slug)).findFirst();
    }

    private static VariableDef manualVar(String slug, String label, ValueType type, String value) {
        return new VariableDef(slug, label, type, VariableMode.MANUAL, value, null, null);
    }

    private static ColumnDef inputCol(String slug, String label, ValueType type) {
        return new ColumnDef(slug, label, type, null, null);
    }

    private static ColumnDef formulaCol(String slug, String label, String formula, ValueType format) {
        return new ColumnDef(slug, label, ValueType.FORMULA, formula, format);
    }

    private static BoardTemplate rateioDespesasCasa() {
        BoardDefinition def = new BoardDefinition(
                1,
                List.of(
                        manualVar("pessoas", "Pessoas na casa", ValueType.NUMBER, "2"),
                        manualVar("renda_pessoa_1", "Renda pessoa 1", ValueType.MONEY, "4500.00"),
                        manualVar("renda_pessoa_2", "Renda pessoa 2", ValueType.MONEY, "3000.00")),
                List.of(new TableDef(
                        "despesas",
                        "Despesas da casa",
                        List.of(
                                inputCol("item", "Item", ValueType.TEXT),
                                inputCol("valor", "Valor", ValueType.MONEY),
                                formulaCol(
                                        "parte_igual",
                                        "Parte igual",
                                        "SE(pessoas > 0; ARRED(valor / pessoas; 2); 0)",
                                        ValueType.MONEY),
                                formulaCol(
                                        "parte_p1",
                                        "Proporcional pessoa 1",
                                        "SE(renda_total > 0; ARRED(valor * (renda_pessoa_1 / renda_total); 2); 0)",
                                        ValueType.MONEY)),
                        List.of(
                                new RowDef("r1", Map.of("item", "Aluguel", "valor", "2200.00")),
                                new RowDef("r2", Map.of("item", "Energia", "valor", "280.00")),
                                new RowDef("r3", Map.of("item", "Internet", "valor", "120.00"))))),
                List.of(
                        new SummaryDef("total_casa", "Total da casa", "SOMA(despesas.valor)", ValueType.MONEY),
                        new SummaryDef(
                                "por_pessoa_igual",
                                "Por pessoa (igual)",
                                "SE(pessoas > 0; ARRED(total_casa / pessoas; 2); 0)",
                                ValueType.MONEY),
                        new SummaryDef(
                                "renda_total", "Renda combinada", "renda_pessoa_1 + renda_pessoa_2", ValueType.MONEY),
                        new SummaryDef(
                                "peso_p1_pct",
                                "Peso pessoa 1 (%)",
                                "SE(renda_total > 0; ARRED((renda_pessoa_1 / renda_total) * 100; 2); 0)",
                                ValueType.PERCENT)),
                new ChartDef(ChartType.BAR, "Despesas por item", "despesas", "item", "valor"));
        return new BoardTemplate(
                "rateio-despesas-casa",
                "Rateio de despesas da casa",
                "Compare a divisão igual e a divisão proporcional à renda nas despesas compartilhadas (valores de exemplo editáveis).",
                "Casa",
                false,
                def);
    }

    private static BoardTemplate viagemEmFamilia() {
        BoardDefinition def = new BoardDefinition(
                1,
                List.of(
                        manualVar("viajantes", "Viajantes", ValueType.NUMBER, "4"),
                        manualVar("diarias", "Diárias", ValueType.NUMBER, "5"),
                        manualVar("reserva_extra_pct", "Margem extra (%)", ValueType.PERCENT, "10.00")),
                List.of(new TableDef(
                        "custos",
                        "Custos da viagem",
                        List.of(
                                inputCol("categoria", "Categoria", ValueType.TEXT),
                                inputCol("quantidade", "Quantidade", ValueType.NUMBER),
                                inputCol("valor_unitario", "Valor unitário", ValueType.MONEY),
                                formulaCol(
                                        "subtotal",
                                        "Subtotal",
                                        "ARRED(quantidade * valor_unitario; 2)",
                                        ValueType.MONEY)),
                        List.of(
                                new RowDef(
                                        "r1",
                                        Map.of(
                                                "categoria",
                                                "Hospedagem",
                                                "quantidade",
                                                "5",
                                                "valor_unitario",
                                                "420.00")),
                                new RowDef(
                                        "r2",
                                        Map.of(
                                                "categoria",
                                                "Alimentação",
                                                "quantidade",
                                                "5",
                                                "valor_unitario",
                                                "240.00")),
                                new RowDef(
                                        "r3",
                                        Map.of(
                                                "categoria",
                                                "Transporte",
                                                "quantidade",
                                                "1",
                                                "valor_unitario",
                                                "700.00"))))),
                List.of(
                        new SummaryDef("subtotal_viagem", "Subtotal", "SOMA(custos.subtotal)", ValueType.MONEY),
                        new SummaryDef(
                                "margem_extra",
                                "Margem extra",
                                "ARRED(subtotal_viagem * (reserva_extra_pct / 100); 2)",
                                ValueType.MONEY),
                        new SummaryDef(
                                "total_viagem", "Total estimado", "subtotal_viagem + margem_extra", ValueType.MONEY),
                        new SummaryDef(
                                "custo_por_pessoa",
                                "Custo por pessoa",
                                "SE(viajantes > 0; ARRED(total_viagem / viajantes; 2); 0)",
                                ValueType.MONEY),
                        new SummaryDef(
                                "custo_por_dia",
                                "Custo por diária",
                                "SE(diarias > 0; ARRED(total_viagem / diarias; 2); 0)",
                                ValueType.MONEY)),
                new ChartDef(ChartType.BAR, "Custos por categoria", "custos", "categoria", "subtotal"));
        return new BoardTemplate(
                "viagem-em-familia",
                "Viagem em família",
                "Organize hospedagem, alimentação e transporte com margem extra e custo por pessoa (valores de exemplo editáveis).",
                "Lazer",
                false,
                def);
    }

    private static BoardTemplate reformaOuObra() {
        BoardDefinition def = new BoardDefinition(
                1,
                List.of(
                        manualVar("margem_imprevistos_pct", "Margem de imprevistos (%)", ValueType.PERCENT, "15.00"),
                        manualVar("orcamento_maximo", "Orçamento máximo", ValueType.MONEY, "20000.00")),
                List.of(new TableDef(
                        "etapas",
                        "Etapas da reforma",
                        List.of(
                                inputCol("descricao", "Etapa", ValueType.TEXT),
                                inputCol("material", "Material", ValueType.MONEY),
                                inputCol("mao_de_obra", "Mão de obra", ValueType.MONEY),
                                formulaCol("subtotal", "Subtotal", "material + mao_de_obra", ValueType.MONEY)),
                        List.of(
                                new RowDef(
                                        "r1",
                                        Map.of(
                                                "descricao",
                                                "Pintura",
                                                "material",
                                                "1800.00",
                                                "mao_de_obra",
                                                "2200.00")),
                                new RowDef(
                                        "r2",
                                        Map.of("descricao", "Piso", "material", "5500.00", "mao_de_obra", "3500.00")),
                                new RowDef(
                                        "r3",
                                        Map.of(
                                                "descricao",
                                                "Elétrica",
                                                "material",
                                                "1200.00",
                                                "mao_de_obra",
                                                "1800.00"))))),
                List.of(
                        new SummaryDef("total_materiais", "Total materiais", "SOMA(etapas.material)", ValueType.MONEY),
                        new SummaryDef(
                                "total_mao_de_obra", "Total mão de obra", "SOMA(etapas.mao_de_obra)", ValueType.MONEY),
                        new SummaryDef("subtotal_obra", "Subtotal da obra", "SOMA(etapas.subtotal)", ValueType.MONEY),
                        new SummaryDef(
                                "imprevistos",
                                "Imprevistos",
                                "ARRED(subtotal_obra * (margem_imprevistos_pct / 100); 2)",
                                ValueType.MONEY),
                        new SummaryDef(
                                "total_com_margem", "Total com margem", "subtotal_obra + imprevistos", ValueType.MONEY),
                        new SummaryDef(
                                "diferenca_orcamento",
                                "Saldo do orçamento",
                                "orcamento_maximo - total_com_margem",
                                ValueType.MONEY)),
                new ChartDef(ChartType.BAR, "Subtotal por etapa", "etapas", "descricao", "subtotal"));
        return new BoardTemplate(
                "reforma-ou-obra",
                "Reforma ou obra",
                "Separe material e mão de obra por etapa com margem para imprevistos e limite de orçamento (valores de exemplo editáveis).",
                "Casa",
                false,
                def);
    }

    private static BoardTemplate festaOuEvento() {
        BoardDefinition def = new BoardDefinition(
                1,
                List.of(
                        manualVar("convidados", "Convidados", ValueType.NUMBER, "40"),
                        manualVar("taxa_servico_pct", "Taxa de serviço (%)", ValueType.PERCENT, "10.00")),
                List.of(new TableDef(
                        "itens",
                        "Itens do evento",
                        List.of(
                                inputCol("item", "Item", ValueType.TEXT),
                                inputCol("quantidade", "Quantidade", ValueType.NUMBER),
                                inputCol("valor_unitario", "Valor unitário", ValueType.MONEY),
                                formulaCol(
                                        "subtotal",
                                        "Subtotal",
                                        "ARRED(quantidade * valor_unitario; 2)",
                                        ValueType.MONEY)),
                        List.of(
                                new RowDef(
                                        "r1", Map.of("item", "Buffet", "quantidade", "40", "valor_unitario", "65.00")),
                                new RowDef(
                                        "r2", Map.of("item", "Bebidas", "quantidade", "40", "valor_unitario", "20.00")),
                                new RowDef(
                                        "r3",
                                        Map.of("item", "Decoração", "quantidade", "1", "valor_unitario", "600.00"))))),
                List.of(
                        new SummaryDef("subtotal_evento", "Subtotal", "SOMA(itens.subtotal)", ValueType.MONEY),
                        new SummaryDef(
                                "taxa_servico",
                                "Taxa de serviço",
                                "ARRED(subtotal_evento * (taxa_servico_pct / 100); 2)",
                                ValueType.MONEY),
                        new SummaryDef(
                                "total_evento", "Total do evento", "subtotal_evento + taxa_servico", ValueType.MONEY),
                        new SummaryDef(
                                "custo_por_convidado",
                                "Custo por convidado",
                                "SE(convidados > 0; ARRED(total_evento / convidados; 2); 0)",
                                ValueType.MONEY)),
                new ChartDef(ChartType.BAR, "Custos por item", "itens", "item", "subtotal"));
        return new BoardTemplate(
                "festa-ou-evento",
                "Festa ou evento",
                "Estime o total do evento com taxa de serviço e o custo médio por convidado (valores de exemplo editáveis).",
                "Eventos",
                false,
                def);
    }

    private static BoardTemplate comparadorComprasFinanciamento() {
        BoardDefinition def = new BoardDefinition(
                1,
                List.of(
                        manualVar("entrada", "Entrada", ValueType.MONEY, "5000.00"),
                        manualVar("taxa_mensal_pct", "Taxa mensal (%)", ValueType.PERCENT, "1.50"),
                        manualVar("parcelas", "Parcelas", ValueType.NUMBER, "24")),
                List.of(new TableDef(
                        "opcoes",
                        "Opções comparadas",
                        List.of(
                                inputCol("opcao", "Opção", ValueType.TEXT),
                                inputCol("preco_base", "Preço base", ValueType.MONEY),
                                inputCol("desconto_avista_pct", "Desconto à vista (%)", ValueType.PERCENT),
                                formulaCol(
                                        "valor_avista",
                                        "Valor à vista",
                                        "ARRED(preco_base * (1 - desconto_avista_pct / 100); 2)",
                                        ValueType.MONEY),
                                formulaCol(
                                        "valor_financiado",
                                        "Valor financiado",
                                        "SE(preco_base > entrada; preco_base - entrada; 0)",
                                        ValueType.MONEY),
                                formulaCol(
                                        "parcela_estimada",
                                        "Parcela estimada",
                                        "SE(parcelas > 0; SE(taxa_mensal_pct > 0; ARRED(valor_financiado * ((taxa_mensal_pct / 100) / (1 - (1 + taxa_mensal_pct / 100) ^ (-parcelas))); 2); ARRED(valor_financiado / parcelas; 2)); 0)",
                                        ValueType.MONEY),
                                formulaCol(
                                        "total_financiado",
                                        "Total a prazo",
                                        "ARRED(entrada + parcela_estimada * parcelas; 2)",
                                        ValueType.MONEY),
                                formulaCol(
                                        "diferenca_juros",
                                        "Diferença total",
                                        "total_financiado - valor_avista",
                                        ValueType.MONEY)),
                        List.of(
                                new RowDef(
                                        "r1",
                                        Map.of(
                                                "opcao",
                                                "Opção A",
                                                "preco_base",
                                                "20000.00",
                                                "desconto_avista_pct",
                                                "10.00")),
                                new RowDef(
                                        "r2",
                                        Map.of(
                                                "opcao",
                                                "Opção B",
                                                "preco_base",
                                                "19000.00",
                                                "desconto_avista_pct",
                                                "5.00"))))),
                List.of(
                        new SummaryDef("menor_avista", "Menor à vista", "MIN(opcoes.valor_avista)", ValueType.MONEY),
                        new SummaryDef(
                                "menor_total_prazo",
                                "Menor total a prazo",
                                "MIN(opcoes.total_financiado)",
                                ValueType.MONEY),
                        new SummaryDef(
                                "maior_diferenca", "Maior diferença", "MAX(opcoes.diferenca_juros)", ValueType.MONEY)),
                new ChartDef(ChartType.BAR, "Total a prazo por opção", "opcoes", "opcao", "total_financiado"));
        return new BoardTemplate(
                "comparador-compras-financiamento",
                "Comparador de compras / financiamento",
                "Simulação educativa com taxa constante (não inclui IOF, seguros ou tarifas do CET real; valores de exemplo editáveis).",
                "Compras",
                true,
                def);
    }
}
