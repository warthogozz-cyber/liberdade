package br.com.liberdadefamilia.learn.domain;

import br.com.liberdadefamilia.learn.domain.SimulationModels.CashComparison;
import br.com.liberdadefamilia.learn.domain.SimulationModels.CashVsInstallmentsInput;
import br.com.liberdadefamilia.learn.domain.SimulationModels.CashVsInstallmentsResult;
import br.com.liberdadefamilia.learn.domain.SimulationModels.InstallmentRow;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/** Pure BigDecimal simulator comparing cash payment with discount against equal installments. */
public final class CashVsInstallmentsSimulator {

    private static final MathContext MC = MonthlyRate.MC;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private CashVsInstallmentsSimulator() {}

    public static CashVsInstallmentsResult simulate(CashVsInstallmentsInput input) {
        if (input.fullPrice().signum() <= 0) {
            throw new IllegalArgumentException("fullPrice must be positive");
        }
        if (input.installments() < 2) {
            throw new IllegalArgumentException("installments must be at least 2");
        }
        BigDecimal cashPriceRaw = input.fullPrice()
                .multiply(BigDecimal.ONE.subtract(input.cashDiscountPercent().divide(HUNDRED, MC), MC), MC);
        BigDecimal installmentRaw = input.fullPrice().divide(BigDecimal.valueOf(input.installments()), MC);
        BigDecimal monthlyYield = MonthlyRate.ofAnnualPercent(input.annualYieldPercent());
        BigDecimal growth = BigDecimal.ONE.add(monthlyYield, MC);

        BigDecimal presentValueRaw;
        if (monthlyYield.signum() == 0) {
            presentValueRaw = input.fullPrice();
        } else {
            BigDecimal discountFactor = BigDecimal.ONE.divide(growth.pow(input.installments(), MC), MC);
            BigDecimal pvEndOfPeriod = installmentRaw
                    .multiply(BigDecimal.ONE.subtract(discountFactor, MC), MC)
                    .divide(monthlyYield, MC);
            presentValueRaw = input.firstInstallmentToday() ? pvEndOfPeriod.multiply(growth, MC) : pvEndOfPeriod;
        }

        BigDecimal cashPrice = scale2(cashPriceRaw);
        BigDecimal installmentsPv = scale2(presentValueRaw);
        BigDecimal pvDifference = installmentsPv.subtract(cashPrice);
        CashComparison comparison = switch (pvDifference.signum()) {
            case 1 -> CashComparison.CASH_LOWER_PV;
            case -1 -> CashComparison.INSTALLMENTS_LOWER_PV;
            default -> CashComparison.TIE;
        };

        BigDecimal breakEvenDiscount = scale2(BigDecimal.ONE
                .subtract(presentValueRaw.divide(input.fullPrice(), MC), MC)
                .multiply(HUNDRED, MC));

        List<InstallmentRow> schedule = new ArrayList<>(input.installments());
        BigDecimal balance = cashPriceRaw;
        for (int i = 0; i < input.installments(); i++) {
            int month = input.firstInstallmentToday() ? i : i + 1;
            BigDecimal interest =
                    (input.firstInstallmentToday() && i == 0) ? BigDecimal.ZERO : balance.multiply(monthlyYield, MC);
            BigDecimal before = balance;
            balance = balance.add(interest, MC).subtract(installmentRaw, MC);
            schedule.add(new InstallmentRow(
                    month, scale2(before), scale2(interest), scale2(installmentRaw), scale2(balance)));
        }

        return new CashVsInstallmentsResult(
                cashPrice,
                scale2(installmentRaw),
                installmentsPv,
                pvDifference,
                scale2(balance),
                breakEvenDiscount,
                comparison,
                List.copyOf(schedule));
    }

    private static BigDecimal scale2(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_EVEN);
    }
}
