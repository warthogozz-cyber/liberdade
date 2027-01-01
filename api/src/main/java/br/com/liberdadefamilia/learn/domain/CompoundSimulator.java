package br.com.liberdadefamilia.learn.domain;

import br.com.liberdadefamilia.learn.domain.SimulationModels.CompoundInput;
import br.com.liberdadefamilia.learn.domain.SimulationModels.CompoundResult;
import br.com.liberdadefamilia.learn.domain.SimulationModels.CompoundYearRow;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/** Pure BigDecimal simulator for compound interest with optional annual inflation deflation. */
public final class CompoundSimulator {

    private static final MathContext MC = MonthlyRate.MC;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private CompoundSimulator() {}

    public static CompoundResult simulate(CompoundInput input) {
        if (input.years() < 1) {
            throw new IllegalArgumentException("years must be at least 1");
        }
        BigDecimal growth = BigDecimal.ONE.add(MonthlyRate.ofAnnualPercent(input.annualRatePercent()), MC);
        BigDecimal inflationFactor = input.annualInflationPercent() == null
                ? null
                : BigDecimal.ONE.add(input.annualInflationPercent().divide(HUNDRED, MC), MC);
        if (inflationFactor != null && inflationFactor.signum() <= 0) {
            throw new IllegalArgumentException("annualInflationPercent must be greater than -100");
        }
        BigDecimal annualRealRatePercent = inflationFactor == null
                ? null
                : scale2(BigDecimal.ONE
                        .add(input.annualRatePercent().divide(HUNDRED, MC), MC)
                        .divide(inflationFactor, MC)
                        .subtract(BigDecimal.ONE, MC)
                        .multiply(HUNDRED, MC));

        BigDecimal balance = input.initialAmount();
        BigDecimal contributed = input.initialAmount();
        BigDecimal cumulativeInflation = BigDecimal.ONE;
        int totalMonths = input.years() * 12;
        List<CompoundYearRow> rows = new ArrayList<>(input.years());
        BigDecimal lastRealBalance = null;

        for (int month = 1; month <= totalMonths; month++) {
            balance = balance.multiply(growth, MC).add(input.monthlyContribution(), MC);
            contributed = contributed.add(input.monthlyContribution(), MC);
            if (month % 12 == 0) {
                int year = month / 12;
                BigDecimal realBalance = null;
                if (inflationFactor != null) {
                    cumulativeInflation = cumulativeInflation.multiply(inflationFactor, MC);
                    realBalance = scale2(balance.divide(cumulativeInflation, MC));
                    lastRealBalance = realBalance;
                }
                rows.add(new CompoundYearRow(
                        year,
                        scale2(balance),
                        scale2(contributed),
                        scale2(balance.subtract(contributed, MC)),
                        realBalance));
            }
        }

        return new CompoundResult(
                scale2(balance),
                scale2(contributed),
                scale2(balance.subtract(contributed, MC)),
                lastRealBalance,
                annualRealRatePercent,
                List.copyOf(rows));
    }

    private static BigDecimal scale2(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_EVEN);
    }
}
