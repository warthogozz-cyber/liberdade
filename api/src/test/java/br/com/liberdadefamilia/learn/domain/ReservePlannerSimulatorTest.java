package br.com.liberdadefamilia.learn.domain;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.learn.domain.SimulationModels.ReservePlannerInput;
import br.com.liberdadefamilia.learn.domain.SimulationModels.ReservePlannerResult;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class ReservePlannerSimulatorTest {

    @Test
    void alreadyReachedReturnsZeroMonths() {
        ReservePlannerResult result = ReservePlannerSimulator.simulate(new ReservePlannerInput(
                new BigDecimal("3000.00"), 6, new BigDecimal("20000.00"), BigDecimal.ZERO, new BigDecimal("5.00")));

        assertThat(result.alreadyReached()).isTrue();
        assertThat(result.targetAmount()).isEqualByComparingTo("18000.00");
        assertThat(result.remainingGap()).isEqualByComparingTo("0.00");
        assertThat(result.monthsWithoutReturn()).isEqualTo(0);
        assertThat(result.monthsWithRealReturn()).isEqualTo(0);
        assertThat(result.noDeposit()).isFalse();
        assertThat(result.exceedsHorizon()).isFalse();
        assertThat(result.realReturnExceedsHorizon()).isFalse();
        assertThat(result.currentMonthsCovered()).isEqualTo(new BigDecimal("6.6"));
    }

    @Test
    void zeroDepositReturnsNullWithoutReturnButCanConvergeWithRealReturn() {
        ReservePlannerResult result = ReservePlannerSimulator.simulate(new ReservePlannerInput(
                new BigDecimal("3000.00"), 6, new BigDecimal("10000.00"), BigDecimal.ZERO, new BigDecimal("10.00")));

        assertThat(result.alreadyReached()).isFalse();
        assertThat(result.noDeposit()).isTrue();
        assertThat(result.monthsWithoutReturn()).isNull();
        assertThat(result.exceedsHorizon()).isFalse();
        assertThat(result.monthsWithRealReturn()).isNotNull().isPositive();
        assertThat(result.realReturnExceedsHorizon()).isFalse();
    }

    @Test
    void exceeds600MonthsFlagsHorizon() {
        ReservePlannerResult result = ReservePlannerSimulator.simulate(new ReservePlannerInput(
                new BigDecimal("10000.00"), 24, BigDecimal.ZERO, new BigDecimal("100.00"), new BigDecimal("-5.00")));

        assertThat(result.monthsWithoutReturn()).isNull();
        assertThat(result.exceedsHorizon()).isTrue();
        assertThat(result.monthsWithRealReturn()).isNull();
        assertThat(result.realReturnExceedsHorizon()).isTrue();
    }

    @Test
    void currentMonthsCoveredFloorsToOneDecimal() {
        ReservePlannerResult a = ReservePlannerSimulator.simulate(new ReservePlannerInput(
                new BigDecimal("3000.00"), 6, new BigDecimal("10000.00"), new BigDecimal("500.00"), null));
        ReservePlannerResult b = ReservePlannerSimulator.simulate(new ReservePlannerInput(
                new BigDecimal("3000.00"), 6, new BigDecimal("19999.00"), new BigDecimal("500.00"), null));

        assertThat(a.currentMonthsCovered()).isEqualTo(new BigDecimal("3.3"));
        assertThat(b.currentMonthsCovered()).isEqualTo(new BigDecimal("6.6"));
        assertThat(a.monthsWithRealReturn()).isNull();
        assertThat(a.realReturnExceedsHorizon()).isFalse();
    }

    @Test
    void positiveAndNegativeRealReturnSensitivity() {
        ReservePlannerResult positive = ReservePlannerSimulator.simulate(new ReservePlannerInput(
                new BigDecimal("3000.00"),
                6,
                new BigDecimal("3000.00"),
                new BigDecimal("500.00"),
                new BigDecimal("6.00")));
        ReservePlannerResult negative = ReservePlannerSimulator.simulate(new ReservePlannerInput(
                new BigDecimal("3000.00"),
                6,
                new BigDecimal("3000.00"),
                new BigDecimal("500.00"),
                new BigDecimal("-5.00")));

        assertThat(positive.monthsWithoutReturn()).isEqualTo(30);
        assertThat(positive.monthsWithRealReturn()).isLessThan(positive.monthsWithoutReturn());
        assertThat(negative.monthsWithRealReturn()).isGreaterThan(positive.monthsWithoutReturn());
    }

    @Test
    void seriesAggregatesYearlyOver36Months() {
        ReservePlannerResult result = ReservePlannerSimulator.simulate(new ReservePlannerInput(
                new BigDecimal("3000.00"), 20, BigDecimal.ZERO, new BigDecimal("1000.00"), null));

        assertThat(result.monthsWithoutReturn()).isEqualTo(60);
        assertThat(result.series()).hasSize(5);
        assertThat(result.series().getFirst().month()).isEqualTo(12);
        assertThat(result.series().getLast().month()).isEqualTo(60);
        assertThat(result.series().getLast().balanceWithoutReturn()).isEqualByComparingTo("60000.00");
    }
}
