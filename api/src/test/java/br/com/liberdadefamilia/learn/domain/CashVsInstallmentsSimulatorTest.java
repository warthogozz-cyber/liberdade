package br.com.liberdadefamilia.learn.domain;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.learn.domain.SimulationModels.CashComparison;
import br.com.liberdadefamilia.learn.domain.SimulationModels.CashVsInstallmentsInput;
import br.com.liberdadefamilia.learn.domain.SimulationModels.CashVsInstallmentsResult;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CashVsInstallmentsSimulatorTest {

    @Test
    void zeroDiscountAndZeroYieldIsTie() {
        CashVsInstallmentsResult result = CashVsInstallmentsSimulator.simulate(
                new CashVsInstallmentsInput(new BigDecimal("1200.00"), BigDecimal.ZERO, 12, BigDecimal.ZERO, false));

        assertThat(result.comparison()).isEqualTo(CashComparison.TIE);
        assertThat(result.cashPrice()).isEqualByComparingTo("1200.00");
        assertThat(result.installmentAmount()).isEqualByComparingTo("100.00");
        assertThat(result.installmentsPresentValue()).isEqualByComparingTo("1200.00");
        assertThat(result.pvDifference()).isEqualByComparingTo("0.00");
        assertThat(result.endingBalance()).isEqualByComparingTo("0.00");
        assertThat(result.breakEvenDiscountPercent()).isEqualByComparingTo("0.00");
        assertThat(result.schedule()).hasSize(12);
    }

    @Test
    void zeroDiscountAndPositiveYieldFavorsInstallmentsPv() {
        CashVsInstallmentsResult result = CashVsInstallmentsSimulator.simulate(new CashVsInstallmentsInput(
                new BigDecimal("1200.00"), BigDecimal.ZERO, 12, new BigDecimal("12.00"), false));

        assertThat(result.comparison()).isEqualTo(CashComparison.INSTALLMENTS_LOWER_PV);
        assertThat(result.installmentsPresentValue()).isLessThan(result.cashPrice());
        assertThat(result.pvDifference()).isNegative();
        assertThat(result.endingBalance()).isPositive();
        assertThat(result.breakEvenDiscountPercent()).isPositive();
    }

    @Test
    void positiveDiscountAndZeroYieldFavorsCashPv() {
        CashVsInstallmentsResult result = CashVsInstallmentsSimulator.simulate(new CashVsInstallmentsInput(
                new BigDecimal("1000.00"), new BigDecimal("10.00"), 10, BigDecimal.ZERO, false));

        assertThat(result.comparison()).isEqualTo(CashComparison.CASH_LOWER_PV);
        assertThat(result.cashPrice()).isEqualByComparingTo("900.00");
        assertThat(result.installmentsPresentValue()).isEqualByComparingTo("1000.00");
        assertThat(result.pvDifference()).isEqualByComparingTo("100.00");
        assertThat(result.endingBalance()).isEqualByComparingTo("-100.00");
    }

    @Test
    void firstInstallmentTodayRaisesPresentValue() {
        CashVsInstallmentsResult deferred = CashVsInstallmentsSimulator.simulate(new CashVsInstallmentsInput(
                new BigDecimal("2400.00"), new BigDecimal("5.00"), 12, new BigDecimal("12.00"), false));
        CashVsInstallmentsResult today = CashVsInstallmentsSimulator.simulate(new CashVsInstallmentsInput(
                new BigDecimal("2400.00"), new BigDecimal("5.00"), 12, new BigDecimal("12.00"), true));

        assertThat(today.installmentsPresentValue()).isGreaterThan(deferred.installmentsPresentValue());
        assertThat(today.schedule().getFirst().month()).isZero();
        assertThat(today.schedule().getFirst().interestEarned()).isEqualByComparingTo("0.00");
        assertThat(deferred.schedule().getFirst().month()).isEqualTo(1);
    }

    @Test
    void breakEvenDiscountMatchesExactPv() {
        CashVsInstallmentsResult initial = CashVsInstallmentsSimulator.simulate(new CashVsInstallmentsInput(
                new BigDecimal("1000.00"), BigDecimal.ZERO, 10, new BigDecimal("12.00"), false));
        CashVsInstallmentsResult atBreakEven = CashVsInstallmentsSimulator.simulate(new CashVsInstallmentsInput(
                new BigDecimal("1000.00"), initial.breakEvenDiscountPercent(), 10, new BigDecimal("12.00"), false));

        assertThat(atBreakEven.pvDifference().abs()).isLessThanOrEqualTo(new BigDecimal("0.05"));
    }

    @Test
    void supports2And48Installments() {
        CashVsInstallmentsResult two = CashVsInstallmentsSimulator.simulate(new CashVsInstallmentsInput(
                new BigDecimal("200.00"), new BigDecimal("5.00"), 2, new BigDecimal("10.00"), false));
        CashVsInstallmentsResult fortyEight = CashVsInstallmentsSimulator.simulate(new CashVsInstallmentsInput(
                new BigDecimal("48000.00"), new BigDecimal("10.00"), 48, new BigDecimal("10.00"), true));

        assertThat(two.schedule()).hasSize(2);
        assertThat(fortyEight.schedule()).hasSize(48);
        assertThat(two.installmentAmount()).isEqualByComparingTo("100.00");
        assertThat(fortyEight.installmentAmount()).isEqualByComparingTo("1000.00");
    }
}
