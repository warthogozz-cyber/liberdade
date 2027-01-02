package br.com.liberdadefamilia.learn.domain;

import java.math.BigDecimal;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Input and output records and comparison enums for the four educational simulators. */
public final class SimulationModels {

    public static final int MAX_MONTHS = 600;
    public static final int FALLBACK_HORIZON_MONTHS = 60;

    private SimulationModels() {}

    // --- Compound ---

    public record CompoundInput(
            BigDecimal initialAmount,
            BigDecimal monthlyContribution,
            BigDecimal annualRatePercent,
            int years,
            @Nullable BigDecimal annualInflationPercent) {}

    public record CompoundYearRow(
            int year,
            BigDecimal grossBalance,
            BigDecimal totalContributed,
            BigDecimal interestEarned,
            @Nullable BigDecimal realBalance) {}

    public record CompoundResult(
            BigDecimal grossTotal,
            BigDecimal totalContributed,
            BigDecimal interestEarned,
            @Nullable BigDecimal realTotal,
            @Nullable BigDecimal annualRealRatePercent,
            List<CompoundYearRow> yearlyRows) {}

    // --- Cash vs Installments ---

    public enum CashComparison {
        CASH_LOWER_PV,
        INSTALLMENTS_LOWER_PV,
        TIE
    }

    public record CashVsInstallmentsInput(
            BigDecimal fullPrice,
            BigDecimal cashDiscountPercent,
            int installments,
            BigDecimal annualYieldPercent,
            boolean firstInstallmentToday) {}

    public record InstallmentRow(
            int month,
            BigDecimal balanceBefore,
            BigDecimal interestEarned,
            BigDecimal payment,
            BigDecimal balanceAfter) {}

    public record CashVsInstallmentsResult(
            BigDecimal cashPrice,
            BigDecimal installmentAmount,
            BigDecimal installmentsPresentValue,
            BigDecimal pvDifference,
            BigDecimal endingBalance,
            BigDecimal breakEvenDiscountPercent,
            CashComparison comparison,
            List<InstallmentRow> schedule) {}

    // --- Debt vs Save ---

    public enum DebtComparison {
        PAYOFF_HIGHER_NET,
        SAVE_HIGHER_NET,
        TIE,
        NO_EXTRA_PAYMENT
    }

    public record DebtVsSaveInput(
            BigDecimal debtBalance,
            BigDecimal monthlyDebtInterestPercent,
            BigDecimal monthlyBudgetAvailable,
            BigDecimal optionalExtraPayment,
            BigDecimal referenceAnnualYieldPercent) {}

    public record DebtScenarioSummary(
            @Nullable Integer payoffMonths,
            boolean payoffExceedsLimit,
            boolean debtGrowsWarning,
            BigDecimal totalInterestPaid,
            BigDecimal endingSavings,
            BigDecimal endingDebt,
            BigDecimal netPosition) {}

    public record DebtSeriesRow(int month, BigDecimal payoffFirstNet, BigDecimal payBaseAndSaveNet) {}

    public record DebtVsSaveResult(
            BigDecimal equivalentAnnualDebtPercent,
            int horizonMonths,
            DebtScenarioSummary payoffFirst,
            DebtScenarioSummary payBaseAndSave,
            BigDecimal netDifference,
            DebtComparison comparison,
            List<DebtSeriesRow> series) {}

    // --- Reserve Planner ---

    public record ReservePlannerInput(
            BigDecimal monthlyEssentialCost,
            int targetMonths,
            BigDecimal currentReserve,
            BigDecimal monthlyDeposit,
            @Nullable BigDecimal annualRealReturnPercent) {}

    public record ReserveSeriesRow(
            int month,
            BigDecimal balanceWithoutReturn,
            @Nullable BigDecimal balanceWithRealReturn) {}

    public record ReservePlannerResult(
            BigDecimal targetAmount,
            BigDecimal remainingGap,
            boolean alreadyReached,
            BigDecimal currentMonthsCovered,
            @Nullable Integer monthsWithoutReturn,
            boolean noDeposit,
            boolean exceedsHorizon,
            @Nullable Integer monthsWithRealReturn,
            boolean realReturnExceedsHorizon,
            List<ReserveSeriesRow> series) {}
}
