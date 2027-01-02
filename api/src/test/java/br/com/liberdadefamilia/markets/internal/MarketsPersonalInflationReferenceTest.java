package br.com.liberdadefamilia.markets.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.liberdadefamilia.billing.PlanKey;
import br.com.liberdadefamilia.billing.PlanView;
import br.com.liberdadefamilia.billing.Plans;
import br.com.liberdadefamilia.markets.PersonalInflationSnapshot;
import br.com.liberdadefamilia.markets.domain.BasketInflationCalculator;
import br.com.liberdadefamilia.workspace.ModuleKey;
import br.com.liberdadefamilia.workspace.Modules;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MarketsPersonalInflationReferenceTest {

    private static final Instant ENDS = Instant.parse("2027-01-01T00:00:00Z");

    private final Modules modules = mock(Modules.class);
    private final Plans plans = mock(Plans.class);
    private final BasketInflationService basketInflation = mock(BasketInflationService.class);
    private final MarketsPersonalInflationReference reference =
            new MarketsPersonalInflationReference(modules, plans, basketInflation);
    private final UUID ws = UUID.randomUUID();

    @Test
    void returnsEmptyWhenMarketsDisabled() {
        when(modules.isEnabled(ws, ModuleKey.MARKETS)).thenReturn(false);

        assertThat(reference.latest12m(ws)).isEmpty();
        verifyNoInteractions(plans, basketInflation);
    }

    @Test
    void returnsEmptyOnFreePlanWhenBillingEnabled() {
        when(modules.isEnabled(ws, ModuleKey.MARKETS)).thenReturn(true);
        when(plans.legalSetEnabled()).thenReturn(true);
        when(plans.current(ws)).thenReturn(new PlanView(PlanKey.FREE, null, false));

        assertThat(reference.latest12m(ws)).isEmpty();
        verifyNoInteractions(basketInflation);
    }

    @Test
    void returnsSnapshotOnFamilyPlanWhenBillingEnabled() {
        when(modules.isEnabled(ws, ModuleKey.MARKETS)).thenReturn(true);
        when(plans.legalSetEnabled()).thenReturn(true);
        when(plans.current(ws)).thenReturn(new PlanView(PlanKey.FAMILY, ENDS, true));
        when(basketInflation.compute12m(ws))
                .thenReturn(new BasketInflationCalculator.Result(
                        BasketInflationCalculator.Status.OK,
                        BasketInflationCalculator.EQUAL_WEIGHT_MEAN,
                        new BigDecimal("6.10"),
                        5,
                        BasketInflationCalculator.MIN_COMPARABLE_PRODUCTS,
                        0,
                        0,
                        List.of()));

        assertThat(reference.latest12m(ws)).contains(new PersonalInflationSnapshot("6.10", "12m", 5));
    }

    @Test
    void returnsSnapshotOnFreePlanWhenBillingDisabled() {
        when(modules.isEnabled(ws, ModuleKey.MARKETS)).thenReturn(true);
        when(plans.legalSetEnabled()).thenReturn(false);
        when(basketInflation.compute12m(ws))
                .thenReturn(new BasketInflationCalculator.Result(
                        BasketInflationCalculator.Status.OK,
                        BasketInflationCalculator.EQUAL_WEIGHT_MEAN,
                        new BigDecimal("-2.50"),
                        3,
                        BasketInflationCalculator.MIN_COMPARABLE_PRODUCTS,
                        0,
                        0,
                        List.of()));

        assertThat(reference.latest12m(ws)).contains(new PersonalInflationSnapshot("-2.50", "12m", 3));
    }

    @Test
    void returnsEmptyWhenBasketHasInsufficientData() {
        when(modules.isEnabled(ws, ModuleKey.MARKETS)).thenReturn(true);
        when(plans.legalSetEnabled()).thenReturn(false);
        when(basketInflation.compute12m(ws))
                .thenReturn(new BasketInflationCalculator.Result(
                        BasketInflationCalculator.Status.INSUFFICIENT_DATA,
                        null,
                        null,
                        2,
                        BasketInflationCalculator.MIN_COMPARABLE_PRODUCTS,
                        1,
                        0,
                        List.of()));

        assertThat(reference.latest12m(ws)).isEmpty();
    }
}
