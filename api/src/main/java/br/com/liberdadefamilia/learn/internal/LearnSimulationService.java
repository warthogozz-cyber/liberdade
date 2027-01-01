package br.com.liberdadefamilia.learn.internal;

import br.com.liberdadefamilia.learn.domain.CashVsInstallmentsSimulator;
import br.com.liberdadefamilia.learn.domain.CompoundSimulator;
import br.com.liberdadefamilia.learn.domain.DebtVsSaveSimulator;
import br.com.liberdadefamilia.learn.domain.ReservePlannerSimulator;
import br.com.liberdadefamilia.learn.domain.SimulationModels.CashVsInstallmentsInput;
import br.com.liberdadefamilia.learn.domain.SimulationModels.CashVsInstallmentsResult;
import br.com.liberdadefamilia.learn.domain.SimulationModels.CompoundInput;
import br.com.liberdadefamilia.learn.domain.SimulationModels.CompoundResult;
import br.com.liberdadefamilia.learn.domain.SimulationModels.DebtScenarioSummary;
import br.com.liberdadefamilia.learn.domain.SimulationModels.DebtVsSaveInput;
import br.com.liberdadefamilia.learn.domain.SimulationModels.DebtVsSaveResult;
import br.com.liberdadefamilia.learn.domain.SimulationModels.ReservePlannerInput;
import br.com.liberdadefamilia.learn.domain.SimulationModels.ReservePlannerResult;
import br.com.liberdadefamilia.learn.internal.LearnViews.CashVsInstallmentsRequest;
import br.com.liberdadefamilia.learn.internal.LearnViews.CashVsInstallmentsResponse;
import br.com.liberdadefamilia.learn.internal.LearnViews.CompoundRequest;
import br.com.liberdadefamilia.learn.internal.LearnViews.CompoundResponse;
import br.com.liberdadefamilia.learn.internal.LearnViews.CompoundYearRowView;
import br.com.liberdadefamilia.learn.internal.LearnViews.DebtScenarioSummaryView;
import br.com.liberdadefamilia.learn.internal.LearnViews.DebtSeriesRowView;
import br.com.liberdadefamilia.learn.internal.LearnViews.DebtVsSaveRequest;
import br.com.liberdadefamilia.learn.internal.LearnViews.DebtVsSaveResponse;
import br.com.liberdadefamilia.learn.internal.LearnViews.InstallmentRowView;
import br.com.liberdadefamilia.learn.internal.LearnViews.ReservePlannerRequest;
import br.com.liberdadefamilia.learn.internal.LearnViews.ReservePlannerResponse;
import br.com.liberdadefamilia.learn.internal.LearnViews.ReserveSeriesRowView;
import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Validates and runs the four ephemeral educational simulators. Never writes to the database, never publishes events,
 * and never logs any submitted values.
 */
@Service
class LearnSimulationService {

    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal MIN_POSITIVE = new BigDecimal("0.01");
    private static final BigDecimal MAX_MONEY = new BigDecimal("999999999.99");
    private static final BigDecimal HUNDRED = new BigDecimal("100.00");
    private static final BigDecimal NINETY = new BigDecimal("90.00");
    private static final BigDecimal FIFTY = new BigDecimal("50.00");
    private static final BigDecimal THIRTY = new BigDecimal("30.00");
    private static final BigDecimal MINUS_FIVE = new BigDecimal("-5.00");

    private final JsonMapper json;

    LearnSimulationService(JsonMapper json) {
        this.json = json;
    }

    Object simulate(String kind, JsonNode body) {
        return switch (kind) {
            case "compound" -> runCompound(parse(body, CompoundRequest.class));
            case "cash-vs-installments" -> runCashVsInstallments(parse(body, CashVsInstallmentsRequest.class));
            case "debt-vs-save" -> runDebtVsSave(parse(body, DebtVsSaveRequest.class));
            case "reserve-planner" -> runReservePlanner(parse(body, ReservePlannerRequest.class));
            default -> throw LearnNotFoundException.simulation();
        };
    }

    private <T> T parse(JsonNode body, Class<T> type) {
        if (body == null || !body.isObject()) {
            throw LearnRejectedException.invalid("Corpo da simulação inválido.");
        }
        try {
            return json.treeToValue(body, type);
        } catch (JacksonException e) {
            throw LearnRejectedException.invalid("Confira os campos informados na simulação.");
        }
    }

    private static CompoundResponse runCompound(CompoundRequest req) {
        BigDecimal initial = requireRange(req.initialAmount(), ZERO, MAX_MONEY, "Valor inicial inválido.");
        BigDecimal monthly = requireRange(req.monthlyContribution(), ZERO, MAX_MONEY, "Aporte mensal inválido.");
        BigDecimal rate = requireRange(req.annualRatePercent(), ZERO, HUNDRED, "Taxa anual inválida.");
        int years = requireIntRange(req.years(), 1, 50, "O prazo deve ficar entre 1 e 50 anos.");
        BigDecimal inflation =
                optionalRange(req.annualInflationPercent(), MINUS_FIVE, HUNDRED, "Inflação anual inválida.");

        CompoundResult res = CompoundSimulator.simulate(new CompoundInput(initial, monthly, rate, years, inflation));
        return new CompoundResponse(
                plain(res.grossTotal()),
                plain(res.totalContributed()),
                plain(res.interestEarned()),
                plainOrNull(res.realTotal()),
                plainOrNull(res.annualRealRatePercent()),
                res.yearlyRows().stream()
                        .map(r -> new CompoundYearRowView(
                                r.year(),
                                plain(r.grossBalance()),
                                plain(r.totalContributed()),
                                plain(r.interestEarned()),
                                plainOrNull(r.realBalance())))
                        .toList());
    }

    private static CashVsInstallmentsResponse runCashVsInstallments(CashVsInstallmentsRequest req) {
        BigDecimal fullPrice = requireRange(req.fullPrice(), MIN_POSITIVE, MAX_MONEY, "Preço cheio inválido.");
        BigDecimal discount = requireRange(req.cashDiscountPercent(), ZERO, NINETY, "Desconto à vista inválido.");
        int installments = requireIntRange(req.installments(), 2, 48, "O número de parcelas deve ficar entre 2 e 48.");
        BigDecimal yield = requireRange(req.annualYieldPercent(), ZERO, HUNDRED, "Rendimento anual inválido.");
        boolean firstToday = Boolean.TRUE.equals(req.firstInstallmentToday());

        CashVsInstallmentsResult res = CashVsInstallmentsSimulator.simulate(
                new CashVsInstallmentsInput(fullPrice, discount, installments, yield, firstToday));
        return new CashVsInstallmentsResponse(
                plain(res.cashPrice()),
                plain(res.installmentAmount()),
                plain(res.installmentsPresentValue()),
                plain(res.pvDifference()),
                plain(res.endingBalance()),
                plain(res.breakEvenDiscountPercent()),
                res.comparison().name(),
                res.schedule().stream()
                        .map(r -> new InstallmentRowView(
                                r.month(),
                                plain(r.balanceBefore()),
                                plain(r.interestEarned()),
                                plain(r.payment()),
                                plain(r.balanceAfter())))
                        .toList());
    }

    private static DebtVsSaveResponse runDebtVsSave(DebtVsSaveRequest req) {
        BigDecimal debtBalance = requireRange(req.debtBalance(), MIN_POSITIVE, MAX_MONEY, "Saldo da dívida inválido.");
        BigDecimal debtRate =
                requireRange(req.monthlyDebtInterestPercent(), ZERO, FIFTY, "Taxa mensal da dívida inválida.");
        BigDecimal budget =
                requireRange(req.monthlyBudgetAvailable(), MIN_POSITIVE, MAX_MONEY, "Pagamento mensal inválido.");
        BigDecimal extra = req.optionalExtraPayment() == null
                ? ZERO
                : requireRange(req.optionalExtraPayment(), ZERO, MAX_MONEY, "Pagamento extra inválido.");
        BigDecimal yield = requireRange(req.referenceAnnualYieldPercent(), ZERO, HUNDRED, "Rendimento anual inválido.");

        DebtVsSaveResult res =
                DebtVsSaveSimulator.simulate(new DebtVsSaveInput(debtBalance, debtRate, budget, extra, yield));
        return new DebtVsSaveResponse(
                plain(res.equivalentAnnualDebtPercent()),
                res.horizonMonths(),
                toSummaryView(res.payoffFirst()),
                toSummaryView(res.payBaseAndSave()),
                plain(res.netDifference()),
                res.comparison().name(),
                res.series().stream()
                        .map(r -> new DebtSeriesRowView(
                                r.month(), plain(r.payoffFirstNet()), plain(r.payBaseAndSaveNet())))
                        .toList());
    }

    private static ReservePlannerResponse runReservePlanner(ReservePlannerRequest req) {
        BigDecimal cost =
                requireRange(req.monthlyEssentialCost(), MIN_POSITIVE, MAX_MONEY, "Custo mensal essencial inválido.");
        int targetMonths = requireIntRange(req.targetMonths(), 1, 24, "A meta deve ficar entre 1 e 24 meses.");
        BigDecimal current = requireRange(req.currentReserve(), ZERO, MAX_MONEY, "Reserva atual inválida.");
        BigDecimal deposit = requireRange(req.monthlyDeposit(), ZERO, MAX_MONEY, "Depósito mensal inválido.");
        BigDecimal realReturn =
                optionalRange(req.annualRealReturnPercent(), MINUS_FIVE, THIRTY, "Retorno real anual inválido.");

        ReservePlannerResult res = ReservePlannerSimulator.simulate(
                new ReservePlannerInput(cost, targetMonths, current, deposit, realReturn));
        return new ReservePlannerResponse(
                plain(res.targetAmount()),
                plain(res.remainingGap()),
                res.alreadyReached(),
                plain(res.currentMonthsCovered()),
                res.monthsWithoutReturn(),
                res.noDeposit(),
                res.exceedsHorizon(),
                res.monthsWithRealReturn(),
                res.realReturnExceedsHorizon(),
                res.series().stream()
                        .map(r -> new ReserveSeriesRowView(
                                r.month(), plain(r.balanceWithoutReturn()), plainOrNull(r.balanceWithRealReturn())))
                        .toList());
    }

    private static DebtScenarioSummaryView toSummaryView(DebtScenarioSummary s) {
        return new DebtScenarioSummaryView(
                s.payoffMonths(),
                s.payoffExceedsLimit(),
                s.debtGrowsWarning(),
                plain(s.totalInterestPaid()),
                plain(s.endingSavings()),
                plain(s.endingDebt()),
                plain(s.netPosition()));
    }

    private static BigDecimal requireRange(@Nullable BigDecimal value, BigDecimal min, BigDecimal max, String message) {
        if (value == null) {
            throw LearnRejectedException.invalid(message);
        }
        return checkRange(value, min, max, message);
    }

    private static @Nullable BigDecimal optionalRange(
            @Nullable BigDecimal value, BigDecimal min, BigDecimal max, String message) {
        if (value == null) {
            return null;
        }
        return checkRange(value, min, max, message);
    }

    private static BigDecimal checkRange(BigDecimal value, BigDecimal min, BigDecimal max, String message) {
        if (value.stripTrailingZeros().scale() > 2 || value.compareTo(min) < 0 || value.compareTo(max) > 0) {
            throw LearnRejectedException.invalid(message);
        }
        return value;
    }

    private static int requireIntRange(@Nullable Integer value, int min, int max, String message) {
        if (value == null || value < min || value > max) {
            throw LearnRejectedException.invalid(message);
        }
        return value;
    }

    private static String plain(BigDecimal value) {
        return value.toPlainString();
    }

    private static @Nullable String plainOrNull(@Nullable BigDecimal value) {
        return value == null ? null : value.toPlainString();
    }
}
