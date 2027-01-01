package br.com.liberdadefamilia.learn.domain;

import static br.com.liberdadefamilia.learn.domain.SimulationModels.FALLBACK_HORIZON_MONTHS;
import static br.com.liberdadefamilia.learn.domain.SimulationModels.MAX_MONTHS;

import br.com.liberdadefamilia.learn.domain.SimulationModels.ReservePlannerInput;
import br.com.liberdadefamilia.learn.domain.SimulationModels.ReservePlannerResult;
import br.com.liberdadefamilia.learn.domain.SimulationModels.ReserveSeriesRow;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Pure BigDecimal emergency reserve planner with optional real-return sensitivity. */
public final class ReservePlannerSimulator {

    private static final MathContext MC = MonthlyRate.MC;

    private ReservePlannerSimulator() {}

    public static ReservePlannerResult simulate(ReservePlannerInput input) {
        if (input.monthlyEssentialCost().signum() <= 0) {
            throw new IllegalArgumentException("monthlyEssentialCost must be positive");
        }
        if (input.targetMonths() < 1) {
            throw new IllegalArgumentException("targetMonths must be at least 1");
        }

        BigDecimal targetAmount = input.monthlyEssentialCost().multiply(BigDecimal.valueOf(input.targetMonths()), MC);
        BigDecimal remainingGap =
                targetAmount.subtract(input.currentReserve(), MC).max(BigDecimal.ZERO);
        boolean alreadyReached = input.currentReserve().compareTo(targetAmount) >= 0;
        BigDecimal currentMonthsCovered =
                input.currentReserve().divide(input.monthlyEssentialCost(), 1, RoundingMode.DOWN);

        boolean noDeposit = false;
        boolean exceedsHorizon = false;
        Integer monthsWithoutReturn;
        if (alreadyReached) {
            monthsWithoutReturn = 0;
        } else if (input.monthlyDeposit().signum() == 0) {
            noDeposit = true;
            monthsWithoutReturn = null;
        } else {
            BigDecimal rawMonths = remainingGap.divide(input.monthlyDeposit(), 0, RoundingMode.CEILING);
            if (rawMonths.compareTo(BigDecimal.valueOf(MAX_MONTHS)) > 0) {
                exceedsHorizon = true;
                monthsWithoutReturn = null;
            } else {
                monthsWithoutReturn = rawMonths.intValueExact();
            }
        }

        BigDecimal realGrowth = input.annualRealReturnPercent() == null
                ? null
                : BigDecimal.ONE.add(MonthlyRate.ofAnnualPercent(input.annualRealReturnPercent()), MC);
        Integer monthsWithRealReturn = null;
        boolean realReturnExceedsHorizon = false;
        BigDecimal[] realBalances = realGrowth == null ? null : new BigDecimal[MAX_MONTHS + 1];

        if (realGrowth != null) {
            realBalances[0] = input.currentReserve();
            if (alreadyReached) {
                monthsWithRealReturn = 0;
            }
            BigDecimal balance = input.currentReserve();
            for (int m = 1; m <= MAX_MONTHS; m++) {
                balance = balance.multiply(realGrowth, MC).add(input.monthlyDeposit(), MC);
                realBalances[m] = balance;
                if (monthsWithRealReturn == null && balance.compareTo(targetAmount) >= 0) {
                    monthsWithRealReturn = m;
                }
            }
            if (monthsWithRealReturn == null) {
                realReturnExceedsHorizon = true;
            }
        }

        List<ReserveSeriesRow> series = buildSeries(
                input.currentReserve(),
                input.monthlyDeposit(),
                realBalances,
                alreadyReached,
                monthsWithoutReturn,
                monthsWithRealReturn,
                exceedsHorizon || realReturnExceedsHorizon);

        return new ReservePlannerResult(
                scale2(targetAmount),
                scale2(remainingGap),
                alreadyReached,
                currentMonthsCovered,
                monthsWithoutReturn,
                noDeposit,
                exceedsHorizon,
                monthsWithRealReturn,
                realReturnExceedsHorizon,
                series);
    }

    private static List<ReserveSeriesRow> buildSeries(
            BigDecimal currentReserve,
            BigDecimal monthlyDeposit,
            @Nullable BigDecimal[] realBalances,
            boolean alreadyReached,
            @Nullable Integer monthsWithoutReturn,
            @Nullable Integer monthsWithRealReturn,
            boolean anyExceeded) {
        if (alreadyReached) {
            return List.of(new ReserveSeriesRow(
                    0, scale2(currentReserve), realBalances == null ? null : scale2(currentReserve)));
        }
        int horizon = 0;
        if (monthsWithoutReturn != null) {
            horizon = Math.max(horizon, monthsWithoutReturn);
        }
        if (monthsWithRealReturn != null) {
            horizon = Math.max(horizon, monthsWithRealReturn);
        }
        if (horizon == 0) {
            horizon = anyExceeded ? FALLBACK_HORIZON_MONTHS : 12;
        }
        horizon = Math.min(horizon, MAX_MONTHS);

        List<ReserveSeriesRow> rows = new ArrayList<>();
        int step = horizon > 36 ? 12 : 1;
        for (int m = step; m <= horizon; m += step) {
            rows.add(point(currentReserve, monthlyDeposit, realBalances, m));
        }
        if (rows.isEmpty() || rows.getLast().month() != horizon) {
            rows.add(point(currentReserve, monthlyDeposit, realBalances, horizon));
        }
        return List.copyOf(rows);
    }

    private static ReserveSeriesRow point(
            BigDecimal currentReserve, BigDecimal monthlyDeposit, @Nullable BigDecimal[] realBalances, int month) {
        BigDecimal withoutReturn = currentReserve.add(monthlyDeposit.multiply(BigDecimal.valueOf(month), MC), MC);
        BigDecimal withReal = realBalances == null ? null : scale2(realBalances[month]);
        return new ReserveSeriesRow(month, scale2(withoutReturn), withReal);
    }

    private static BigDecimal scale2(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_EVEN);
    }
}
