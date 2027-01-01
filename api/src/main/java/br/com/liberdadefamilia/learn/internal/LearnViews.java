package br.com.liberdadefamilia.learn.internal;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Request and response records for the {@code /learn/*} HTTP endpoints. */
final class LearnViews {

    private LearnViews() {}

    // --- Progress ---

    record LessonProgressItem(String lessonSlug, Instant completedAt) {}

    record TrackProgressView(
            String trackSlug,
            int totalLessons,
            int completedCount,
            boolean completed,
            List<LessonProgressItem> lessons) {}

    record LearnProgressView(int totalLessons, int totalCompleted, List<TrackProgressView> tracks) {}

    record LessonProgressView(String trackSlug, String lessonSlug, Instant completedAt) {}

    // --- Prefill ---

    record PrefillRateItem(
            String value,
            LocalDate referenceDate,
            String sourceName,
            @Nullable String sourceUrl,
            @Nullable Instant updatedAt,
            boolean stale) {}

    record PrefillRates(
            @Nullable @Schema(nullable = true) PrefillRateItem selicTarget,
            @Nullable @Schema(nullable = true) PrefillRateItem cdi,
            @Nullable @Schema(nullable = true) PrefillRateItem ipca12m) {}

    record PrefillReserve(
            @Nullable String monthlyEssentialCost,
            String costSource,
            String currentReserve,
            int targetMonths,
            String currency) {}

    record PrefillPersonalInflation(String percent, String windowLabel, int sampleSize) {}

    record LearnPrefillView(
            @Nullable @Schema(nullable = true) PrefillRates rates,
            @Nullable @Schema(nullable = true) PrefillReserve reserve,
            @Nullable @Schema(nullable = true) PrefillPersonalInflation personalInflation) {}

    // --- Simulations: Requests ---

    record CompoundRequest(
            @Schema(type = "string", pattern = "^[0-9]+([.][0-9]{1,2})?$", example = "1000.00") @Nullable
            BigDecimal initialAmount,

            @Schema(type = "string", pattern = "^[0-9]+([.][0-9]{1,2})?$", example = "200.00") @Nullable
            BigDecimal monthlyContribution,

            @Schema(type = "string", pattern = "^[0-9]+([.][0-9]{1,2})?$", example = "10.00") @Nullable
            BigDecimal annualRatePercent,

            @Nullable Integer years,

            @Schema(type = "string", nullable = true, pattern = "^-?[0-9]+([.][0-9]{1,2})?$", example = "4.00")
            @Nullable
            BigDecimal annualInflationPercent) {}

    record CashVsInstallmentsRequest(
            @Schema(type = "string", pattern = "^[0-9]+([.][0-9]{1,2})?$", example = "1200.00") @Nullable
            BigDecimal fullPrice,

            @Schema(type = "string", pattern = "^[0-9]+([.][0-9]{1,2})?$", example = "5.00") @Nullable
            BigDecimal cashDiscountPercent,

            @Nullable Integer installments,

            @Schema(type = "string", pattern = "^[0-9]+([.][0-9]{1,2})?$", example = "11.15") @Nullable
            BigDecimal annualYieldPercent,

            @Nullable Boolean firstInstallmentToday) {}

    record DebtVsSaveRequest(
            @Schema(type = "string", pattern = "^[0-9]+([.][0-9]{1,2})?$", example = "5000.00") @Nullable
            BigDecimal debtBalance,

            @Schema(type = "string", pattern = "^[0-9]+([.][0-9]{1,2})?$", example = "3.00") @Nullable
            BigDecimal monthlyDebtInterestPercent,

            @Schema(type = "string", pattern = "^[0-9]+([.][0-9]{1,2})?$", example = "300.00") @Nullable
            BigDecimal monthlyBudgetAvailable,

            @Schema(type = "string", nullable = true, pattern = "^[0-9]+([.][0-9]{1,2})?$", example = "200.00")
            @Nullable
            BigDecimal optionalExtraPayment,

            @Schema(type = "string", pattern = "^[0-9]+([.][0-9]{1,2})?$", example = "11.15") @Nullable
            BigDecimal referenceAnnualYieldPercent) {}

    record ReservePlannerRequest(
            @Schema(type = "string", pattern = "^[0-9]+([.][0-9]{1,2})?$", example = "3000.00") @Nullable
            BigDecimal monthlyEssentialCost,

            @Nullable Integer targetMonths,

            @Schema(type = "string", pattern = "^[0-9]+([.][0-9]{1,2})?$", example = "10000.00") @Nullable
            BigDecimal currentReserve,

            @Schema(type = "string", pattern = "^[0-9]+([.][0-9]{1,2})?$", example = "500.00") @Nullable
            BigDecimal monthlyDeposit,

            @Schema(type = "string", nullable = true, pattern = "^-?[0-9]+([.][0-9]{1,2})?$", example = "5.00")
            @Nullable
            BigDecimal annualRealReturnPercent) {}

    // --- Simulations: Responses ---

    record CompoundYearRowView(
            int year,
            String grossBalance,
            String totalContributed,
            String interestEarned,
            @Nullable String realBalance) {}

    record CompoundResponse(
            String grossTotal,
            String totalContributed,
            String interestEarned,
            @Nullable String realTotal,
            @Nullable String annualRealRatePercent,
            List<CompoundYearRowView> yearlyRows) {}

    record InstallmentRowView(
            int month, String balanceBefore, String interestEarned, String payment, String balanceAfter) {}

    record CashVsInstallmentsResponse(
            String cashPrice,
            String installmentAmount,
            String installmentsPresentValue,
            String pvDifference,
            String endingBalance,
            String breakEvenDiscountPercent,
            String comparison,
            List<InstallmentRowView> schedule) {}

    record DebtScenarioSummaryView(
            @Nullable Integer payoffMonths,
            boolean payoffExceedsLimit,
            boolean debtGrowsWarning,
            String totalInterestPaid,
            String endingSavings,
            String endingDebt,
            String netPosition) {}

    record DebtSeriesRowView(int month, String payoffFirstNet, String payBaseAndSaveNet) {}

    record DebtVsSaveResponse(
            String equivalentAnnualDebtPercent,
            int horizonMonths,
            DebtScenarioSummaryView payoffFirst,
            DebtScenarioSummaryView payBaseAndSave,
            String netDifference,
            String comparison,
            List<DebtSeriesRowView> series) {}

    record ReserveSeriesRowView(
            int month,
            String balanceWithoutReturn,
            @Nullable String balanceWithRealReturn) {}

    record ReservePlannerResponse(
            String targetAmount,
            String remainingGap,
            boolean alreadyReached,
            String currentMonthsCovered,
            @Nullable Integer monthsWithoutReturn,
            boolean noDeposit,
            boolean exceedsHorizon,
            @Nullable Integer monthsWithRealReturn,
            boolean realReturnExceedsHorizon,
            List<ReserveSeriesRowView> series) {}
}
