package br.com.liberdadefamilia.ventures.internal;

import br.com.liberdadefamilia.ventures.domain.PeriodKind;
import br.com.liberdadefamilia.ventures.domain.VentureFigures;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The checks on what the caller sends: lengths, ceilings and counts. A wrong field is a 422 whose detail says which
 * one. Nothing here puts a value or a name in a message.
 */
final class VentureValidation {

    static final int MAX_ITEMS = 20;
    static final int MAX_PRODUCTS = 10;
    static final int MAX_SUPPLIES = 60;
    static final int MAX_RECIPE_LINES = 30;
    static final int MAX_UNITS = 1_000_000;
    static final int MAX_YIELD = 10_000;
    static final int MAX_MINUTES = 10_000;
    static final int MAX_STEPS = 20;
    static final long MAX_SEASON_DAYS = 366;
    static final BigDecimal DEFAULT_LOSS_PERCENT = new BigDecimal("5.0");
    static final BigDecimal DEFAULT_TARGET_MARGIN_PERCENT = new BigDecimal("50.0");

    static final String FOREIGN_ITEM_DETAIL = "Este item não é deste projeto. Recarregue a página.";

    /** The largest amount, the same ceiling a transaction has. */
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("999999999.99");

    private static final BigDecimal MAX_QUANTITY = new BigDecimal("999999999.999");

    private static final int MAX_NAME = 40;
    private static final int MAX_SCENARIO_NAME = 30;
    private static final int MAX_SCENARIOS = 3;
    private static final int MAX_YEARS = 50;
    private static final BigDecimal MAX_PERCENT = new BigDecimal("100");
    private static final BigDecimal MAX_LOSS_PERCENT = new BigDecimal("50");
    private static final BigDecimal MAX_CARD_FEE_PERCENT = new BigDecimal("20");
    private static final BigDecimal MAX_TARGET_MARGIN_PERCENT = new BigDecimal("90");

    /** What a {@code Money} can hold; a result at or above it cannot be answered. */
    private static final BigDecimal MONEY_LIMIT = BigDecimal.TEN.pow(15);

    private static final int MAX_STEP_TITLE = 80;

    private VentureValidation() {}

    static VentureRejectedException foreignItem() {
        return VentureRejectedException.invalid(FOREIGN_ITEM_DETAIL);
    }

    static void projectName(String name) {
        requireName(name, "O nome do projeto precisa ter de 1 a 40 caracteres.");
    }

    static void itemName(String name) {
        requireName(name, "O nome do item precisa ter de 1 a 40 caracteres.");
    }

    static void productName(String name) {
        requireName(name, "O nome do produto precisa ter de 1 a 40 caracteres.");
    }

    /** A cost line amount: above zero, up to the ceiling, in cents. */
    static void itemAmount(BigDecimal amount) {
        requireAmount(
                amount, true, "O valor do item precisa ser maior que zero, ter até 2 casas e até 999.999.999,99.");
    }

    /** A unit cost: zero or more. */
    static void unitCost(@Nullable BigDecimal amount) {
        requireAmount(
                amount, false, "O custo por unidade precisa ser zero ou mais, ter até 2 casas e até 999.999.999,99.");
    }

    /** A unit price: above zero. */
    static void unitPrice(BigDecimal amount) {
        requireAmount(amount, true, "O preço precisa ser maior que zero, ter até 2 casas e até 999.999.999,99.");
    }

    static void plannedUnits(@Nullable Integer units) {
        if (units == null || units < 0 || units > MAX_UNITS) {
            throw VentureRejectedException.invalid("A venda prevista precisa ficar entre 0 e 1.000.000.");
        }
    }

    static void seasonDates(
            PeriodKind periodKind, @Nullable LocalDate seasonStartsOn, @Nullable LocalDate seasonEndsOn) {
        if (periodKind == PeriodKind.MONTHLY) {
            if (seasonStartsOn != null || seasonEndsOn != null) {
                throw VentureRejectedException.invalid("Um projeto mensal não tem datas de temporada.");
            }
            return;
        }
        if (seasonStartsOn == null || seasonEndsOn == null) {
            throw VentureRejectedException.invalid("Informe as datas de início e fim da temporada.");
        }
        if (seasonEndsOn.isBefore(seasonStartsOn)) {
            throw VentureRejectedException.invalid("O fim da temporada não pode ser antes do início.");
        }
        if (ChronoUnit.DAYS.between(seasonStartsOn, seasonEndsOn) > MAX_SEASON_DAYS) {
            throw VentureRejectedException.invalid("A temporada pode ter no máximo 366 dias.");
        }
    }

    static void itemCount(List<?> items) {
        if (items == null || items.size() > MAX_ITEMS || containsNull(items)) {
            throw VentureRejectedException.invalid("Cada lista de custos aceita até 20 itens.");
        }
    }

    static void productCount(List<?> products) {
        if (products == null || products.size() > MAX_PRODUCTS || containsNull(products)) {
            throw VentureRejectedException.invalid("O projeto aceita até 10 produtos.");
        }
    }

    /** Pricing fields: hourly rate >= 0, card fee 0..20 (1 decimal), target margin 0..90 (1 decimal). */
    static void pricing(BigDecimal hourlyRate, BigDecimal cardFeePercent, BigDecimal targetMarginPercent) {
        if (hourlyRate == null || hourlyRate.signum() < 0) {
            throw VentureRejectedException.invalid("O valor da hora não pode ser negativo.");
        }
        if (hourlyRate.compareTo(MAX_AMOUNT) > 0
                || hourlyRate.stripTrailingZeros().scale() > 2) {
            throw VentureRejectedException.invalid(
                    "O valor da hora precisa ser zero ou mais, ter até 2 casas e até 999.999.999,99.");
        }
        requirePercent1(cardFeePercent, MAX_CARD_FEE_PERCENT, "A taxa do cartão vai de 0 a 20%.");
        requirePercent1(targetMarginPercent, MAX_TARGET_MARGIN_PERCENT, "A margem desejada vai de 0 a 90%.");
    }

    /** Validates supplies count, fields and case-insensitive uniqueness (names required only when {@code withNames}). */
    static void supplies(List<SupplyInput> supplies, boolean withNames) {
        if (supplies == null || containsNull(supplies)) {
            throw VentureRejectedException.invalid("Confira a lista de insumos.");
        }
        if (supplies.size() > MAX_SUPPLIES) {
            throw VentureRejectedException.invalid("Até 60 insumos por projeto.");
        }
        Set<String> seen = new HashSet<>();
        for (SupplyInput supply : supplies) {
            if (withNames) {
                requireName(supply.name(), "O nome do insumo precisa ter de 1 a 40 caracteres.");
                String key = supply.name().toLowerCase(Locale.ROOT);
                if (!seen.add(key)) {
                    throw VentureRejectedException.invalid("Já existe um insumo com esse nome.");
                }
            }
            if (supply.kind() == null || supply.unit() == null) {
                throw VentureRejectedException.invalid("Escolha o tipo e a unidade do insumo.");
            }
            requireQuantity(
                    supply.packageQuantity(), "A quantidade do pacote precisa ser maior que zero e ter até 3 casas.");
            requireAmount(
                    supply.packagePrice(),
                    true,
                    "O preço do pacote precisa ser maior que zero, ter até 2 casas e até 999.999.999,99.");
        }
    }

    /** Validates and normalizes one product plan shared by PUT and simulation (D1, D5, D6). */
    static ProductPlan productPlan(
            @Nullable CostMode rawMode,
            @Nullable BigDecimal unitVariableCost,
            BigDecimal unitPrice,
            @Nullable Integer plannedUnits,
            @Nullable Integer recipeYield,
            @Nullable BigDecimal rawLossPercent,
            @Nullable Integer rawLabourMinutes,
            @Nullable List<RecipeLineInput> rawLines,
            int supplyCount) {
        unitPrice(unitPrice);
        plannedUnits(plannedUnits);
        CostMode mode = rawMode == null ? CostMode.MANUAL : rawMode;
        if (mode == CostMode.MANUAL) {
            unitCost(unitVariableCost);
            return new ProductPlan(
                    CostMode.MANUAL,
                    unitVariableCost,
                    unitPrice,
                    plannedUnits,
                    0,
                    DEFAULT_LOSS_PERCENT,
                    0,
                    List.of());
        }
        if (recipeYield == null || recipeYield < 1 || recipeYield > MAX_YIELD) {
            throw VentureRejectedException.invalid("O rendimento vai de 1 a 10.000.");
        }
        BigDecimal loss = rawLossPercent == null ? DEFAULT_LOSS_PERCENT : rawLossPercent;
        requirePercent1(loss, MAX_LOSS_PERCENT, "A perda vai de 0 a 50%.");
        int minutes = rawLabourMinutes == null ? 0 : rawLabourMinutes;
        if (minutes < 0 || minutes > MAX_MINUTES) {
            throw VentureRejectedException.invalid("Os minutos vão de 0 a 10.000.");
        }
        List<RecipeLineInput> lines = rawLines == null ? List.of() : rawLines;
        if (lines.isEmpty()) {
            throw VentureRejectedException.invalid("A ficha técnica precisa de pelo menos um insumo.");
        }
        if (lines.size() > MAX_RECIPE_LINES) {
            throw VentureRejectedException.invalid("Até 30 linhas por ficha técnica.");
        }
        for (RecipeLineInput line : lines) {
            if (line == null || line.per() == null) {
                throw VentureRejectedException.invalid("Confira as linhas da ficha técnica.");
            }
            if (line.supplyIndex() < 0 || line.supplyIndex() >= supplyCount) {
                throw VentureRejectedException.invalid("Esse insumo não está na lista.");
            }
            requireQuantity(line.quantity(), "A quantidade da linha precisa ser maior que zero e ter até 3 casas.");
        }
        return new ProductPlan(CostMode.RECIPE, null, unitPrice, plannedUnits, recipeYield, loss, minutes, lines);
    }

    /** A step title: 1 to 80 characters, not blank. */
    static void stepTitle(String title) {
        if (title == null || title.isBlank() || title.length() > MAX_STEP_TITLE || title.indexOf('\0') >= 0) {
            throw VentureRejectedException.invalid("O passo precisa ter de 1 a 80 caracteres.");
        }
    }

    /** The investment simulator's inputs (D3); any other value is a 422 {@code investment-simulation.invalid}. */
    static void investment(
            BigDecimal initial,
            BigDecimal monthly,
            int years,
            List<InvestmentSimulationRequest.ScenarioInput> scenarios) {
        if (!validAmount(initial) || !validAmount(monthly)) {
            throw VentureRejectedException.investmentInvalid(
                    "Os valores precisam ser zero ou mais, ter até 2 casas e até 999.999.999,99.");
        }
        if (years < 1 || years > MAX_YEARS) {
            throw VentureRejectedException.investmentInvalid("O prazo precisa ficar entre 1 e 50 anos.");
        }
        if (scenarios == null || scenarios.isEmpty() || scenarios.size() > MAX_SCENARIOS || containsNull(scenarios)) {
            throw VentureRejectedException.investmentInvalid("A simulação aceita de 1 a 3 cenários.");
        }
        for (InvestmentSimulationRequest.ScenarioInput scenario : scenarios) {
            String name = scenario.name();
            if (name == null || name.isEmpty() || name.length() > MAX_SCENARIO_NAME || name.indexOf('\0') >= 0) {
                throw VentureRejectedException.investmentInvalid("O nome do cenário precisa ter de 1 a 30 caracteres.");
            }
            BigDecimal percent = scenario.annualPercent();
            if (percent == null
                    || percent.signum() < 0
                    || percent.compareTo(MAX_PERCENT) > 0
                    || percent.stripTrailingZeros().scale() > 2) {
                throw VentureRejectedException.investmentInvalid(
                        "A taxa ao ano precisa ficar entre 0 e 100, com até 2 casas.");
            }
        }
    }

    /** A result the answer cannot hold: the inputs are in range but the growth is not. */
    static void investmentResult(BigDecimal... values) {
        for (BigDecimal value : values) {
            if (value.abs().compareTo(MONEY_LIMIT) >= 0) {
                throw VentureRejectedException.investmentInvalid(
                        "Com esses números o resultado fica grande demais. Reduza o valor, o prazo ou a taxa.");
            }
        }
    }

    /** The figures of a project the answer cannot hold: the inputs are in range but their sums are not. */
    static void figuresResult(VentureFigures figures) {
        List<BigDecimal> values = new ArrayList<>(List.of(
                figures.initialInvestment(),
                figures.fixedMonthly(),
                figures.plannedRevenue(),
                figures.cardFee(),
                figures.plannedCost(),
                figures.totalMargin(),
                figures.monthlyProfit()));
        if (figures.profitPayingLabour() != null) {
            values.add(figures.profitPayingLabour());
        }
        if (figures.investmentPerUnit() != null) {
            values.add(figures.investmentPerUnit());
        }
        if (figures.breakEven().revenue() != null) {
            values.add(figures.breakEven().revenue());
        }
        figures.products().forEach(product -> {
            values.add(product.unitCost());
            values.add(product.margin());
            values.add(product.labourPerUnit());
            if (product.marginPayingLabour() != null) {
                values.add(product.marginPayingLabour());
            }
            if (product.suggestedPrice() != null) {
                values.add(product.suggestedPrice());
            }
        });
        for (BigDecimal value : values) {
            if (value.abs().compareTo(MONEY_LIMIT) >= 0) {
                throw VentureRejectedException.invalid(
                        "Com esses números o resultado fica grande demais. Confira os valores.");
            }
        }
    }

    private static boolean containsNull(List<?> list) {
        return list.stream().anyMatch(Objects::isNull);
    }

    private static boolean validAmount(BigDecimal amount) {
        return amount != null
                && amount.signum() >= 0
                && amount.compareTo(MAX_AMOUNT) <= 0
                && amount.stripTrailingZeros().scale() <= 2;
    }

    private static void requireName(String name, String detail) {
        if (name == null || name.isBlank() || name.length() > MAX_NAME || name.indexOf('\0') >= 0) {
            throw VentureRejectedException.invalid(detail);
        }
    }

    private static void requireAmount(@Nullable BigDecimal amount, boolean aboveZero, String detail) {
        if (amount == null
                || (aboveZero ? amount.signum() <= 0 : amount.signum() < 0)
                || amount.compareTo(MAX_AMOUNT) > 0
                || amount.stripTrailingZeros().scale() > 2) {
            throw VentureRejectedException.invalid(detail);
        }
    }

    private static void requireQuantity(@Nullable BigDecimal quantity, String detail) {
        if (quantity == null
                || quantity.signum() <= 0
                || quantity.compareTo(MAX_QUANTITY) > 0
                || quantity.stripTrailingZeros().scale() > 3) {
            throw VentureRejectedException.invalid(detail);
        }
    }

    private static void requirePercent1(@Nullable BigDecimal percent, BigDecimal max, String detail) {
        if (percent == null
                || percent.signum() < 0
                || percent.compareTo(max) > 0
                || percent.stripTrailingZeros().scale() > 1) {
            throw VentureRejectedException.invalid(detail);
        }
    }
}
