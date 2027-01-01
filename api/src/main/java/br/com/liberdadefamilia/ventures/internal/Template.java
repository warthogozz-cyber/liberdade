package br.com.liberdadefamilia.ventures.internal;

import br.com.liberdadefamilia.ventures.domain.PeriodKind;
import br.com.liberdadefamilia.ventures.domain.VentureType;
import java.math.BigDecimal;
import java.time.MonthDay;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** A ready-made project model with example values, optional season/pricing/supplies and steps. */
public record Template(
        String key,
        String name,
        VentureType type,
        PeriodKind periodKind,
        @Nullable MonthDay seasonStart,
        @Nullable MonthDay seasonEnd,
        BigDecimal hourlyRate,
        BigDecimal cardFeePercent,
        BigDecimal targetMarginPercent,
        List<TemplateSupply> supplies,
        List<TemplateItem> initial,
        List<TemplateItem> fixed,
        List<TemplateProduct> products,
        List<String> steps) {

    public Template(
            String key,
            String name,
            VentureType type,
            List<TemplateItem> initial,
            List<TemplateItem> fixed,
            List<TemplateProduct> products,
            List<String> steps) {
        this(
                key,
                name,
                type,
                PeriodKind.MONTHLY,
                null,
                null,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                VentureValidation.DEFAULT_TARGET_MARGIN_PERCENT,
                List.of(),
                initial,
                fixed,
                products,
                steps);
    }

    public Template {
        supplies = List.copyOf(supplies);
        initial = List.copyOf(initial);
        fixed = List.copyOf(fixed);
        products = List.copyOf(products);
        steps = List.copyOf(steps);
    }
}
