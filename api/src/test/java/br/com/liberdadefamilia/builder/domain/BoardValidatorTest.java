package br.com.liberdadefamilia.builder.domain;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.liberdadefamilia.builder.domain.BoardDefinition.ChartDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.ChartType;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.ColumnDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.RowDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.SummaryDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.TableDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.ValueType;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.VariableDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.VariableMode;
import br.com.liberdadefamilia.builder.domain.BoardValidator.ValidationException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BoardValidatorTest {

    @Test
    void acceptsValidEmptyAndComplexBoards() {
        assertThatCode(() -> BoardValidator.validate(BoardDefinition.empty())).doesNotThrowAnyException();
        for (BoardTemplates.BoardTemplate template : BoardTemplates.all()) {
            assertThatCode(() -> BoardValidator.validate(template.definition()))
                    .as("template=%s", template.slug())
                    .doesNotThrowAnyException();
        }
    }

    @Test
    void rejectsDuplicateSlugsReservedWordsAndOverLimits() {
        // Variable and summary slug collision
        BoardDefinition collision = new BoardDefinition(
                1,
                List.of(new VariableDef("total", "Total", ValueType.MONEY, VariableMode.MANUAL, "10", null, null)),
                List.of(),
                List.of(new SummaryDef("total", "Total 2", "10", ValueType.MONEY)),
                null);
        assertThatThrownBy(() -> BoardValidator.validate(collision)).isInstanceOf(ValidationException.class);

        // Reserved word slug
        BoardDefinition reserved = new BoardDefinition(
                1,
                List.of(new VariableDef("se", "Se", ValueType.NUMBER, VariableMode.MANUAL, "1", null, null)),
                List.of(),
                List.of(),
                null);
        assertThatThrownBy(() -> BoardValidator.validate(reserved)).isInstanceOf(ValidationException.class);

        // > 50 variables
        List<VariableDef> tooManyVars = new ArrayList<>();
        for (int i = 0; i < BoardLimits.MAX_VARIABLES + 1; i++) {
            tooManyVars.add(new VariableDef("v" + i, "V" + i, ValueType.NUMBER, VariableMode.MANUAL, "1", null, null));
        }
        assertThatThrownBy(
                        () -> BoardValidator.validate(new BoardDefinition(1, tooManyVars, List.of(), List.of(), null)))
                .isInstanceOf(ValidationException.class);

        // > 5 tables
        List<TableDef> tooManyTables = new ArrayList<>();
        for (int i = 0; i < BoardLimits.MAX_TABLES + 1; i++) {
            tooManyTables.add(new TableDef("t" + i, "T" + i, List.of(), List.of()));
        }
        assertThatThrownBy(() ->
                        BoardValidator.validate(new BoardDefinition(1, List.of(), tooManyTables, List.of(), null)))
                .isInstanceOf(ValidationException.class);

        // > 12 columns
        List<ColumnDef> tooManyCols = new ArrayList<>();
        for (int i = 0; i < BoardLimits.MAX_COLUMNS_PER_TABLE + 1; i++) {
            tooManyCols.add(new ColumnDef("c" + i, "C" + i, ValueType.NUMBER, null, null));
        }
        assertThatThrownBy(() -> BoardValidator.validate(new BoardDefinition(
                        1, List.of(), List.of(new TableDef("t1", "T1", tooManyCols, List.of())), List.of(), null)))
                .isInstanceOf(ValidationException.class);

        // > 100 rows
        List<RowDef> tooManyRows = new ArrayList<>();
        for (int i = 0; i < BoardLimits.MAX_ROWS_PER_TABLE + 1; i++) {
            tooManyRows.add(new RowDef("r" + i, Map.of("c1", "1")));
        }
        assertThatThrownBy(() -> BoardValidator.validate(new BoardDefinition(
                        1,
                        List.of(),
                        List.of(new TableDef(
                                "t1",
                                "T1",
                                List.of(new ColumnDef("c1", "C1", ValueType.NUMBER, null, null)),
                                tooManyRows)),
                        List.of(),
                        null)))
                .isInstanceOf(ValidationException.class);

        // Chart pointing to missing column
        BoardDefinition badChart = new BoardDefinition(
                1,
                List.of(),
                List.of(new TableDef(
                        "t1", "T1", List.of(new ColumnDef("item", "Item", ValueType.TEXT, null, null)), List.of())),
                List.of(),
                new ChartDef(ChartType.BAR, "Graf", "t1", "item", "inexistente"));
        assertThatThrownBy(() -> BoardValidator.validate(badChart)).isInstanceOf(ValidationException.class);
    }

    @Test
    void rejectsInvalidMetadataBindingsCellsAndCharts() {
        assertThatThrownBy(() -> BoardValidator.validate(null)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> BoardValidator.validate(new BoardDefinition(2, List.of(), List.of(), List.of(), null)))
                .isInstanceOf(ValidationException.class);

        // Too many summaries
        List<SummaryDef> tooManySummaries = new ArrayList<>();
        for (int i = 0; i < BoardLimits.MAX_SUMMARIES + 1; i++) {
            tooManySummaries.add(new SummaryDef("s" + i, "S" + i, "1", ValueType.NUMBER));
        }
        assertThatThrownBy(() ->
                        BoardValidator.validate(new BoardDefinition(1, List.of(), List.of(), tooManySummaries, null)))
                .isInstanceOf(ValidationException.class);

        // Invalid variable type/mode/binding/scalar
        assertThatThrownBy(() -> BoardValidator.validate(new BoardDefinition(
                        1,
                        List.of(new VariableDef("v1", "V1", ValueType.FORMULA, VariableMode.MANUAL, "1", null, null)),
                        List.of(),
                        List.of(),
                        null)))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> BoardValidator.validate(new BoardDefinition(
                        1,
                        List.of(new VariableDef("v1", "   ", ValueType.NUMBER, VariableMode.MANUAL, "1", null, null)),
                        List.of(),
                        List.of(),
                        null)))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> BoardValidator.validate(new BoardDefinition(
                        1,
                        List.of(new VariableDef(
                                "v1", "V1", ValueType.NUMBER, VariableMode.MANUAL, "nao_numero", null, null)),
                        List.of(),
                        List.of(),
                        null)))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> BoardValidator.validate(new BoardDefinition(
                        1,
                        List.of(new VariableDef("v1", "V1", ValueType.NUMBER, VariableMode.MANUAL, "1E25", null, null)),
                        List.of(),
                        List.of(),
                        null)))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> BoardValidator.validate(new BoardDefinition(
                        1,
                        List.of(new VariableDef(
                                "v1", "V1", ValueType.TEXT, VariableMode.MANUAL, "a".repeat(121), null, null)),
                        List.of(),
                        List.of(),
                        null)))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> BoardValidator.validate(new BoardDefinition(
                        1,
                        List.of(new VariableDef("v1", "V1", ValueType.NUMBER, VariableMode.FORMULA, null, "", null)),
                        List.of(),
                        List.of(),
                        null)))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> BoardValidator.validate(new BoardDefinition(
                        1,
                        List.of(new VariableDef(
                                "v1", "V1", ValueType.NUMBER, VariableMode.CONNECTED, null, null, null)),
                        List.of(),
                        List.of(),
                        null)))
                .isInstanceOf(ValidationException.class);

        // Duplicate column, bad formula column, bad row, bad cell
        assertThatThrownBy(() -> BoardValidator.validate(new BoardDefinition(
                        1,
                        List.of(),
                        List.of(new TableDef(
                                "t1",
                                "T1",
                                List.of(
                                        new ColumnDef("c1", "C1", ValueType.NUMBER, null, null),
                                        new ColumnDef("c1", "C2", ValueType.NUMBER, null, null)),
                                List.of())),
                        List.of(),
                        null)))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> BoardValidator.validate(new BoardDefinition(
                        1,
                        List.of(),
                        List.of(new TableDef(
                                "t1",
                                "T1",
                                List.of(new ColumnDef("c1", "C1", ValueType.FORMULA, "1", null)),
                                List.of())),
                        List.of(),
                        null)))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> BoardValidator.validate(new BoardDefinition(
                        1,
                        List.of(),
                        List.of(new TableDef(
                                "t1",
                                "T1",
                                List.of(new ColumnDef("c1", "C1", ValueType.NUMBER, null, null)),
                                List.of(new RowDef("r1", Map.of("unknown", "1"))))),
                        List.of(),
                        null)))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> BoardValidator.validate(new BoardDefinition(
                        1,
                        List.of(),
                        List.of(new TableDef(
                                "t1", "T1", List.of(new ColumnDef("c1", "C1", ValueType.TEXT, null, null)), List.of())),
                        List.of(),
                        new ChartDef(ChartType.BAR, "Graf", "t1", "c1", "c1"))))
                .isInstanceOf(ValidationException.class);
    }
}
