package br.com.liberdadefamilia.builder.domain;

import br.com.liberdadefamilia.builder.domain.BoardDefinition.ChartDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.ColumnDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.RowDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.SummaryDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.TableDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.ValueType;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.VariableDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.VariableMode;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Validates structure, slug uniqueness, reserved words, limits, manual values, and chart coherence (§5.3.1). */
public final class BoardValidator {

    private static final Pattern SLUG_PATTERN = Pattern.compile("^[a-z][a-z0-9_]{0,49}$");
    private static final Pattern ROW_ID_PATTERN = Pattern.compile("^[a-zA-Z0-9_-]{1,36}$");

    private static final Set<String> RESERVED = Set.of(
            "e",
            "ou",
            "nao",
            "and",
            "or",
            "not",
            "verdadeiro",
            "falso",
            "true",
            "false",
            "soma",
            "sum",
            "media",
            "average",
            "avg",
            "min",
            "max",
            "contar",
            "count",
            "se",
            "if",
            "arred",
            "round",
            "abs",
            "seerro",
            "iferror");

    public static final class ValidationException extends Exception {
        public ValidationException(String message) {
            super(message);
        }
    }

    private BoardValidator() {}

    public static void validate(BoardDefinition definition) throws ValidationException {
        if (definition == null) {
            throw new ValidationException("Definição do quadro obrigatória.");
        }
        if (definition.schemaVersion() != 1) {
            throw new ValidationException("Versão do esquema do quadro inválida.");
        }
        List<VariableDef> variables = definition.variables() == null ? List.of() : definition.variables();
        List<TableDef> tables = definition.tables() == null ? List.of() : definition.tables();
        List<SummaryDef> summaries = definition.summaries() == null ? List.of() : definition.summaries();

        if (variables.size() > BoardLimits.MAX_VARIABLES) {
            throw new ValidationException("O quadro permite no máximo " + BoardLimits.MAX_VARIABLES + " variáveis.");
        }
        if (tables.size() > BoardLimits.MAX_TABLES) {
            throw new ValidationException("O quadro permite no máximo " + BoardLimits.MAX_TABLES + " tabelas.");
        }
        if (summaries.size() > BoardLimits.MAX_SUMMARIES) {
            throw new ValidationException("O quadro permite no máximo " + BoardLimits.MAX_SUMMARIES + " resumos.");
        }

        Set<String> globalSlugs = new HashSet<>();
        for (VariableDef v : variables) {
            if (v == null) {
                throw new ValidationException("Variável inválida.");
            }
            validateSlug(v.slug(), "variável");
            if (!globalSlugs.add(v.slug())) {
                throw new ValidationException("Nome duplicado no quadro: " + v.slug());
            }
            validateLabel(v.label(), "variável");
            if (v.type() == null || v.type() == ValueType.FORMULA) {
                throw new ValidationException("Tipo inválido para a variável " + v.slug());
            }
            if (v.mode() == null) {
                throw new ValidationException("Modo obrigatório para a variável " + v.slug());
            }
            if (v.mode() == VariableMode.MANUAL) {
                if (v.binding() != null) {
                    throw new ValidationException("Variável manual não pode ter conexão: " + v.slug());
                }
                validateScalarValue(v.value(), v.type(), v.slug());
            } else if (v.mode() == VariableMode.FORMULA) {
                if (v.binding() != null) {
                    throw new ValidationException("Variável com fórmula não pode ter conexão: " + v.slug());
                }
                validateFormulaText(v.formula(), v.slug());
            } else if (v.mode() == VariableMode.CONNECTED) {
                if (v.binding() == null || v.binding().source() == null) {
                    throw new ValidationException("Variável conectada exige uma fonte: " + v.slug());
                }
                if (v.binding().fallbackValue() != null) {
                    validateScalarValue(v.binding().fallbackValue(), v.type(), v.slug());
                }
            }
        }

        Map<String, Map<String, ColumnDef>> tablesBySlug = new HashMap<>();
        for (TableDef t : tables) {
            if (t == null) {
                throw new ValidationException("Tabela inválida.");
            }
            validateSlug(t.slug(), "tabela");
            if (!globalSlugs.add(t.slug())) {
                throw new ValidationException("Nome duplicado no quadro: " + t.slug());
            }
            validateLabel(t.title(), "tabela");
            List<ColumnDef> columns = t.columns() == null ? List.of() : t.columns();
            List<RowDef> rows = t.rows() == null ? List.of() : t.rows();
            if (columns.size() > BoardLimits.MAX_COLUMNS_PER_TABLE) {
                throw new ValidationException("A tabela " + t.slug() + " permite no máximo "
                        + BoardLimits.MAX_COLUMNS_PER_TABLE + " colunas.");
            }
            if (rows.size() > BoardLimits.MAX_ROWS_PER_TABLE) {
                throw new ValidationException(
                        "A tabela " + t.slug() + " permite no máximo " + BoardLimits.MAX_ROWS_PER_TABLE + " linhas.");
            }
            Map<String, ColumnDef> colMap = new HashMap<>();
            for (ColumnDef c : columns) {
                if (c == null) {
                    throw new ValidationException("Coluna inválida na tabela " + t.slug());
                }
                validateSlug(c.slug(), "coluna");
                if (colMap.put(c.slug(), c) != null) {
                    throw new ValidationException("Coluna duplicada na tabela " + t.slug() + ": " + c.slug());
                }
                validateLabel(c.label(), "coluna");
                if (c.type() == null) {
                    throw new ValidationException("Tipo obrigatório na coluna " + c.slug());
                }
                if (c.type() == ValueType.FORMULA) {
                    validateFormulaText(c.formula(), t.slug() + "." + c.slug());
                    if (c.format() == null || c.format() == ValueType.FORMULA) {
                        throw new ValidationException("Formato obrigatório na coluna-fórmula " + c.slug());
                    }
                }
            }
            Set<String> rowIds = new HashSet<>();
            for (RowDef r : rows) {
                if (r == null
                        || r.id() == null
                        || !ROW_ID_PATTERN.matcher(r.id()).matches()) {
                    throw new ValidationException("Identificador de linha inválido na tabela " + t.slug());
                }
                if (!rowIds.add(r.id())) {
                    throw new ValidationException("Linha duplicada na tabela " + t.slug() + ": " + r.id());
                }
                if (r.cells() != null) {
                    for (Map.Entry<String, String> entry : r.cells().entrySet()) {
                        ColumnDef col = colMap.get(entry.getKey());
                        if (col == null) {
                            throw new ValidationException("Célula aponta para coluna inexistente: " + entry.getKey());
                        }
                        if (col.type() != ValueType.FORMULA) {
                            validateScalarValue(entry.getValue(), col.type(), t.slug() + "." + col.slug());
                        }
                    }
                }
            }
            tablesBySlug.put(t.slug(), colMap);
        }

        for (SummaryDef s : summaries) {
            if (s == null) {
                throw new ValidationException("Resumo inválido.");
            }
            validateSlug(s.slug(), "resumo");
            if (!globalSlugs.add(s.slug())) {
                throw new ValidationException("Nome duplicado no quadro: " + s.slug());
            }
            validateLabel(s.label(), "resumo");
            validateFormulaText(s.formula(), s.slug());
            if (s.format() == null || s.format() == ValueType.FORMULA) {
                throw new ValidationException("Formato inválido no resumo " + s.slug());
            }
        }

        ChartDef chart = definition.chart();
        if (chart != null) {
            if (chart.type() == null) {
                throw new ValidationException("Tipo do gráfico obrigatório.");
            }
            validateLabel(chart.title(), "gráfico");
            Map<String, ColumnDef> cols = tablesBySlug.get(chart.tableSlug());
            if (cols == null) {
                throw new ValidationException("Gráfico aponta para tabela inexistente: " + chart.tableSlug());
            }
            if (!cols.containsKey(chart.labelColumnSlug())) {
                throw new ValidationException("Coluna de rótulo do gráfico inexistente: " + chart.labelColumnSlug());
            }
            ColumnDef valueCol = cols.get(chart.valueColumnSlug());
            if (valueCol == null) {
                throw new ValidationException("Coluna de valor do gráfico inexistente: " + chart.valueColumnSlug());
            }
            ValueType effectiveType = valueCol.type() == ValueType.FORMULA ? valueCol.format() : valueCol.type();
            if (effectiveType == ValueType.TEXT) {
                throw new ValidationException("A coluna de valor do gráfico precisa ser numérica.");
            }
        }
    }

    private static void validateSlug(String slug, String kind) throws ValidationException {
        if (slug == null || !SLUG_PATTERN.matcher(slug).matches()) {
            throw new ValidationException("Identificador inválido para " + kind + ".");
        }
        if (RESERVED.contains(slug)) {
            throw new ValidationException("Palavra reservada não pode ser usada como identificador: " + slug);
        }
    }

    private static void validateLabel(String label, String kind) throws ValidationException {
        if (label == null || label.isBlank() || label.trim().length() > BoardLimits.MAX_LABEL_LENGTH) {
            throw new ValidationException("Rótulo inválido para " + kind + ".");
        }
    }

    private static void validateFormulaText(String formula, String target) throws ValidationException {
        if (formula == null || formula.isBlank()) {
            throw new ValidationException("Fórmula obrigatória em " + target);
        }
        if (formula.length() > BoardLimits.MAX_FORMULA_LENGTH) {
            throw new ValidationException("Fórmula excede o limite de caracteres em " + target);
        }
    }

    private static void validateScalarValue(String raw, ValueType type, String target) throws ValidationException {
        if (raw == null || raw.isBlank()) {
            return;
        }
        if (type == ValueType.TEXT) {
            if (raw.length() > BoardLimits.MAX_TEXT_LENGTH) {
                throw new ValidationException("Texto excede o limite de caracteres em " + target);
            }
            return;
        }
        try {
            BigDecimal parsed = new BigDecimal(raw.trim().replace(',', '.'));
            if (parsed.abs().compareTo(BoardLimits.MAX_MAGNITUDE) > 0) {
                throw new ValidationException("Valor fora do limite permitido em " + target);
            }
        } catch (NumberFormatException ex) {
            throw new ValidationException("Valor numérico inválido em " + target);
        }
    }
}
