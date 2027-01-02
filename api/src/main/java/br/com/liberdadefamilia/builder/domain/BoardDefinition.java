package br.com.liberdadefamilia.builder.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Typed, versioned ({@code schemaVersion = 1}) definition of a Construtor board: named variables, typed tables,
 * summary blocks, and optional chart configuration (§5.3.1).
 */
public record BoardDefinition(
        int schemaVersion,
        List<VariableDef> variables,
        List<TableDef> tables,
        List<SummaryDef> summaries,
        @Nullable ChartDef chart) {

    public enum ValueType {
        MONEY,
        PERCENT,
        NUMBER,
        TEXT,
        FORMULA
    }

    public enum VariableMode {
        MANUAL,
        FORMULA,
        CONNECTED
    }

    public enum BindingSource {
        INDICATOR_SELIC_TARGET,
        INDICATOR_CDI,
        INDICATOR_IPCA_12M,
        LEDGER_MONTH_INCOME,
        LEDGER_MONTH_EXPENSE,
        LEDGER_ACTIVE_BALANCE,
        PLANNING_RESERVE_BALANCE,
        PLANNING_RESERVE_MONTHLY_COST;

        public boolean isOfficialIndicator() {
            return this == INDICATOR_SELIC_TARGET || this == INDICATOR_CDI || this == INDICATOR_IPCA_12M;
        }
    }

    public enum ChartType {
        BAR,
        LINE,
        PIE
    }

    public record VariableDef(
            String slug,
            String label,
            ValueType type,
            VariableMode mode,
            @Nullable String value,
            @Nullable String formula,
            @Nullable VariableBinding binding) {}

    public record VariableBinding(
            BindingSource source,
            @Nullable String fallbackValue,
            @Nullable BindingSnapshot snapshot) {}

    public record BindingSnapshot(
            @Nullable String value,
            @Nullable LocalDate referenceDate,
            @Nullable String sourceName,
            @Nullable String sourceUrl,
            @Nullable Instant updatedAt,
            boolean stale,
            boolean unavailable) {}

    public record TableDef(String slug, String title, List<ColumnDef> columns, List<RowDef> rows) {}

    public record ColumnDef(
            String slug,
            String label,
            ValueType type,
            @Nullable String formula,
            @Nullable ValueType format) {}

    public record RowDef(String id, Map<String, @Nullable String> cells) {}

    public record SummaryDef(String slug, String label, String formula, ValueType format) {}

    public record ChartDef(
            ChartType type, String title, String tableSlug, String labelColumnSlug, String valueColumnSlug) {}

    public static BoardDefinition empty() {
        return new BoardDefinition(1, List.of(), List.of(), List.of(), null);
    }

    public boolean hasConnectedBindings() {
        if (variables == null) {
            return false;
        }
        return variables.stream().anyMatch(v -> v.mode() == VariableMode.CONNECTED || v.binding() != null);
    }
}
