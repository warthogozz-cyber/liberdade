package br.com.liberdadefamilia.ventures.internal;

import br.com.liberdadefamilia.ventures.domain.Pricing;
import br.com.liberdadefamilia.ventures.domain.ProductLine;
import br.com.liberdadefamilia.ventures.domain.RecipeCalculator;
import br.com.liberdadefamilia.ventures.domain.RecipeLine;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Resolves each validated product plan into a {@link ProductLine} with unit cost and labour per unit. */
final class ProductCosting {

    private ProductCosting() {}

    static List<ProductLine> resolve(List<SupplyInput> supplies, List<ProductPlan> products, Pricing pricing) {
        List<ProductLine> lines = new ArrayList<>(products.size());
        for (ProductPlan product : products) {
            if (product.costMode() == CostMode.RECIPE) {
                List<RecipeLine> recipeLines = product.lines().stream()
                        .map(line -> {
                            SupplyInput supply = supplies.get(line.supplyIndex());
                            return new RecipeLine(
                                    line.quantity(), supply.packageQuantity(), supply.packagePrice(), line.per());
                        })
                        .toList();
                BigDecimal unitCost =
                        RecipeCalculator.unitCost(recipeLines, product.recipeYield(), product.lossPercent());
                BigDecimal labour = RecipeCalculator.labourPerUnit(
                        pricing.hourlyRate(), product.labourMinutes(), product.recipeYield());
                lines.add(new ProductLine(unitCost, product.unitPrice(), product.plannedUnitsMonth(), labour));
            } else {
                BigDecimal manualCost =
                        product.unitVariableCost() == null ? BigDecimal.ZERO : product.unitVariableCost();
                lines.add(
                        new ProductLine(manualCost, product.unitPrice(), product.plannedUnitsMonth(), BigDecimal.ZERO));
            }
        }
        return lines;
    }
}
