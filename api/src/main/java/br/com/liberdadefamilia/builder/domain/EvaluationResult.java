package br.com.liberdadefamilia.builder.domain;

import br.com.liberdadefamilia.builder.domain.BoardDefinition.ValueType;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** Evaluated output of a {@link BoardDefinition} in plain decimal text (no scientific notation, §5.6). */
public record EvaluationResult(
        Map<String, EvaluatedCell> variables,
        Map<String, EvaluatedTable> tables,
        Map<String, EvaluatedCell> summaries,
        boolean hasErrors,
        List<String> cycleNodes,
        boolean hasOfficialIndicators) {

    public record EvaluatedTable(Map<String, Map<String, EvaluatedCell>> rows) {}

    public record EvaluatedCell(
            @Nullable String raw,
            @Nullable String formatted,
            ValueType type,
            @Nullable FormulaError error) {}
}
