package br.com.liberdadefamilia.ventures.internal;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.ventures.domain.Pricing;
import br.com.liberdadefamilia.ventures.domain.ProductLine;
import br.com.liberdadefamilia.ventures.domain.RecipePer;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProductCostingTest {

    private static SupplyInput supply(String name, String quantity, String price) {
        return new SupplyInput(
                null,
                name,
                SupplyKind.INGREDIENT,
                SupplyUnit.G,
                new BigDecimal(quantity),
                new BigDecimal(price));
    }

    @Test
    void resolvesRecipeCostAndLabourWhileManualKeepsTypedCostAndZeroLabour() {
        List<SupplyInput> supplies = List.of(
                supply("Manteiga", "500", "29.90"),
                supply("Farinha", "1000", "6.00"),
                supply("Chocolate", "1000", "44.10"),
                new SupplyInput(
                        null,
                        "Forma 250 g",
                        SupplyKind.PACKAGING,
                        SupplyUnit.UN,
                        new BigDecimal("25"),
                        new BigDecimal("24.00")));
        ProductPlan recipe = new ProductPlan(
                CostMode.RECIPE,
                new BigDecimal("99.99"),
                new BigDecimal("29.90"),
                10,
                4,
                new BigDecimal("5.0"),
                45,
                List.of(
                        new RecipeLineInput(null, 0, new BigDecimal("250"), RecipePer.BATCH),
                        new RecipeLineInput(null, 1, new BigDecimal("500"), RecipePer.BATCH),
                        new RecipeLineInput(null, 2, new BigDecimal("500"), RecipePer.BATCH),
                        new RecipeLineInput(null, 3, new BigDecimal("1"), RecipePer.UNIT)));
        ProductPlan manual = new ProductPlan(
                CostMode.MANUAL,
                new BigDecimal("1.80"),
                new BigDecimal("4.50"),
                300,
                4,
                new BigDecimal("5.0"),
                45,
                List.of());
        Pricing pricing = new Pricing(new BigDecimal("15"), new BigDecimal("3.0"), new BigDecimal("50.0"));

        List<ProductLine> resolved = ProductCosting.resolve(supplies, List.of(recipe, manual), pricing);

        assertThat(resolved).hasSize(2);
        assertThat(resolved.get(0).unitVariableCost()).isEqualTo(new BigDecimal("11.4600"));
        assertThat(resolved.get(0).labourPerUnit()).isEqualTo(new BigDecimal("2.8125"));
        assertThat(resolved.get(1).unitVariableCost()).isEqualTo(new BigDecimal("1.80"));
        assertThat(resolved.get(1).labourPerUnit()).isEqualByComparingTo(BigDecimal.ZERO);
    }
}
