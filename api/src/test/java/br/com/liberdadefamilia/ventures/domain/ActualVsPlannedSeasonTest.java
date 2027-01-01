package br.com.liberdadefamilia.ventures.domain;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.ledger.VentureMonth;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;

class ActualVsPlannedSeasonTest {

    private static final LocalDate SEASON_START = LocalDate.of(2026, 11, 1);
    private static final LocalDate SEASON_END = LocalDate.of(2026, 12, 24);

    private static VentureFigures christmasSeason() {
        Pricing pricing = new Pricing(new BigDecimal("15.00"), new BigDecimal("3.0"), new BigDecimal("50.0"));
        ProductLine chocotone =
                new ProductLine(new BigDecimal("11.5800"), new BigDecimal("33.00"), 100, new BigDecimal("3.7500"));
        return VentureCalculator.calculate(
                List.of(new CostLine(new BigDecimal("260.00"))),
                List.of(new CostLine(new BigDecimal("120.00"))),
                List.of(chocotone),
                pricing,
                PeriodKind.SEASON);
    }

    private static VentureMonth month(String ym, String income, String expense) {
        return new VentureMonth(YearMonth.parse(ym), new BigDecimal(income), new BigDecimal(expense));
    }

    private static String s(BigDecimal value) {
        return value.toPlainString();
    }

    @Test
    void preSeasonPurchaseEntersAndPostSeasonStaysOut() {
        ActualVsPlannedResult r = ActualVsPlanned.computeSeason(
                christmasSeason(),
                SEASON_START,
                null,
                SEASON_START,
                SEASON_END,
                VentureStatus.ACTIVE,
                List.of(
                        month("2026-10", "0.00", "260.00"),
                        month("2026-11", "660.00", "0.00"),
                        month("2026-12", "1320.00", "0.00")),
                null);

        assertThat(r.months())
                .extracting(MonthRow::month)
                .containsExactly(YearMonth.of(2026, 12), YearMonth.of(2026, 11), YearMonth.of(2026, 10));
        assertThat(r.months()).allSatisfy(row -> {
            assertThat(row.plannedIncome()).isNull();
            assertThat(row.plannedCost()).isNull();
            assertThat(row.plannedResult()).isNull();
            assertThat(row.comparison()).isNull();
            assertThat(row.difference()).isNull();
        });
        assertThat(s(r.totals().income())).isEqualTo("1980.00");
        assertThat(s(r.totals().expense())).isEqualTo("260.00");
        assertThat(s(r.totals().result())).isEqualTo("1720.00");
        assertThat(s(r.totals().plannedResult())).isEqualTo("1663.00");
        assertThat(r.totals().comparison()).isEqualTo(Comparison.ABOVE);
        assertThat(s(r.totals().difference())).isEqualTo("57.00");
        assertThat(s(r.real().investment())).isEqualTo("260.00");
        assertThat(r.real().state()).isEqualTo(RealPaybackState.PAID_BACK);
        assertThat(r.real().months()).isNull();
        assertThat(r.real().units()).isNull();
    }

    @Test
    void closedBeforeSeasonEndCutsWindow() {
        ActualVsPlannedResult r = ActualVsPlanned.computeSeason(
                christmasSeason(),
                SEASON_START,
                LocalDate.of(2026, 11, 20),
                SEASON_START,
                SEASON_END,
                VentureStatus.CLOSED,
                List.of(
                        month("2026-10", "0.00", "260.00"),
                        month("2026-11", "330.00", "0.00"),
                        month("2026-12", "999.00", "0.00")),
                null);

        assertThat(r.months())
                .extracting(MonthRow::month)
                .containsExactly(YearMonth.of(2026, 11), YearMonth.of(2026, 10));
        assertThat(s(r.totals().income())).isEqualTo("330.00");
    }

    @Test
    void planningSeasonHasNoPlannedTotal() {
        ActualVsPlannedResult r = ActualVsPlanned.computeSeason(
                christmasSeason(),
                null,
                null,
                SEASON_START,
                SEASON_END,
                VentureStatus.PLANNING,
                List.of(),
                null);

        assertThat(r.totals().plannedIncome()).isNull();
        assertThat(r.totals().plannedCost()).isNull();
        assertThat(r.totals().plannedResult()).isNull();
        assertThat(r.totals().comparison()).isNull();
        assertThat(r.totals().difference()).isNull();
    }

    @Test
    void seasonRealPaybackNotYetShowsMissing() {
        ActualVsPlannedResult r = ActualVsPlanned.computeSeason(
                christmasSeason(),
                SEASON_START,
                null,
                SEASON_START,
                SEASON_END,
                VentureStatus.ACTIVE,
                List.of(month("2026-10", "0.00", "260.00"), month("2026-12", "99.00", "0.00")),
                null);

        assertThat(r.real().state()).isEqualTo(RealPaybackState.NOT_YET);
        assertThat(s(r.real().investment())).isEqualTo("260.00");
        assertThat(s(r.real().missing())).isEqualTo("161.00");
        assertThat(r.real().units()).isNull();
        assertThat(r.real().months()).isNull();
    }

    @Test
    void seasonRealPaybackCarriesUnitWhenGiven() {
        ActualVsPlannedResult r = ActualVsPlanned.computeSeason(
                christmasSeason(),
                SEASON_START,
                null,
                SEASON_START,
                SEASON_END,
                VentureStatus.ACTIVE,
                List.of(month("2026-10", "0.00", "260.00"), month("2026-11", "660.00", "0.00")),
                19);

        assertThat(r.real().state()).isEqualTo(RealPaybackState.PAID_BACK);
        assertThat(r.real().units()).isEqualTo(19);
        assertThat(r.real().months()).isNull();
    }
}
