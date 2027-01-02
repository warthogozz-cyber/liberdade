package br.com.liberdadefamilia.builder.internal;

import br.com.liberdadefamilia.billing.PlanKey;
import br.com.liberdadefamilia.billing.PlanRequiredException;
import br.com.liberdadefamilia.billing.Plans;
import br.com.liberdadefamilia.builder.domain.BoardDefinition;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.BindingSnapshot;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.BindingSource;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.ValueType;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.VariableBinding;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.VariableDef;
import br.com.liberdadefamilia.builder.domain.BoardDefinition.VariableMode;
import br.com.liberdadefamilia.builder.domain.DecimalMath;
import br.com.liberdadefamilia.builder.internal.BuilderViews.BindingSourceItem;
import br.com.liberdadefamilia.builder.internal.BuilderViews.BindingSourceStatus;
import br.com.liberdadefamilia.builder.internal.BuilderViews.BindingSourcesView;
import br.com.liberdadefamilia.indicators.IndicatorRates;
import br.com.liberdadefamilia.indicators.InflationReference;
import br.com.liberdadefamilia.indicators.InflationSnapshot;
import br.com.liberdadefamilia.indicators.RateSnapshot;
import br.com.liberdadefamilia.ledger.CategorySpending;
import br.com.liberdadefamilia.ledger.LedgerFigures;
import br.com.liberdadefamilia.planning.ReserveSnapshot;
import br.com.liberdadefamilia.planning.ReserveSnapshotProvider;
import br.com.liberdadefamilia.workspace.ModuleKey;
import br.com.liberdadefamilia.workspace.Modules;
import br.com.liberdadefamilia.workspace.WorkspaceMember;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * Resolves the 8 read-only Construtor connected variable sources through public Spring Modulith interfaces
 * ({@link IndicatorRates}, {@link InflationReference}, {@link LedgerFigures}, {@link ReserveSnapshotProvider}),
 * enforcing the {@link PlanKey#FAMILY} gate when billing is enabled and preserving existing snapshots on downgrade or
 * module-off states (D1–D4, D7).
 */
@Component
class BuilderBindingResolver {

    private static final String LEDGER_SOURCE_NAME = "Lançamentos da família";
    private static final String RESERVE_SOURCE_NAME = "Reserva de emergência";

    private final IndicatorRates indicatorRates;
    private final InflationReference inflationReference;
    private final LedgerFigures ledgerFigures;
    private final ReserveSnapshotProvider reserveSnapshotProvider;
    private final Modules modules;
    private final Plans plans;
    private final Clock clock;

    BuilderBindingResolver(
            IndicatorRates indicatorRates,
            InflationReference inflationReference,
            LedgerFigures ledgerFigures,
            ReserveSnapshotProvider reserveSnapshotProvider,
            Modules modules,
            Plans plans,
            Clock clock) {
        this.indicatorRates = indicatorRates;
        this.inflationReference = inflationReference;
        this.ledgerFigures = ledgerFigures;
        this.reserveSnapshotProvider = reserveSnapshotProvider;
        this.modules = modules;
        this.plans = plans;
        this.clock = clock;
    }

    boolean isPlanAllowed(UUID workspaceId) {
        return !plans.legalSetEnabled() || plans.current(workspaceId).key() == PlanKey.FAMILY;
    }

    BindingSourcesView listSources(WorkspaceMember member) {
        boolean planAllowed = isPlanAllowed(member.workspaceId());
        List<BindingSourceItem> items = new ArrayList<>(BindingSource.values().length);
        for (BindingSource source : BindingSource.values()) {
            if (!planAllowed) {
                items.add(new BindingSourceItem(
                        source,
                        typeOf(source),
                        BindingSourceStatus.PLAN_REQUIRED,
                        null,
                        null,
                        null,
                        null,
                        null,
                        false));
            } else {
                items.add(resolveSourceItem(member, source));
            }
        }
        return new BindingSourcesView(planAllowed, List.copyOf(items));
    }

    BoardDefinition resolveBindingsForWrite(
            WorkspaceMember member, BoardDefinition incoming, @Nullable BoardDefinition existing) {
        if (incoming == null
                || incoming.variables() == null
                || incoming.variables().isEmpty()) {
            return incoming;
        }
        boolean planAllowed = isPlanAllowed(member.workspaceId());
        Map<String, VariableDef> existingConnected = new LinkedHashMap<>();
        if (existing != null && existing.variables() != null) {
            for (VariableDef v : existing.variables()) {
                if (v.mode() == VariableMode.CONNECTED && v.binding() != null) {
                    existingConnected.put(v.slug(), v);
                }
            }
        }

        List<VariableDef> resolvedVars = new ArrayList<>(incoming.variables().size());
        for (VariableDef v : incoming.variables()) {
            if (v.mode() != VariableMode.CONNECTED) {
                resolvedVars.add(v);
                continue;
            }
            if (v.binding() == null || v.binding().source() == null) {
                resolvedVars.add(v);
                continue;
            }
            VariableDef prev = existingConnected.get(v.slug());
            boolean unchangedBinding = prev != null
                    && prev.binding() != null
                    && prev.binding().source() == v.binding().source();

            if (!planAllowed) {
                if (unchangedBinding) {
                    // Downgrade preservation: keep the last saved snapshot untouched in read-only mode (D2).
                    VariableBinding preserved = new VariableBinding(
                            prev.binding().source(),
                            v.binding().fallbackValue(),
                            prev.binding().snapshot());
                    resolvedVars.add(new VariableDef(
                            v.slug(), v.label(), v.type(), v.mode(), v.value(), v.formula(), preserved));
                    continue;
                }
                throw new PlanRequiredException();
            }

            BindingSnapshot previousSnapshot =
                    unchangedBinding ? prev.binding().snapshot() : v.binding().snapshot();
            BindingSnapshot fresh = resolveSnapshot(member, v.binding().source(), previousSnapshot);
            VariableBinding updatedBinding =
                    new VariableBinding(v.binding().source(), v.binding().fallbackValue(), fresh);
            resolvedVars.add(
                    new VariableDef(v.slug(), v.label(), v.type(), v.mode(), v.value(), v.formula(), updatedBinding));
        }

        return new BoardDefinition(
                incoming.schemaVersion(),
                List.copyOf(resolvedVars),
                incoming.tables(),
                incoming.summaries(),
                incoming.chart());
    }

    BoardDefinition refreshAllBindings(WorkspaceMember member, BoardDefinition existing) {
        if (!isPlanAllowed(member.workspaceId())) {
            throw new PlanRequiredException();
        }
        if (existing.variables() == null || existing.variables().isEmpty()) {
            return existing;
        }
        List<VariableDef> refreshed = new ArrayList<>(existing.variables().size());
        for (VariableDef v : existing.variables()) {
            if (v.mode() != VariableMode.CONNECTED
                    || v.binding() == null
                    || v.binding().source() == null) {
                refreshed.add(v);
                continue;
            }
            BindingSnapshot fresh =
                    resolveSnapshot(member, v.binding().source(), v.binding().snapshot());
            VariableBinding updated =
                    new VariableBinding(v.binding().source(), v.binding().fallbackValue(), fresh);
            refreshed.add(new VariableDef(v.slug(), v.label(), v.type(), v.mode(), v.value(), v.formula(), updated));
        }
        return new BoardDefinition(
                existing.schemaVersion(),
                List.copyOf(refreshed),
                existing.tables(),
                existing.summaries(),
                existing.chart());
    }

    private BindingSnapshot resolveSnapshot(
            WorkspaceMember member, BindingSource source, @Nullable BindingSnapshot previous) {
        BindingSourceItem item = resolveSourceItem(member, source);
        if (item.status() == BindingSourceStatus.AVAILABLE) {
            return new BindingSnapshot(
                    item.value(),
                    item.referenceDate(),
                    item.sourceName(),
                    item.sourceUrl(),
                    item.updatedAt(),
                    item.stale(),
                    false);
        }
        if (previous != null && previous.value() != null && !previous.value().isBlank()) {
            return new BindingSnapshot(
                    previous.value(),
                    previous.referenceDate(),
                    previous.sourceName(),
                    previous.sourceUrl(),
                    previous.updatedAt(),
                    previous.stale(),
                    true);
        }
        return new BindingSnapshot(null, null, null, null, clock.instant(), false, true);
    }

    private BindingSourceItem resolveSourceItem(WorkspaceMember member, BindingSource source) {
        UUID ws = member.workspaceId();
        ValueType type = typeOf(source);
        Instant now = clock.instant();
        LocalDate today = LocalDate.now(clock.withZone(member.timezone()));
        YearMonth month = YearMonth.from(today);
        LocalDate from = month.atDay(1);
        LocalDate to = month.atEndOfMonth();

        return switch (source) {
            case INDICATOR_SELIC_TARGET -> resolveRate(ws, source, type, "SELIC_TARGET");
            case INDICATOR_CDI -> resolveRate(ws, source, type, "CDI");
            case INDICATOR_IPCA_12M -> resolveIpca12m(ws, source, type);
            case LEDGER_MONTH_INCOME -> {
                BigDecimal income = ledgerFigures.confirmedIncomeTotal(ws, from, to);
                yield available(
                        source,
                        type,
                        DecimalMath.formatNumber(income, ValueType.MONEY),
                        today,
                        LEDGER_SOURCE_NAME,
                        null,
                        now,
                        false);
            }
            case LEDGER_MONTH_EXPENSE -> {
                BigDecimal expense = ledgerFigures.confirmedExpenseByCategory(ws, from, to).stream()
                        .map(CategorySpending::amount)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                yield available(
                        source,
                        type,
                        DecimalMath.formatNumber(expense, ValueType.MONEY),
                        today,
                        LEDGER_SOURCE_NAME,
                        null,
                        now,
                        false);
            }
            case LEDGER_ACTIVE_BALANCE -> {
                BigDecimal balance = ledgerFigures.activeBalanceOn(ws, today);
                yield available(
                        source,
                        type,
                        DecimalMath.formatNumber(balance, ValueType.MONEY),
                        today,
                        LEDGER_SOURCE_NAME,
                        null,
                        now,
                        false);
            }
            case PLANNING_RESERVE_BALANCE -> resolveReserve(member, source, type, today, now, false);
            case PLANNING_RESERVE_MONTHLY_COST -> resolveReserve(member, source, type, today, now, true);
        };
    }

    private BindingSourceItem resolveRate(UUID ws, BindingSource source, ValueType type, String code) {
        if (!modules.isEnabled(ws, ModuleKey.INDICATORS)) {
            return unavailable(source, type, BindingSourceStatus.MODULE_OFF);
        }
        Optional<RateSnapshot> rate = indicatorRates.latest(code);
        if (rate.isEmpty()) {
            return unavailable(source, type, BindingSourceStatus.NO_DATA);
        }
        RateSnapshot snap = rate.get();
        return available(
                source,
                type,
                snap.value(),
                snap.referenceDate(),
                snap.sourceName(),
                snap.sourceUrl(),
                snap.updatedAt(),
                snap.stale());
    }

    private BindingSourceItem resolveIpca12m(UUID ws, BindingSource source, ValueType type) {
        if (!modules.isEnabled(ws, ModuleKey.INDICATORS)) {
            return unavailable(source, type, BindingSourceStatus.MODULE_OFF);
        }
        Optional<InflationSnapshot> ipca = inflationReference.latestIpca12m();
        if (ipca.isEmpty()) {
            return unavailable(source, type, BindingSourceStatus.NO_DATA);
        }
        InflationSnapshot snap = ipca.get();
        return available(
                source,
                type,
                snap.value(),
                snap.referenceDate(),
                snap.sourceName(),
                snap.sourceUrl(),
                snap.updatedAt(),
                snap.stale());
    }

    private BindingSourceItem resolveReserve(
            WorkspaceMember member,
            BindingSource source,
            ValueType type,
            LocalDate today,
            Instant now,
            boolean monthlyCost) {
        if (!modules.isEnabled(member.workspaceId(), ModuleKey.PLANNING)) {
            return unavailable(source, type, BindingSourceStatus.MODULE_OFF);
        }
        Optional<ReserveSnapshot> reserve = reserveSnapshotProvider.snapshot(member);
        if (reserve.isEmpty()) {
            return unavailable(source, type, BindingSourceStatus.NO_DATA);
        }
        BigDecimal value =
                monthlyCost ? reserve.get().averageMonthlyCost() : reserve.get().balance();
        if (value == null) {
            return unavailable(source, type, BindingSourceStatus.NO_DATA);
        }
        return available(
                source,
                type,
                DecimalMath.formatNumber(value, ValueType.MONEY),
                today,
                RESERVE_SOURCE_NAME,
                null,
                now,
                false);
    }

    private static BindingSourceItem available(
            BindingSource source,
            ValueType type,
            String value,
            @Nullable LocalDate referenceDate,
            @Nullable String sourceName,
            @Nullable String sourceUrl,
            @Nullable Instant updatedAt,
            boolean stale) {
        return new BindingSourceItem(
                source,
                type,
                BindingSourceStatus.AVAILABLE,
                value,
                referenceDate,
                sourceName,
                sourceUrl,
                updatedAt,
                stale);
    }

    private static BindingSourceItem unavailable(BindingSource source, ValueType type, BindingSourceStatus status) {
        return new BindingSourceItem(source, type, status, null, null, null, null, null, false);
    }

    private static ValueType typeOf(BindingSource source) {
        return switch (source) {
            case INDICATOR_SELIC_TARGET, INDICATOR_CDI, INDICATOR_IPCA_12M -> ValueType.PERCENT;
            case LEDGER_MONTH_INCOME,
                    LEDGER_MONTH_EXPENSE,
                    LEDGER_ACTIVE_BALANCE,
                    PLANNING_RESERVE_BALANCE,
                    PLANNING_RESERVE_MONTHLY_COST -> ValueType.MONEY;
        };
    }
}
