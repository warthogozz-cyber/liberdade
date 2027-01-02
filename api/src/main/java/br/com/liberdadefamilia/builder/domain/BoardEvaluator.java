package br.com.liberdadefamilia.builder.domain;

import br.com.liberdadefamilia.builder.domain.BoardDefinition.ColumnDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.RowDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.SummaryDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.TableDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.ValueType;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.VariableBinding;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.VariableDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.VariableMode;
import br.com.liberdadefamilia.builder.domain.EvaluationResult.EvaluatedCell;
import br.com.liberdadefamilia.builder.domain.EvaluationResult.EvaluatedTable;
import br.com.liberdadefamilia.builder.domain.FormulaError.ErrorCode;
import br.com.liberdadefamilia.builder.domain.FormulaParser.ParseException;
import br.com.liberdadefamilia.builder.domain.FormulaParser.ParsedFormula;
import br.com.liberdadefamilia.builder.domain.FormulaValue.BoolValue;
import br.com.liberdadefamilia.builder.domain.FormulaValue.EmptyValue;
import br.com.liberdadefamilia.builder.domain.FormulaValue.ErrorValue;
import br.com.liberdadefamilia.builder.domain.FormulaValue.NumberValue;
import br.com.liberdadefamilia.builder.domain.FormulaValue.TextValue;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Evaluates a full {@link BoardDefinition} in topological DAG order, isolating cycles and producing plain decimal
 * strings for all variables, table cells, and summary blocks (§5.3.3, §5.6).
 */
public final class BoardEvaluator {

    private BoardEvaluator() {}

    public static EvaluationResult evaluate(BoardDefinition definition) {
        return evaluate(definition, FormulaEngine.Budget.standard());
    }

    public static EvaluationResult evaluate(BoardDefinition definition, FormulaEngine.Budget budget) {
        List<VariableDef> variables = definition.variables() == null ? List.of() : definition.variables();
        List<TableDef> tables = definition.tables() == null ? List.of() : definition.tables();
        List<SummaryDef> summaries = definition.summaries() == null ? List.of() : definition.summaries();

        Map<String, VariableDef> varBySlug = new LinkedHashMap<>();
        Map<String, TableDef> tableBySlug = new LinkedHashMap<>();
        Map<String, SummaryDef> summaryBySlug = new LinkedHashMap<>();
        Map<String, ColumnDef> colByKey = new LinkedHashMap<>();

        boolean hasOfficialIndicators = false;
        for (VariableDef v : variables) {
            varBySlug.put(v.slug(), v);
            if (v.mode() == VariableMode.CONNECTED
                    && v.binding() != null
                    && v.binding().source() != null
                    && v.binding().source().isOfficialIndicator()) {
                hasOfficialIndicators = true;
            }
        }
        for (TableDef t : tables) {
            tableBySlug.put(t.slug(), t);
            if (t.columns() != null) {
                for (ColumnDef c : t.columns()) {
                    colByKey.put(t.slug() + "." + c.slug(), c);
                }
            }
        }
        for (SummaryDef s : summaries) {
            summaryBySlug.put(s.slug(), s);
        }

        // Parse formulas and build DAG
        DependencyGraph graph = new DependencyGraph();
        Map<String, ParsedFormula> parsedFormulas = new LinkedHashMap<>();
        Map<String, FormulaError> parseErrors = new LinkedHashMap<>();

        for (VariableDef v : variables) {
            String nodeId = varNode(v.slug());
            graph.addNode(nodeId);
            if (v.mode() == VariableMode.FORMULA) {
                parseIntoGraph(
                        nodeId,
                        v.formula(),
                        null,
                        varBySlug,
                        summaryBySlug,
                        colByKey,
                        graph,
                        parsedFormulas,
                        parseErrors);
            }
        }
        for (TableDef t : tables) {
            if (t.columns() == null) {
                continue;
            }
            for (ColumnDef c : t.columns()) {
                String nodeId = colNode(t.slug(), c.slug());
                graph.addNode(nodeId);
                if (c.type() == ValueType.FORMULA) {
                    parseIntoGraph(
                            nodeId,
                            c.formula(),
                            t,
                            varBySlug,
                            summaryBySlug,
                            colByKey,
                            graph,
                            parsedFormulas,
                            parseErrors);
                }
            }
        }
        for (SummaryDef s : summaries) {
            String nodeId = sumNode(s.slug());
            graph.addNode(nodeId);
            parseIntoGraph(
                    nodeId, s.formula(), null, varBySlug, summaryBySlug, colByKey, graph, parsedFormulas, parseErrors);
        }

        DependencyGraph.Order order = graph.sort();
        Map<String, FormulaValue> globalValues = new LinkedHashMap<>();
        Map<String, List<FormulaValue>> columnRuntimeValues = new LinkedHashMap<>();

        // Pre-mark cycle nodes
        FormulaError cycleError = new FormulaError(ErrorCode.CYCLE, "Dependência circular detectada");
        for (String cycleNode : order.cycleNodes()) {
            if (cycleNode.startsWith("var:")) {
                globalValues.put(cycleNode.substring(4), new ErrorValue(cycleError));
            } else if (cycleNode.startsWith("sum:")) {
                globalValues.put(cycleNode.substring(4), new ErrorValue(cycleError));
            } else if (cycleNode.startsWith("col:")) {
                String key = cycleNode.substring(4);
                int dot = key.indexOf('.');
                TableDef t = tableBySlug.get(key.substring(0, dot));
                int rowCount = t == null || t.rows() == null ? 0 : t.rows().size();
                List<FormulaValue> errs = new ArrayList<>(rowCount);
                for (int i = 0; i < rowCount; i++) {
                    errs.add(new ErrorValue(cycleError));
                }
                columnRuntimeValues.put(key, errs);
            }
        }

        // Evaluate non-cycle nodes in topological order
        for (String nodeId : order.evaluationOrder()) {
            if (nodeId.startsWith("var:")) {
                String slug = nodeId.substring(4);
                VariableDef v = varBySlug.get(slug);
                FormulaValue value = evaluateVariable(
                        v, nodeId, globalValues, columnRuntimeValues, parsedFormulas, parseErrors, budget);
                globalValues.put(slug, value);
            } else if (nodeId.startsWith("col:")) {
                String key = nodeId.substring(4);
                int dot = key.indexOf('.');
                String tableSlug = key.substring(0, dot);
                String colSlug = key.substring(dot + 1);
                TableDef table = tableBySlug.get(tableSlug);
                ColumnDef col = colByKey.get(key);
                List<FormulaValue> colVals = evaluateColumn(
                        table, col, nodeId, globalValues, columnRuntimeValues, parsedFormulas, parseErrors, budget);
                columnRuntimeValues.put(key, colVals);
            } else if (nodeId.startsWith("sum:")) {
                String slug = nodeId.substring(4);
                FormulaValue value = evaluateFormulaNode(
                        nodeId, null, -1, globalValues, columnRuntimeValues, parsedFormulas, parseErrors, budget);
                globalValues.put(slug, value);
            }
        }

        // Assemble output
        boolean hasErrors = !order.cycleNodes().isEmpty();

        Map<String, EvaluatedCell> varCells = new LinkedHashMap<>();
        for (VariableDef v : variables) {
            FormulaValue fv = globalValues.getOrDefault(v.slug(), EmptyValue.INSTANCE);
            EvaluatedCell cell = toEvaluatedCell(fv, v.type());
            if (cell.error() != null) {
                hasErrors = true;
            }
            varCells.put(v.slug(), cell);
        }

        Map<String, EvaluatedTable> tableOutputs = new LinkedHashMap<>();
        for (TableDef t : tables) {
            Map<String, Map<String, EvaluatedCell>> rowsOut = new LinkedHashMap<>();
            List<RowDef> rows = t.rows() == null ? List.of() : t.rows();
            List<ColumnDef> cols = t.columns() == null ? List.of() : t.columns();
            for (int rIdx = 0; rIdx < rows.size(); rIdx++) {
                RowDef row = rows.get(rIdx);
                Map<String, EvaluatedCell> rowCells = new LinkedHashMap<>();
                for (ColumnDef c : cols) {
                    List<FormulaValue> colVals = columnRuntimeValues.get(t.slug() + "." + c.slug());
                    FormulaValue fv =
                            colVals != null && rIdx < colVals.size() ? colVals.get(rIdx) : EmptyValue.INSTANCE;
                    ValueType targetType = c.type() == ValueType.FORMULA ? c.format() : c.type();
                    EvaluatedCell cell = toEvaluatedCell(fv, targetType);
                    if (cell.error() != null) {
                        hasErrors = true;
                    }
                    rowCells.put(c.slug(), cell);
                }
                rowsOut.put(row.id(), rowCells);
            }
            tableOutputs.put(t.slug(), new EvaluatedTable(rowsOut));
        }

        Map<String, EvaluatedCell> summaryCells = new LinkedHashMap<>();
        for (SummaryDef s : summaries) {
            FormulaValue fv = globalValues.getOrDefault(s.slug(), EmptyValue.INSTANCE);
            EvaluatedCell cell = toEvaluatedCell(fv, s.format());
            if (cell.error() != null) {
                hasErrors = true;
            }
            summaryCells.put(s.slug(), cell);
        }

        return new EvaluationResult(
                varCells,
                tableOutputs,
                summaryCells,
                hasErrors,
                List.copyOf(order.cycleNodes()),
                hasOfficialIndicators);
    }

    private static void parseIntoGraph(
            String nodeId,
            @Nullable String formula,
            @Nullable TableDef ownerTable,
            Map<String, VariableDef> varBySlug,
            Map<String, SummaryDef> summaryBySlug,
            Map<String, ColumnDef> colByKey,
            DependencyGraph graph,
            Map<String, ParsedFormula> parsedFormulas,
            Map<String, FormulaError> parseErrors) {
        try {
            ParsedFormula parsed = FormulaParser.parse(formula);
            parsedFormulas.put(nodeId, parsed);
            for (String ref : parsed.refs()) {
                if (ownerTable != null && hasColumn(ownerTable, ref)) {
                    graph.addDependency(nodeId, colNode(ownerTable.slug(), ref));
                } else if (varBySlug.containsKey(ref)) {
                    graph.addDependency(nodeId, varNode(ref));
                } else if (summaryBySlug.containsKey(ref)) {
                    graph.addDependency(nodeId, sumNode(ref));
                }
            }
            for (String colRef : parsed.columnRefs()) {
                if (colByKey.containsKey(colRef)) {
                    int dot = colRef.indexOf('.');
                    graph.addDependency(nodeId, colNode(colRef.substring(0, dot), colRef.substring(dot + 1)));
                }
            }
        } catch (ParseException ex) {
            parseErrors.put(nodeId, ex.error());
        }
    }

    private static FormulaValue evaluateVariable(
            VariableDef v,
            String nodeId,
            Map<String, FormulaValue> globalValues,
            Map<String, List<FormulaValue>> columnRuntimeValues,
            Map<String, ParsedFormula> parsedFormulas,
            Map<String, FormulaError> parseErrors,
            FormulaEngine.Budget budget) {
        return switch (v.mode()) {
            case MANUAL -> parseScalar(v.value(), v.type());
            case FORMULA ->
                evaluateFormulaNode(
                        nodeId, null, -1, globalValues, columnRuntimeValues, parsedFormulas, parseErrors, budget);
            case CONNECTED -> resolveConnected(v);
        };
    }

    private static FormulaValue resolveConnected(VariableDef v) {
        VariableBinding binding = v.binding();
        if (binding == null) {
            return new ErrorValue(new FormulaError(ErrorCode.DISCONNECTED_BINDING, "Variável sem conexão configurada"));
        }
        if (binding.snapshot() != null
                && binding.snapshot().value() != null
                && !binding.snapshot().value().isBlank()) {
            return parseScalar(binding.snapshot().value(), v.type());
        }
        if (binding.fallbackValue() != null && !binding.fallbackValue().isBlank()) {
            return parseScalar(binding.fallbackValue(), v.type());
        }
        return new ErrorValue(new FormulaError(ErrorCode.DISCONNECTED_BINDING, "Valor conectado indisponível"));
    }

    private static List<FormulaValue> evaluateColumn(
            TableDef table,
            ColumnDef col,
            String nodeId,
            Map<String, FormulaValue> globalValues,
            Map<String, List<FormulaValue>> columnRuntimeValues,
            Map<String, ParsedFormula> parsedFormulas,
            Map<String, FormulaError> parseErrors,
            FormulaEngine.Budget budget) {
        List<RowDef> rows = table.rows() == null ? List.of() : table.rows();
        List<FormulaValue> values = new ArrayList<>(rows.size());
        if (col.type() != ValueType.FORMULA) {
            for (RowDef row : rows) {
                String raw = row.cells() == null ? null : row.cells().get(col.slug());
                values.add(parseScalar(raw, col.type()));
            }
            return values;
        }
        for (int rIdx = 0; rIdx < rows.size(); rIdx++) {
            values.add(evaluateFormulaNode(
                    nodeId, table, rIdx, globalValues, columnRuntimeValues, parsedFormulas, parseErrors, budget));
        }
        return values;
    }

    private static FormulaValue evaluateFormulaNode(
            String nodeId,
            @Nullable TableDef ownerTable,
            int rowIndex,
            Map<String, FormulaValue> globalValues,
            Map<String, List<FormulaValue>> columnRuntimeValues,
            Map<String, ParsedFormula> parsedFormulas,
            Map<String, FormulaError> parseErrors,
            FormulaEngine.Budget budget) {
        FormulaError parseErr = parseErrors.get(nodeId);
        if (parseErr != null) {
            return new ErrorValue(parseErr);
        }
        ParsedFormula parsed = parsedFormulas.get(nodeId);
        if (parsed == null) {
            return new ErrorValue(new FormulaError(ErrorCode.SYNTAX_ERROR, "Fórmula ausente"));
        }
        FormulaEngine.EvalContext ctx = new FormulaEngine.EvalContext() {
            @Override
            public @Nullable FormulaValue resolveRef(String slug) {
                if (ownerTable != null && rowIndex >= 0) {
                    List<FormulaValue> sameTableCol = columnRuntimeValues.get(ownerTable.slug() + "." + slug);
                    if (sameTableCol != null && rowIndex < sameTableCol.size()) {
                        return sameTableCol.get(rowIndex);
                    }
                }
                return globalValues.get(slug);
            }

            @Override
            public @Nullable List<FormulaValue> resolveColumn(String tableSlug, String columnSlug) {
                return columnRuntimeValues.get(tableSlug + "." + columnSlug);
            }
        };
        return FormulaEngine.evaluate(parsed.root(), ctx, budget);
    }

    private static FormulaValue parseScalar(@Nullable String raw, ValueType type) {
        if (type == ValueType.TEXT) {
            return new TextValue(raw == null ? "" : raw);
        }
        if (raw == null || raw.isBlank()) {
            return EmptyValue.INSTANCE;
        }
        try {
            BigDecimal bd = new BigDecimal(raw.trim().replace(',', '.'));
            if (bd.abs().compareTo(BoardLimits.MAX_MAGNITUDE) > 0) {
                return new ErrorValue(new FormulaError(ErrorCode.OVERFLOW, "Valor fora do limite permitido"));
            }
            return new NumberValue(bd);
        } catch (NumberFormatException ex) {
            return new ErrorValue(new FormulaError(ErrorCode.TYPE_ERROR, "Valor numérico inválido"));
        }
    }

    private static EvaluatedCell toEvaluatedCell(FormulaValue fv, ValueType targetType) {
        return switch (fv) {
            case NumberValue n ->
                new EvaluatedCell(
                        DecimalMath.toPlainRaw(n.value()),
                        DecimalMath.formatNumber(n.value(), targetType),
                        targetType,
                        null);
            case TextValue t -> new EvaluatedCell(t.value(), t.value(), targetType, null);
            case BoolValue b -> {
                String text = b.value() ? "true" : "false";
                yield new EvaluatedCell(text, text, targetType, null);
            }
            case EmptyValue ignored -> new EvaluatedCell(null, null, targetType, null);
            case ErrorValue err -> new EvaluatedCell(null, null, targetType, err.error());
        };
    }

    private static boolean hasColumn(TableDef table, String colSlug) {
        if (table.columns() == null) {
            return false;
        }
        for (ColumnDef c : table.columns()) {
            if (colSlug.equals(c.slug())) {
                return true;
            }
        }
        return false;
    }

    static String varNode(String slug) {
        return "var:" + slug;
    }

    static String colNode(String tableSlug, String colSlug) {
        return "col:" + tableSlug + "." + colSlug;
    }

    static String sumNode(String slug) {
        return "sum:" + slug;
    }
}
