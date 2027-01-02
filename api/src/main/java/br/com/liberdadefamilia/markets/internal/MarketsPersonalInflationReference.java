package br.com.liberdadefamilia.markets.internal;

import br.com.liberdadefamilia.billing.PlanKey;
import br.com.liberdadefamilia.billing.Plans;
import br.com.liberdadefamilia.markets.PersonalInflationReference;
import br.com.liberdadefamilia.markets.PersonalInflationSnapshot;
import br.com.liberdadefamilia.markets.domain.BasketInflationCalculator;
import br.com.liberdadefamilia.workspace.ModuleKey;
import br.com.liberdadefamilia.workspace.Modules;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Exposes the family's 12-month personal basket variation to other modules such as {@code learn}, enforcing the
 * {@code markets} module flag and the {@code FAMILY} plan gate (open while billing is disabled).
 */
@Service
class MarketsPersonalInflationReference implements PersonalInflationReference {

    private static final String WINDOW_12M = "12m";

    private final Modules modules;
    private final Plans plans;
    private final BasketInflationService basketInflation;

    MarketsPersonalInflationReference(Modules modules, Plans plans, BasketInflationService basketInflation) {
        this.modules = modules;
        this.plans = plans;
        this.basketInflation = basketInflation;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PersonalInflationSnapshot> latest12m(UUID workspaceId) {
        if (!modules.isEnabled(workspaceId, ModuleKey.MARKETS)) {
            return Optional.empty();
        }
        if (plans.legalSetEnabled() && plans.current(workspaceId).key().compareTo(PlanKey.FAMILY) < 0) {
            return Optional.empty();
        }
        BasketInflationCalculator.Result result = basketInflation.compute12m(workspaceId);
        if (result.status() != BasketInflationCalculator.Status.OK || result.personalVariationPercent() == null) {
            return Optional.empty();
        }
        return Optional.of(new PersonalInflationSnapshot(
                result.personalVariationPercent().toPlainString(), WINDOW_12M, result.comparableCount()));
    }
}
