package br.com.liberdadefamilia.builder.domain;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.builder.domain.EvaluationResult.EvaluatedCell;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** Executes the shared Java <-> TypeScript parity fixture ({@code docs/fixtures/builder-parity.json}). */
class BuilderParityTest {

    private record FixtureFile(int version, List<ParityCase> cases) {}

    private record ExpectedCell(
            @Nullable String formatted, @Nullable String errorCode) {}

    private record ParityCase(
            String id,
            String description,
            BoardDefinition definition,
            @Nullable Map<String, ExpectedCell> expectedVariables,
            @Nullable Map<String, ExpectedCell> expectedSummaries,
            @Nullable Map<String, ExpectedCell> expectedCells,
            @Nullable List<String> expectedCycleNodes) {}

    @Test
    void sharedParityFixturePassesAllCases() throws Exception {
        Path fixturePath = Path.of("../docs/fixtures/builder-parity.json");
        assertThat(fixturePath).exists();
        JsonMapper mapper = JsonMapper.builder().build();
        FixtureFile fixture = mapper.readValue(Files.readString(fixturePath), FixtureFile.class);
        assertThat(fixture.cases()).hasSizeGreaterThanOrEqualTo(40);

        for (ParityCase c : fixture.cases()) {
            EvaluationResult result = BoardEvaluator.evaluate(c.definition());
            if (c.expectedVariables() != null) {
                for (Map.Entry<String, ExpectedCell> entry :
                        c.expectedVariables().entrySet()) {
                    assertCell(
                            c.id() + ".var." + entry.getKey(),
                            result.variables().get(entry.getKey()),
                            entry.getValue());
                }
            }
            if (c.expectedSummaries() != null) {
                for (Map.Entry<String, ExpectedCell> entry :
                        c.expectedSummaries().entrySet()) {
                    assertCell(
                            c.id() + ".sum." + entry.getKey(),
                            result.summaries().get(entry.getKey()),
                            entry.getValue());
                }
            }
            if (c.expectedCells() != null) {
                for (Map.Entry<String, ExpectedCell> entry : c.expectedCells().entrySet()) {
                    String[] parts = entry.getKey().split("\\.");
                    EvaluatedCell actual =
                            result.tables().get(parts[0]).rows().get(parts[1]).get(parts[2]);
                    assertCell(c.id() + ".cell." + entry.getKey(), actual, entry.getValue());
                }
            }
            if (c.expectedCycleNodes() != null) {
                assertThat(result.cycleNodes())
                        .as("%s cycleNodes", c.id())
                        .containsExactlyInAnyOrderElementsOf(c.expectedCycleNodes());
            }
        }
    }

    private static void assertCell(String label, @Nullable EvaluatedCell actual, ExpectedCell expected) {
        assertThat(actual).as(label).isNotNull();
        if (expected.errorCode() != null) {
            assertThat(actual.error())
                    .as("%s expected error %s", label, expected.errorCode())
                    .isNotNull();
            assertThat(actual.error().code().name()).as(label).isEqualTo(expected.errorCode());
        } else {
            assertThat(actual.error()).as("%s unexpected error", label).isNull();
            assertThat(actual.formatted()).as(label).isEqualTo(expected.formatted());
        }
    }
}
