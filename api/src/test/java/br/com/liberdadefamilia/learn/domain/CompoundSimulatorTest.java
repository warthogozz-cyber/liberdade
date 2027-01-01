package br.com.liberdadefamilia.learn.domain;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.learn.domain.SimulationModels.CompoundInput;
import br.com.liberdadefamilia.learn.domain.SimulationModels.CompoundResult;
import br.com.liberdadefamilia.ventures.domain.InvestmentScenario;
import br.com.liberdadefamilia.ventures.domain.InvestmentSimulator;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class CompoundSimulatorTest {

    @Test
    void prdRealRateExample() {
        CompoundResult result = CompoundSimulator.simulate(new CompoundInput(
                new BigDecimal("1000.00"),
                new BigDecimal("200.00"),
                new BigDecimal("10.00"),
                5,
                new BigDecimal("4.00")));

        assertThat(result.annualRealRatePercent()).isEqualByComparingTo("5.77");
        assertThat(result.realTotal()).isNotNull();
        assertThat(result.yearlyRows()).hasSize(5);
        assertThat(result.yearlyRows().getLast().year()).isEqualTo(5);
        assertThat(result.yearlyRows().getLast().grossBalance()).isEqualByComparingTo(result.grossTotal());
        assertThat(result.yearlyRows().getLast().realBalance()).isEqualByComparingTo(result.realTotal());
        assertThat(result.interestEarned())
                .isEqualByComparingTo(result.grossTotal().subtract(result.totalContributed()));
    }

    @Test
    void zeroRateHasZeroInterest() {
        CompoundResult result = CompoundSimulator.simulate(
                new CompoundInput(new BigDecimal("1000.00"), new BigDecimal("100.00"), BigDecimal.ZERO, 2, null));

        assertThat(result.totalContributed()).isEqualByComparingTo("3400.00");
        assertThat(result.grossTotal()).isEqualByComparingTo("3400.00");
        assertThat(result.interestEarned()).isEqualByComparingTo("0.00");
        assertThat(result.realTotal()).isNull();
        assertThat(result.annualRealRatePercent()).isNull();
        assertThat(result.yearlyRows())
                .allSatisfy(row -> assertThat(row.realBalance()).isNull());
    }

    @Test
    void zeroInflationMatchesGross() {
        CompoundResult result = CompoundSimulator.simulate(new CompoundInput(
                new BigDecimal("5000.00"), new BigDecimal("300.00"), new BigDecimal("12.00"), 3, BigDecimal.ZERO));

        assertThat(result.realTotal()).isEqualByComparingTo(result.grossTotal());
        assertThat(result.annualRealRatePercent()).isEqualByComparingTo("12.00");
    }

    @Test
    void inflationAboveRateGivesNegativeRealRate() {
        CompoundResult result = CompoundSimulator.simulate(new CompoundInput(
                new BigDecimal("10000.00"), BigDecimal.ZERO, new BigDecimal("4.00"), 2, new BigDecimal("10.00")));

        assertThat(result.annualRealRatePercent()).isNegative();
        assertThat(result.realTotal()).isLessThan(result.grossTotal());
    }

    @Test
    void bothAmountsZeroReturnsZeros() {
        CompoundResult result = CompoundSimulator.simulate(new CompoundInput(
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("10.00"), 10, new BigDecimal("4.00")));

        assertThat(result.grossTotal()).isEqualByComparingTo("0.00");
        assertThat(result.totalContributed()).isEqualByComparingTo("0.00");
        assertThat(result.interestEarned()).isEqualByComparingTo("0.00");
        assertThat(result.realTotal()).isEqualByComparingTo("0.00");
        assertThat(result.yearlyRows()).hasSize(10);
    }

    @Test
    void matchesGrossOfVenturesInvestmentSimulator() {
        BigDecimal initial = new BigDecimal("10000.00");
        BigDecimal monthly = new BigDecimal("500.00");
        BigDecimal rate = new BigDecimal("11.25");
        int years = 10;

        CompoundResult learn = CompoundSimulator.simulate(new CompoundInput(initial, monthly, rate, years, null));
        var ventures = InvestmentSimulator.simulate(
                        initial, monthly, years, List.of(new InvestmentScenario("Ref", rate)))
                .getFirst();

        assertThat(learn.grossTotal()).isEqualByComparingTo(ventures.finalBalance());
        assertThat(learn.totalContributed()).isEqualByComparingTo(ventures.totalContributed());
        assertThat(learn.interestEarned()).isEqualByComparingTo(ventures.earnings());
    }

    @Test
    void compoundExtremeInputsDoNotOverflow() {
        CompoundResult result = CompoundSimulator.simulate(new CompoundInput(
                new BigDecimal("999999999.99"),
                new BigDecimal("999999999.99"),
                new BigDecimal("100.00"),
                50,
                new BigDecimal("4.00")));

        assertThat(result.grossTotal().toPlainString()).doesNotContain("E").doesNotContain("e");
        assertThat(result.grossTotal().compareTo(new BigDecimal("1E23"))).isPositive();
        assertThat(result.grossTotal().compareTo(new BigDecimal("1E26"))).isNegative();
        assertThat(result.realTotal()).isNotNull();
        assertThat(result.realTotal().toPlainString()).doesNotContain("E").doesNotContain("e");
        assertThat(result.yearlyRows()).hasSize(50);
    }
}
