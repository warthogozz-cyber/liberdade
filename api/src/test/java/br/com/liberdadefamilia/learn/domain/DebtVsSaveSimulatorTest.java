package br.com.liberdadefamilia.learn.domain;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.learn.domain.SimulationModels.DebtComparison;
import br.com.liberdadefamilia.learn.domain.SimulationModels.DebtVsSaveInput;
import br.com.liberdadefamilia.learn.domain.SimulationModels.DebtVsSaveResult;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class DebtVsSaveSimulatorTest {

    @Test
    void equivalentAnnualRateFor10PercentMonthly() {
        DebtVsSaveResult result = DebtVsSaveSimulator.simulate(new DebtVsSaveInput(
                new BigDecimal("1000.00"),
                new BigDecimal("10.00"),
                new BigDecimal("200.00"),
                new BigDecimal("100.00"),
                new BigDecimal("11.00")));

        assertThat(result.equivalentAnnualDebtPercent()).isEqualByComparingTo("213.84");
    }

    @Test
    void zeroExtraReturnsNoExtraPayment() {
        DebtVsSaveResult result = DebtVsSaveSimulator.simulate(new DebtVsSaveInput(
                new BigDecimal("1000.00"),
                new BigDecimal("5.00"),
                new BigDecimal("200.00"),
                BigDecimal.ZERO,
                new BigDecimal("10.00")));

        assertThat(result.comparison()).isEqualTo(DebtComparison.NO_EXTRA_PAYMENT);
        assertThat(result.payoffFirst().payoffMonths()).isNotNull();
        assertThat(result.payBaseAndSave().payoffMonths())
                .isEqualTo(result.payoffFirst().payoffMonths());
        assertThat(result.netDifference()).isEqualByComparingTo("0.00");
    }

    @Test
    void zeroDebtInterestPaysLinearly() {
        DebtVsSaveResult result = DebtVsSaveSimulator.simulate(new DebtVsSaveInput(
                new BigDecimal("1000.00"),
                BigDecimal.ZERO,
                new BigDecimal("100.00"),
                new BigDecimal("100.00"),
                new BigDecimal("12.00")));

        assertThat(result.equivalentAnnualDebtPercent()).isEqualByComparingTo("0.00");
        assertThat(result.payoffFirst().payoffMonths()).isEqualTo(5);
        assertThat(result.payoffFirst().totalInterestPaid()).isEqualByComparingTo("0.00");
        assertThat(result.payBaseAndSave().payoffMonths()).isEqualTo(10);
        assertThat(result.payBaseAndSave().totalInterestPaid()).isEqualByComparingTo("0.00");
        assertThat(result.comparison()).isEqualTo(DebtComparison.SAVE_HIGHER_NET);
    }

    @Test
    void comparesScenarioAAndBWithSameMonthlyOutlay() {
        DebtVsSaveResult result = DebtVsSaveSimulator.simulate(new DebtVsSaveInput(
                new BigDecimal("5000.00"),
                new BigDecimal("3.00"),
                new BigDecimal("300.00"),
                new BigDecimal("200.00"),
                new BigDecimal("11.00")));

        assertThat(result.comparison()).isEqualTo(DebtComparison.PAYOFF_HIGHER_NET);
        assertThat(result.payoffFirst().payoffMonths())
                .isLessThan(result.payBaseAndSave().payoffMonths());
        assertThat(result.payoffFirst().totalInterestPaid())
                .isLessThan(result.payBaseAndSave().totalInterestPaid());
        assertThat(result.netDifference()).isPositive();
        assertThat(result.horizonMonths()).isEqualTo(result.payBaseAndSave().payoffMonths());
        assertThat(result.series()).isNotEmpty();
    }

    @Test
    void debtThatNeverShrinksStopsWithoutInfiniteLoop() {
        DebtVsSaveResult result = DebtVsSaveSimulator.simulate(new DebtVsSaveInput(
                new BigDecimal("1000.00"),
                new BigDecimal("10.00"),
                new BigDecimal("100.00"),
                BigDecimal.ZERO,
                new BigDecimal("10.00")));

        assertThat(result.payoffFirst().debtGrowsWarning()).isTrue();
        assertThat(result.payoffFirst().payoffExceedsLimit()).isTrue();
        assertThat(result.payoffFirst().payoffMonths()).isNull();
        assertThat(result.horizonMonths()).isEqualTo(60);
    }

    @Test
    void zeroReferenceYieldAccumulatesWithoutInterest() {
        DebtVsSaveResult result = DebtVsSaveSimulator.simulate(new DebtVsSaveInput(
                new BigDecimal("1000.00"),
                new BigDecimal("2.00"),
                new BigDecimal("200.00"),
                new BigDecimal("200.00"),
                BigDecimal.ZERO));

        BigDecimal totalOutlay = new BigDecimal("400.00").multiply(BigDecimal.valueOf(result.horizonMonths()));
        assertThat(result.comparison()).isEqualTo(DebtComparison.PAYOFF_HIGHER_NET);
        assertThat(result.payBaseAndSave().endingSavings())
                .isEqualByComparingTo(totalOutlay
                        .subtract(new BigDecimal("1000.00"))
                        .subtract(result.payBaseAndSave().totalInterestPaid()));
        assertThat(result.payoffFirst().endingSavings())
                .isEqualByComparingTo(totalOutlay
                        .subtract(new BigDecimal("1000.00"))
                        .subtract(result.payoffFirst().totalInterestPaid()));
    }

    @Test
    void exceeds600MonthsUsesCommonHorizon() {
        DebtVsSaveResult result = DebtVsSaveSimulator.simulate(new DebtVsSaveInput(
                new BigDecimal("100000.00"),
                new BigDecimal("0.10"),
                new BigDecimal("150.00"),
                new BigDecimal("100.00"),
                new BigDecimal("10.00")));

        assertThat(result.payBaseAndSave().payoffExceedsLimit()).isTrue();
        assertThat(result.payBaseAndSave().payoffMonths()).isNull();
        assertThat(result.horizonMonths()).isEqualTo(result.payoffFirst().payoffMonths());
    }
}
