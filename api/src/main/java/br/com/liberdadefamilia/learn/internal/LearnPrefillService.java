package br.com.liberdadefamilia.learn.internal;

import br.com.liberdadefamilia.indicators.IndicatorRates;
import br.com.liberdadefamilia.indicators.InflationReference;
import br.com.liberdadefamilia.indicators.InflationSnapshot;
import br.com.liberdadefamilia.indicators.RateSnapshot;
import br.com.liberdadefamilia.learn.internal.LearnViews.LearnPrefillView;
import br.com.liberdadefamilia.learn.internal.LearnViews.PrefillPersonalInflation;
import br.com.liberdadefamilia.learn.internal.LearnViews.PrefillRateItem;
import br.com.liberdadefamilia.learn.internal.LearnViews.PrefillRates;
import br.com.liberdadefamilia.learn.internal.LearnViews.PrefillReserve;
import br.com.liberdadefamilia.markets.PersonalInflationReference;
import br.com.liberdadefamilia.planning.ReserveSnapshotProvider;
import br.com.liberdadefamilia.workspace.ModuleKey;
import br.com.liberdadefamilia.workspace.Modules;
import br.com.liberdadefamilia.workspace.Role;
import br.com.liberdadefamilia.workspace.WorkspaceMember;
import java.math.RoundingMode;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Builds optional read-only prefill data for the simulators, enforcing double YOUTH isolation for the family's
 * emergency reserve and delegating plan-gated personal basket inflation to {@code markets}.
 */
@Service
class LearnPrefillService {

    private final Modules modules;
    private final IndicatorRates indicatorRates;
    private final InflationReference inflationReference;
    private final ReserveSnapshotProvider reserveProvider;
    private final PersonalInflationReference personalInflationReference;

    LearnPrefillService(
            Modules modules,
            IndicatorRates indicatorRates,
            InflationReference inflationReference,
            ReserveSnapshotProvider reserveProvider,
            PersonalInflationReference personalInflationReference) {
        this.modules = modules;
        this.indicatorRates = indicatorRates;
        this.inflationReference = inflationReference;
        this.reserveProvider = reserveProvider;
        this.personalInflationReference = personalInflationReference;
    }

    @Transactional(readOnly = true)
    LearnPrefillView prefill(WorkspaceMember member) {
        PrefillRates rates = modules.isEnabled(member.workspaceId(), ModuleKey.INDICATORS) ? loadRates() : null;
        // Double YOUTH guard (D4): checked here before calling ReserveSnapshotProvider, which also enforces it.
        PrefillReserve reserve =
                member.role() != Role.YOUTH && modules.isEnabled(member.workspaceId(), ModuleKey.PLANNING)
                        ? loadReserve(member)
                        : null;
        PrefillPersonalInflation personalInflation = modules.isEnabled(member.workspaceId(), ModuleKey.MARKETS)
                ? loadPersonalInflation(member.workspaceId())
                : null;
        return new LearnPrefillView(rates, reserve, personalInflation);
    }

    private @Nullable PrefillRates loadRates() {
        PrefillRateItem selic = indicatorRates
                .latest("SELIC_TARGET")
                .map(LearnPrefillService::toItem)
                .orElse(null);
        PrefillRateItem cdi =
                indicatorRates.latest("CDI").map(LearnPrefillService::toItem).orElse(null);
        PrefillRateItem ipca = inflationReference
                .latestIpca12m()
                .map(LearnPrefillService::toItem)
                .orElse(null);
        if (selic == null && cdi == null && ipca == null) {
            return null;
        }
        return new PrefillRates(selic, cdi, ipca);
    }

    private @Nullable PrefillReserve loadReserve(WorkspaceMember member) {
        return reserveProvider
                .snapshot(member)
                .map(s -> new PrefillReserve(
                        s.averageMonthlyCost() == null
                                ? null
                                : s.averageMonthlyCost()
                                        .setScale(2, RoundingMode.HALF_EVEN)
                                        .toPlainString(),
                        s.costSource(),
                        s.balance().setScale(2, RoundingMode.HALF_EVEN).toPlainString(),
                        s.targetMonths(),
                        s.currency()))
                .orElse(null);
    }

    private @Nullable PrefillPersonalInflation loadPersonalInflation(UUID workspaceId) {
        return personalInflationReference
                .latest12m(workspaceId)
                .map(s -> new PrefillPersonalInflation(s.percent(), s.windowLabel(), s.sampleSize()))
                .orElse(null);
    }

    private static PrefillRateItem toItem(RateSnapshot s) {
        return new PrefillRateItem(
                s.value(), s.referenceDate(), s.sourceName(), s.sourceUrl(), s.updatedAt(), s.stale());
    }

    private static PrefillRateItem toItem(InflationSnapshot s) {
        return new PrefillRateItem(
                s.value(), s.referenceDate(), s.sourceName(), s.sourceUrl(), s.updatedAt(), s.stale());
    }
}
