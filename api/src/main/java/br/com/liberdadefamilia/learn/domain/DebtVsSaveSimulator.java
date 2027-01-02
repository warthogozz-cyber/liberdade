package br.com.liberdadefamilia.learn.domain;

import static br.com.liberdadefamilia.learn.domain.SimulationModels.FALLBACK_HORIZON_MONTHS;
import static br.com.liberdadefamilia.learn.domain.SimulationModels.MAX_MONTHS;

import br.com.liberdadefamilia.learn.domain.SimulationModels.DebtComparison;
import br.com.liberdadefamilia.learn.domain.SimulationModels.DebtScenarioSummary;
import br.com.liberdadefamilia.learn.domain.SimulationModels.DebtSeriesRow;
import br.com.liberdadefamilia.learn.domain.SimulationModels.DebtVsSaveInput;
import br.com.liberdadefamilia.learn.domain.SimulationModels.DebtVsSaveResult;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Pure BigDecimal simulator comparing extra debt payoff against saving the extra amount at the same monthly outlay. */
public final class DebtVsSaveSimulator {

    private static final MathContext MC = MonthlyRate.MC;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private record Trace(
            @Nullable Integer payoffMonths,
            boolean debtGrowsWarning,
            BigDecimal[] interestPaid,
            BigDecimal[] savings,
            BigDecimal[] debt) {}

    private DebtVsSaveSimulator() {}

    public static DebtVsSaveResult simulate(DebtVsSaveInput input) {
        if (input.debtBalance().signum() <= 0) {
            throw new IllegalArgumentException("debtBalance must be positive");
        }
        if (input.monthlyBudgetAvailable().signum() <= 0) {
            throw new IllegalArgumentException("monthlyBudgetAvailable must be positive");
        }

        BigDecimal debtMonthly = input.monthlyDebtInterestPercent().divide(HUNDRED, MC);
        BigDecimal savingsMonthly = MonthlyRate.ofAnnualPercent(input.referenceAnnualYieldPercent());
        BigDecimal equivalentAnnualDebt = scale2(MonthlyRate.annualFromMonthly(debtMonthly));

        BigDecimal base = input.monthlyBudgetAvailable();
        BigDecimal extra = input.optionalExtraPayment();
        BigDecimal totalOutlay = base.add(extra, MC);
        boolean hasExtra = extra.signum() > 0;

        Trace payoffFirst =
                simulateScenario(input.debtBalance(), debtMonthly, savingsMonthly, totalOutlay, BigDecimal.ZERO);
        Trace payBaseAndSave = hasExtra
                ? simulateScenario(input.debtBalance(), debtMonthly, savingsMonthly, base, extra)
                : payoffFirst;

        int horizon = chooseHorizon(payoffFirst.payoffMonths(), payBaseAndSave.payoffMonths());
        DebtScenarioSummary summaryA = summarize(payoffFirst, horizon);
        DebtScenarioSummary summaryB = summarize(payBaseAndSave, horizon);
        BigDecimal netDifference = summaryA.netPosition().subtract(summaryB.netPosition());

        DebtComparison comparison;
        if (!hasExtra) {
            comparison = DebtComparison.NO_EXTRA_PAYMENT;
        } else {
            comparison = switch (netDifference.signum()) {
                case 1 -> DebtComparison.PAYOFF_HIGHER_NET;
                case -1 -> DebtComparison.SAVE_HIGHER_NET;
                default -> DebtComparison.TIE;
            };
        }

        List<DebtSeriesRow> series = buildSeries(payoffFirst, payBaseAndSave, horizon);
        return new DebtVsSaveResult(
                equivalentAnnualDebt, horizon, summaryA, summaryB, netDifference, comparison, series);
    }

    private static Trace simulateScenario(
            BigDecimal initialDebt,
            BigDecimal debtRate,
            BigDecimal savingsRate,
            BigDecimal initialDebtPayment,
            BigDecimal initialSavingsDeposit) {
        BigDecimal debt = initialDebt;
        BigDecimal savings = BigDecimal.ZERO;
        BigDecimal totalInterest = BigDecimal.ZERO;
        BigDecimal totalOutlay = initialDebtPayment.add(initialSavingsDeposit, MC);
        BigDecimal firstMonthInterest = debt.multiply(debtRate, MC);
        boolean debtGrows = debtRate.signum() > 0 && initialDebtPayment.compareTo(firstMonthInterest) <= 0;

        BigDecimal[] interestArr = new BigDecimal[MAX_MONTHS + 1];
        BigDecimal[] savingsArr = new BigDecimal[MAX_MONTHS + 1];
        BigDecimal[] debtArr = new BigDecimal[MAX_MONTHS + 1];
        interestArr[0] = BigDecimal.ZERO;
        savingsArr[0] = BigDecimal.ZERO;
        debtArr[0] = debt;

        Integer payoffMonth = null;
        for (int month = 1; month <= MAX_MONTHS; month++) {
            savings = savings.multiply(BigDecimal.ONE.add(savingsRate, MC), MC);
            if (debt.signum() > 0) {
                BigDecimal interest = debt.multiply(debtRate, MC);
                totalInterest = totalInterest.add(interest, MC);
                BigDecimal afterInterest = debt.add(interest, MC);
                BigDecimal toPay = initialDebtPayment;
                if (afterInterest.compareTo(toPay) <= 0) {
                    BigDecimal leftover = toPay.subtract(afterInterest, MC);
                    debt = BigDecimal.ZERO;
                    savings = savings.add(initialSavingsDeposit, MC).add(leftover, MC);
                    if (payoffMonth == null) {
                        payoffMonth = month;
                    }
                } else {
                    debt = afterInterest.subtract(toPay, MC);
                    savings = savings.add(initialSavingsDeposit, MC);
                }
            } else {
                savings = savings.add(totalOutlay, MC);
            }
            interestArr[month] = totalInterest;
            savingsArr[month] = savings;
            debtArr[month] = debt;
        }
        return new Trace(payoffMonth, debtGrows, interestArr, savingsArr, debtArr);
    }

    private static int chooseHorizon(@Nullable Integer payoffA, @Nullable Integer payoffB) {
        if (payoffA != null && payoffB != null) {
            return Math.max(payoffA, payoffB);
        }
        if (payoffA != null) {
            return payoffA;
        }
        if (payoffB != null) {
            return payoffB;
        }
        return FALLBACK_HORIZON_MONTHS;
    }

    private static DebtScenarioSummary summarize(Trace trace, int horizon) {
        BigDecimal endingSavings = scale2(trace.savings()[horizon]);
        BigDecimal endingDebt = scale2(trace.debt()[horizon]);
        return new DebtScenarioSummary(
                trace.payoffMonths(),
                trace.payoffMonths() == null,
                trace.debtGrowsWarning(),
                scale2(trace.interestPaid()[horizon]),
                endingSavings,
                endingDebt,
                endingSavings.subtract(endingDebt));
    }

    private static List<DebtSeriesRow> buildSeries(Trace a, Trace b, int horizon) {
        List<DebtSeriesRow> rows = new ArrayList<>();
        int step = horizon > 36 ? 12 : 1;
        for (int m = step; m <= horizon; m += step) {
            rows.add(seriesPoint(a, b, m));
        }
        if (rows.isEmpty() || rows.getLast().month() != horizon) {
            rows.add(seriesPoint(a, b, horizon));
        }
        return List.copyOf(rows);
    }

    private static DebtSeriesRow seriesPoint(Trace a, Trace b, int month) {
        BigDecimal netA = scale2(a.savings()[month]).subtract(scale2(a.debt()[month]));
        BigDecimal netB = scale2(b.savings()[month]).subtract(scale2(b.debt()[month]));
        return new DebtSeriesRow(month, netA, netB);
    }

    private static BigDecimal scale2(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_EVEN);
    }
}
