# Liberdade · Plano 12.1: Insumos, ficha técnica e preço sugerido — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** a primeira entrega do Plano 12.
- O projeto ganha **Insumos** (pacote e preço) e cada produto pode **Usar ficha técnica** em vez de
  digitar o custo: linhas por ficha ou por unidade, rendimento, perda e minutos de trabalho.
- O projeto ganha valor da hora, taxa do cartão e margem desejada. Os números mostram a "Taxa do
  cartão" como custo à parte, a sobra "pagando o trabalho" e, por produto, o preço sugerido com
  "Usar este preço" e a margem do preço escolhido.
- O insumo mostra o último preço da Feira da família, quando houver.
- O salvamento passa a ser por id: produtos e insumos mantêm o id (preparo para as vendas da 12.3).

**Architecture:**
- **Domínio puro** (`ventures/domain`): `RecipeCalculator` novo faz as contas da ficha e do preço
  sugerido; o `VentureCalculator` ganha a taxa do cartão e a mão de obra, e sem elas dá os mesmos
  números de hoje.
- **`ventures/internal`:** a V44 cria `venture_supplies` e `venture_recipe_lines` e põe as colunas
  novas em `ventures` e `venture_products`. Um `ProductCosting` comum ao PUT e ao simulador resolve
  o custo de cada produto. O repositório troca `clearLines` por gravação por id.
- **`markets`:** a busca de produtos da família ganha o último preço (campo opcional a mais).
- **Web:** o formulário do projeto ganha três componentes novos (`PricingSection`,
  `SuppliesSection` com `FeiraHint`, `RecipeEditor`); os números continuam vindo do simulador.

**Tech Stack:** o mesmo dos Planos 9 e 10 (Spring Boot, JdbcClient, Flyway, React, react-query,
react-intl, Vitest, MSW, Playwright). Sem dependências novas.

**Spec:** [Spec do Plano 12](../specs/2026-11-29-liberdade-plan-12-ficha-tecnica-design.md),
aprovado pelo mantenedor em 2026-12-02. Este plano cobre a 12.1: §5.1 a §5.3, §5.6, §5.7 para
insumos e produtos e a parte de produtos do §5.8. Temporada e modelo (§5.4, §5.9) ficam na 12.2;
vendas (§5.5), na 12.3. O spec é a autoridade.

## Pré-requisito de execução

Executar com o spec (PR #107) na `main`. Antes da Task 1, o implementador confere contra a `main`:
a última migração é a V43; o `FORMAT_VERSION` do `ExportService` é 11; os nomes citados abaixo
(`VentureCalculator.calculate`, `VentureRepository.clearLines`, `ProductInput`, `SimulationRequest`,
`FamilyProductView`, `PriceRepository`) existem como descritos. Diferenças vão para o relatório.

## Decisões deste plano (D1 a D10)

- **D1. Referência ao insumo:** no PUT e no simulador, a linha da ficha aponta o insumo por
  `supplyIndex` (posição, a partir de 0, na lista `supplies` do mesmo pedido). Assim um insumo novo,
  ainda sem id, já pode entrar numa ficha. Índice fora da lista → 422.
- **D2. Ids:** insumo, produto e linha aceitam `id` opcional. Com id, atualiza; sem id, insere; o
  que não veio é removido. Um id que não é deste projeto → 422 "Este item não é deste projeto.
  Recarregue a página."
- **D3. Insumo em uso:** como as linhas só alcançam insumos do próprio pedido (D1), o servidor não
  tem como receber "remover um insumo que a ficha usa". A recusa do §5.7 fica na tela: o botão de
  remover avisa "Usado em: <produtos>. Tire das fichas antes." e não remove. No banco, a FK da linha
  para o insumo é `ON DELETE RESTRICT`, e o repositório apaga linhas antes de insumos.
- **D4. Escalas:** custo unitário da ficha e mão de obra por unidade com 4 casas (`HALF_EVEN`) e as
  margens usam esse valor; a resposta mostra 2 casas. Porcentagens em texto com 1 casa, como hoje.
  `target_margin_percent` é `numeric(4,1)` (0 a 90, padrão 50), como a taxa.
- **D5. Mão de obra só com ficha:** produto com custo digitado tem mão de obra 0 (não tem
  rendimento), mas ganha preço sugerido e margem do preço a partir do custo digitado.
- **D6. Campos novos opcionais no pedido:** `hourlyRate`, `cardFeePercent`, `targetMarginPercent`
  e `supplies` podem faltar no PUT e no simulador; faltando, valem 0, 0, 50 e lista vazia. No
  produto, `costMode` faltando vale `MANUAL`; `unitVariableCost` só é exigido em `MANUAL` e é
  ignorado em `RECIPE`.
- **D7. Itens de custo** (`venture_cost_items`) continuam apagados e recriados a cada PUT
  (`clearItems`): nada aponta para eles.
- **D8. Última compra da Feira:** `FamilyProductView` ganha `lastPrice` opcional, o preço mais
  recente do produto em qualquer mercado (`observed_on desc, created_at desc, id desc`).
- **D9. "Usar" da Feira:** copia preço e, pela unidade do preço: `KG` → 1000 `G`; `L` → 1000 `ML`;
  `G` → 1 `G`; `ML` → 1 `ML`; `UN` → 1 `UN`; `DZ` → 12 `UN`. `CX` e `PCT` copiam só o preço.
- **D10. Exportação v12:** `FORMAT_VERSION` 11 → 12, com insumos, linhas e os campos novos.

## Global Constraints

- Nomes na interface: "Insumos", "Ficha técnica", "Rendimento", "Perda", "Mão de obra", "Preço
  sugerido". Nunca "receita" no sentido de preparo.
- Dinheiro `numeric(19,4)`, `BigDecimal` com `HALF_EVEN`, duas casas na resposta (ADR-0006);
  quantidades de insumo `numeric(12,3)`.
- Números saem do servidor; o navegador usa `useVentureSimulation`.
- Compatibilidade: projeto existente fica com taxa 0, mão de obra 0, sem insumos, e seus números
  ficam idênticos.
- LGPD: exportação e exclusão de conta incluem insumos e fichas. Auditoria continua `VENTURE`.
- Limites: até 10 produtos (já existe), 60 insumos por projeto, 30 linhas por ficha.
- Insumo: nome de 1 a 40 letras, único no projeto sem diferenciar maiúsculas; `kind`
  `INGREDIENT`/`PACKAGING`/`OTHER`; `unit` `G`/`ML`/`UN`; pacote > 0; preço > 0.
- Ficha: rendimento 1 a 10.000; perda 0 a 50 com 1 casa (padrão 5); minutos 0 a 10.000; linha com
  quantidade > 0 e `per` `BATCH`/`UNIT`; ficha sem linhas é recusada.
- Projeto: valor da hora ≥ 0; taxa 0 a 20 com 1 casa; margem 0 a 90 com 1 casa.
- Toda consulta filtra por `workspace_id` (ADR-0008); a versão otimista do projeto continua valendo.
- A busca da Feira segue o plano Família e o módulo Feira; recusada, a dica some. Sem endpoint novo
  e sem exceção no portão de plano.
- PT-BR na interface e nos documentos; inglês no código e nos commits. Sem nome de loja, pessoa ou
  banco em código, teste ou documento.

## Review Focus

1. **Projeto antigo salvo de novo pela tela nova:** os números não mudam e os ids dos produtos
   continuam os mesmos (teste na Task 4: `oldProjectKeepsFiguresAndIds`).
2. **Taxa + margem ≥ 100%:** sem preço sugerido, sem erro 500, e a tela explica (teste na Task 2:
   `noSuggestionWhenFeeAndMarginReachHundred`; na Task 8: `explainsWhenThereIsNoSuggestion`).
3. **Dois insumos com o mesmo nome em caixas diferentes** ("Manteiga" e "manteiga"): 422 com
   mensagem, não 500 do índice único (teste na Task 4: `duplicateSupplyNameIgnoringCaseIsRefused`).
4. **Id de produto de outro projeto ou de outra família no PUT:** 422, e nada é gravado (teste na
   Task 4: `foreignProductIdIsRefused`).
5. **Feira desligada ou plano Grátis:** a ficha funciona igual e a dica não aparece, sem aviso de
   erro na tela (teste na Task 8: `hidesTheFeiraHintWhenTheSearchIsRefused`).

---

### Task 1: V44, as tabelas e colunas novas

**Files:**
- Create: `api/src/main/resources/db/migration/V44__recipe_cost_sheet.sql`
- Modify: `api/src/test/java/br/com/liberdadefamilia/ventures/VenturesSchemaIT.java`
- Modify: `docs/data-model.md` (seção V30: acrescentar a V44)

**Interfaces:**
- Produces:
  - `ventures`: `hourly_rate numeric(19,4) not null default 0 check (>= 0)`,
    `card_fee_percent numeric(4,1) not null default 0 check (0..20)`,
    `target_margin_percent numeric(4,1) not null default 50 check (0..90)`.
  - `venture_products`: `cost_mode text not null default 'MANUAL' check in ('MANUAL','RECIPE')`,
    `recipe_yield integer check (1..10000)`, `loss_percent numeric(4,1) not null default 5 check
    (0..50)`, `labour_minutes integer not null default 0 check (0..10000)`, e
    `unique (workspace_id, id)` se ainda não houver (alvo da FK composta).
  - `venture_supplies(id uuid pk default uuidv7(), workspace_id, venture_id, name text check
    length 1..40, kind text check in (...), unit text check in ('G','ML','UN'), package_quantity
    numeric(12,3) check > 0, package_price numeric(19,4) check > 0, position integer)`, FK
    `(workspace_id, venture_id)` → `ventures` `on delete cascade`, `unique (workspace_id, id)`,
    índice único `(venture_id, lower(name))`, índice `venture_supplies_by_venture`.
  - `venture_recipe_lines(id uuid pk default uuidv7(), workspace_id, product_id, supply_id,
    quantity numeric(12,3) check > 0, per text check in ('BATCH','UNIT'), position integer)`, FK
    `(workspace_id, product_id)` → `venture_products` `on delete cascade`, FK
    `(workspace_id, supply_id)` → `venture_supplies` `on delete restrict`, índice
    `venture_recipe_lines_by_product`.
  - O insumo da linha é do mesmo projeto do produto: garantir com `venture_id` na linha e FKs
    compostas `(workspace_id, venture_id, product_id)` e `(workspace_id, venture_id, supply_id)`
    (com os `unique` compostos correspondentes), ou trigger; o implementador escolhe e o teste
    `lineWithSupplyOfAnotherProjectIsRefused` decide.

- [ ] **Step 1: Escrever os testes** em `VenturesSchemaIT`:

| Teste | Afirma |
|---|---|
| `existingProjectGetsTheDefaults` | projeto inserido sem as colunas novas lê `hourly_rate = 0`, `card_fee_percent = 0`, `target_margin_percent = 50`; produto lê `cost_mode = 'MANUAL'`, `loss_percent = 5`, `labour_minutes = 0` |
| `supplyNameIsUniqueIgnoringCase` | "Manteiga" e "manteiga" no mesmo projeto → violação; em projetos diferentes → ok |
| `lineWithSupplyOfAnotherProjectIsRefused` | linha com produto do projeto A e insumo do projeto B → violação |
| `supplyInUseCannotBeDeleted` | `delete from venture_supplies` de um insumo com linha → violação de FK |
| `deletingTheProductDeletesItsLines` | apagar o produto apaga as linhas |
| `deletingTheFamilyCascadesToSuppliesAndLines` | estende o `deletingTheFamilyCascades` existente às duas tabelas |
| `checksHoldTheLimits` | `card_fee_percent = 20.1`, `target_margin_percent = 90.1`, `loss_percent = 50.1`, `recipe_yield = 0`, `package_quantity = 0` → violação cada um |

- [ ] **Step 2: Rodar e ver falhar.** Run (em `api/`): `./gradlew test --tests '*VenturesSchemaIT'`.
  Expected: FAIL (colunas e tabelas não existem).
- [ ] **Step 3: Escrever a V44** com o que o bloco Produces descreve.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Atualizar `docs/data-model.md`** com o bloco "V44: ficha técnica (Plano 12.1)" no
  formato do bloco V30.
- [ ] **Step 6: Commit** `feat(ventures): add the supplies and recipe lines tables (v44)`.

### Task 2: `RecipeCalculator`, as contas da ficha e do preço

**Files:**
- Create: `api/src/main/java/br/com/liberdadefamilia/ventures/domain/RecipeCalculator.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/ventures/domain/RecipeLine.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/ventures/domain/RecipePer.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/ventures/domain/RecipeCalculatorTest.java`

**Interfaces:**
- Produces:
  - `enum RecipePer { BATCH, UNIT }`
  - `record RecipeLine(BigDecimal quantity, BigDecimal packageQuantity, BigDecimal packagePrice, RecipePer per)`
  - `RecipeCalculator.lineCost(RecipeLine) → BigDecimal` (sem arredondar, `MathContext(20, HALF_EVEN)`)
  - `RecipeCalculator.unitCost(List<RecipeLine> lines, int recipeYield, BigDecimal lossPercent) → BigDecimal` (escala 4, `HALF_EVEN`)
  - `RecipeCalculator.labourPerUnit(BigDecimal hourlyRate, int minutes, int recipeYield) → BigDecimal` (escala 4)
  - `RecipeCalculator.suggestedPrice(BigDecimal baseCost, BigDecimal cardFeePercent, BigDecimal targetMarginPercent) → Optional<BigDecimal>` (escala 2; vazio quando taxa + margem ≥ 100)
  - `RecipeCalculator.priceMarginPercent(BigDecimal price, BigDecimal cardFeePercent, BigDecimal baseCost) → BigDecimal` (escala 1, `HALF_EVEN`)

Dados de exemplo dos testes (os números do esboço do §5.8):
- manteiga 250 g de um pacote 500 g a 29,90 → 14,95 (BATCH)
- farinha 500 g de 1000 g a 6,00 → 3,00 (BATCH)
- chocolate 500 g de 1000 g a 44,10 → 22,05 (BATCH)
- forma 1 un de 25 un a 24,00 → 0,96 (UNIT)
- rendimento 4, perda 5%, 45 min, R$ 15/h, taxa 3%, margem 50%

- [ ] **Step 1: Escrever os testes:**

```java
@Test void lineCostIsQuantityTimesPricePerMeasure() {
    assertThat(RecipeCalculator.lineCost(line("250", "500", "29.90", BATCH))).isEqualByComparingTo("14.95");
}
@Test void unitCostAppliesLossOnlyToBatchLines() {   // 40,00 × 1,05 ÷ 4 + 0,96
    assertThat(RecipeCalculator.unitCost(sketchLines(), 4, new BigDecimal("5.0"))).isEqualTo(new BigDecimal("11.4600"));
}
@Test void labourPerUnitSplitsTheMinutesByTheYield() {   // 15 × 45 ÷ 60 ÷ 4
    assertThat(RecipeCalculator.labourPerUnit(new BigDecimal("15"), 45, 4)).isEqualTo(new BigDecimal("2.8125"));
}
@Test void suggestedPriceRoundsUpToFiftyCents() {   // 14,2725 ÷ 0,47 = 30,37 → 30,50
    assertThat(RecipeCalculator.suggestedPrice(new BigDecimal("14.2725"), new BigDecimal("3.0"), new BigDecimal("50.0")))
            .contains(new BigDecimal("30.50"));
}
@Test void suggestedPriceOnAnExactMultipleStays() {   // 10 ÷ 0,5 = 20,00
    assertThat(RecipeCalculator.suggestedPrice(new BigDecimal("10"), BigDecimal.ZERO, new BigDecimal("50.0"))).contains(new BigDecimal("20.00"));
}
@Test void noSuggestionWhenFeeAndMarginReachHundred() {
    assertThat(RecipeCalculator.suggestedPrice(BigDecimal.ONE, new BigDecimal("10.0"), new BigDecimal("90.0"))).isEmpty();
}
@Test void marginOfTheChosenPrice() {   // (29,90 × 0,97 − 14,2725) ÷ 29,90 = 49,3%
    assertThat(RecipeCalculator.priceMarginPercent(new BigDecimal("29.90"), new BigDecimal("3.0"), new BigDecimal("14.2725")))
            .isEqualTo(new BigDecimal("49.3"));
}
@Test void zeroLossAndOnlyUnitLines() { /* só UNIT: unitCost = Σ UNIT, independente do rendimento */ }
```

- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*RecipeCalculatorTest'`.
  Expected: FAIL (classe não existe).
- [ ] **Step 3: Implementar** as assinaturas acima. O arredondamento do sugerido: dividir com
  `MathContext` de 20 dígitos, multiplicar por 2, `setScale(0, CEILING)`, dividir por 2,
  `setScale(2)`.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(ventures): add the recipe calculator`.

### Task 3: `VentureCalculator` com taxa do cartão e mão de obra

**Files:**
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/domain/VentureCalculator.java`
- Modify: `.../ventures/domain/ProductLine.java`, `ProductFigures.java`, `VentureFigures.java`
- Create: `.../ventures/domain/Pricing.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/ventures/domain/VentureCalculatorTest.java`

**Interfaces:**
- Consumes: `RecipeCalculator.suggestedPrice`, `priceMarginPercent` (Task 2).
- Produces:
  - `record Pricing(BigDecimal hourlyRate, BigDecimal cardFeePercent, BigDecimal targetMarginPercent)` com `Pricing.NONE` = (0, 0, 50).
  - `record ProductLine(BigDecimal unitVariableCost, BigDecimal unitPrice, int plannedUnitsMonth, BigDecimal labourPerUnit)` e um construtor de 3 argumentos que põe `labourPerUnit = 0`.
  - `ProductFigures` ganha `BigDecimal labourPerUnit`, `@Nullable BigDecimal marginPayingLabour` (nulo quando `hourlyRate = 0`), `@Nullable BigDecimal suggestedPrice`, `BigDecimal priceMarginPercent`.
  - `VentureFigures` ganha `BigDecimal cardFee` e `@Nullable BigDecimal profitPayingLabour` (nulo quando `hourlyRate = 0`).
  - `VentureCalculator.calculate(initial, fixed, products, Pricing)`; o `calculate(initial, fixed, products)` de hoje chama este com `Pricing.NONE`.
- Contas (do §5.3): `margem = preço × (1 − taxa%) − custo`; `cardFee = receita × taxa%`;
  `plannedCost = variável + cardFee + fixo`; equilíbrio, lucro, ROI e payback usam a margem sem
  trabalho; `marginPayingLabour = margem − labourPerUnit`; `profitPayingLabour = lucro − Σ planejadas
  × labourPerUnit`; base do sugerido e da margem do preço = `custo + labourPerUnit`.

- [ ] **Step 1: Escrever os testes:**

| Teste | Afirma |
|---|---|
| `withoutFeeAndLabourFiguresAreUnchanged` | para os casos que o `VentureCalculatorTest` já tem, `calculate(..., Pricing.NONE)` devolve figuras iguais às do `calculate` de 3 argumentos, campo a campo; `cardFee = 0`, `profitPayingLabour` nulo |
| `cardFeeIsASeparateCost` | 1 produto a 30,00, custo 10,00, 100 unidades, taxa 3%, fixo 500: `plannedRevenue = 3000.00`, `cardFee = 90.00`, `plannedCost = 1590.00`, `monthlyProfit = 1410.00`, margem por unidade 19,10, equilíbrio 27 unidades |
| `labourDoesNotMoveBreakEvenButShowsTheSurplus` | o mesmo com `labourPerUnit = 2.8125` e valor da hora 15: equilíbrio 27, `marginPayingLabour = 16.2875`, `profitPayingLabour = 1128.75` |
| `suggestionAndPriceMarginPerProduct` | custo 11,46, mão de obra 2,8125, preço 29,90, taxa 3%, margem 50%: `suggestedPrice = 30.50`, `priceMarginPercent = 49.3` |
| `noSuggestionWhenFeeAndMarginReachHundred` | taxa 10% e margem 90% → `suggestedPrice` nulo, sem exceção |

- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*ventures.domain*'`. Expected: FAIL.
- [ ] **Step 3: Implementar.** Corrigir os usos dos records (serviços, `ActualVsPlanned`) para
  compilar sem mudar comportamento.
- [ ] **Step 4: Rodar e ver passar.** `./gradlew test --tests '*ventures*'`. Expected: PASS (os ITs
  existentes continuam verdes).
- [ ] **Step 5: Commit** `feat(ventures): add the card fee and labour to the figures`.

### Task 4: Insumos, fichas e salvamento por id no PUT

**Files:**
- Create: `.../ventures/internal/SupplyInput.java`, `RecipeLineInput.java`, `SupplyView.java`,
  `RecipeLineView.java`, `ProductCosting.java`, `ProductPlan.java`
- Create: `.../ventures/CostMode.java`, `SupplyKind.java`, `SupplyUnit.java` (públicos se a
  exportação precisar; senão em `internal`)
- Modify: `ProductInput.java`, `UpdateVentureRequest.java`, `ProductView.java`, `VentureView` (ou o
  record de detalhe), `StoredVenture.java`, `VentureRepository.java`, `VentureService.java`,
  `VentureValidation.java`, `FiguresView.java`, `ProductFiguresView.java`
- Modify: `api/openapi.json` (regerado)
- Test: `api/src/test/java/br/com/liberdadefamilia/ventures/VenturesIT.java`,
  `api/src/test/java/br/com/liberdadefamilia/ventures/internal/ProductCostingTest.java`

**Interfaces:**
- Consumes: `RecipeCalculator` (Task 2), `VentureCalculator.calculate(..., Pricing)` (Task 3).
- Produces:
  - `record SupplyInput(@Nullable UUID id, String name, SupplyKind kind, SupplyUnit unit, BigDecimal packageQuantity, BigDecimal packagePrice)`; schema: quantidade `^[0-9]+([.][0-9]{1,3})?$`, preço `^[0-9]+([.][0-9]{1,2})?$`.
  - `record RecipeLineInput(@Nullable UUID id, int supplyIndex, BigDecimal quantity, RecipePer per)`.
  - `ProductInput` ganha `@Nullable CostMode costMode`, `@Nullable Integer recipeYield`, `@Nullable BigDecimal lossPercent`, `@Nullable Integer labourMinutes`, `@Nullable List<RecipeLineInput> recipeLines`; `unitVariableCost` passa a `@Nullable` (D6).
  - `UpdateVentureRequest` ganha `@Nullable BigDecimal hourlyRate`, `@Nullable BigDecimal cardFeePercent`, `@Nullable BigDecimal targetMarginPercent`, `@Nullable List<SupplyInput> supplies`.
  - `record ProductPlan(CostMode costMode, @Nullable BigDecimal unitVariableCost, BigDecimal unitPrice, int plannedUnitsMonth, int recipeYield, BigDecimal lossPercent, int labourMinutes, List<RecipeLineInput> lines)`.
  - `ProductCosting.resolve(List<SupplyInput> supplies, List<ProductPlan> products, Pricing pricing) → List<ProductLine>` (custo de 4 casas em `RECIPE`, mão de obra só em `RECIPE`, D5).
  - Detalhe do projeto devolve `hourlyRate` (Money), `cardFeePercent` e `targetMarginPercent` (texto, 1 casa), `supplies: List<SupplyView(id, name, kind, unit, packageQuantity texto 3 casas, packagePrice Money)>`, e cada `ProductView` ganha `costMode`, `recipeYield`, `lossPercent`, `labourMinutes`, `recipeLines: List<RecipeLineView(id, supplyId, quantity, per)>`.
  - `FiguresView` ganha `Money cardFee`, `@Nullable Money profitPayingLabour`; `ProductFiguresView` ganha `Money unitCost`, `Money labourPerUnit`, `@Nullable Money marginPayingLabour`, `@Nullable Money suggestedPrice`, `String priceMarginPercent`.
  - `VentureRepository`: `clearItems(ws, venture)` (só itens, D7); `upsertSupply(ws, venture, @Nullable id, ...) → UUID`; `upsertProduct(...) → UUID`; `upsertRecipeLine(...) → UUID`; `deleteRecipeLinesNotIn(ws, product, Set<UUID>)`; `deleteProductsNotIn(ws, venture, Set<UUID>)`; `deleteSuppliesNotIn(ws, venture, Set<UUID>)`; `idsOf(ws, venture)` para a checagem de D2. `clearLines` sai.
  - Ordem do PUT: versão → validar → atualizar projeto → `clearItems` + itens → insumos (ids por índice) → produtos → linhas → apagar linhas, produtos e insumos que não vieram, nessa ordem.
- Mensagens de validação (pt-BR, via `VentureRejectedException.invalid`): "Até 60 insumos por
  projeto.", "Até 30 linhas por ficha técnica.", "Já existe um insumo com esse nome.", "A ficha
  técnica precisa de pelo menos um insumo.", "Esse insumo não está na lista.", "O rendimento vai de
  1 a 10.000.", "A perda vai de 0 a 50%.", "Os minutos vão de 0 a 10.000.", "A taxa do cartão vai
  de 0 a 20%.", "A margem desejada vai de 0 a 90%.", "O valor da hora não pode ser negativo.", e a
  de D2.

- [ ] **Step 1: Escrever os testes.** `ProductCostingTest` com os dados da Task 2 (custo 11,4600;
  produto `MANUAL` mantém o custo digitado e mão de obra 0). Em `VenturesIT`:

| Teste | Afirma |
|---|---|
| `recipeProductStoresTheComputedCost` | PUT com 4 insumos e o produto do esboço em `RECIPE` → `unit_variable_cost = 11.4600` no banco; a resposta traz `unitCost "11.46"`, `labourPerUnit "2.81"`, `suggestedPrice "30.50"` |
| `saveKeepsTheIds` | segundo PUT com os ids devolvidos → mesmos ids de produto, insumo e linha |
| `missingRowsAreRemoved` | PUT sem um produto e sem um insumo (e sem as linhas que o usavam) → somem do banco |
| `oldProjectKeepsFiguresAndIds` | projeto criado de modelo; PUT só com os campos de hoje (sem os novos) → figuras iguais às de antes e ids dos produtos mantidos |
| `duplicateSupplyNameIgnoringCaseIsRefused` | "Manteiga" e "manteiga" → 422 com a mensagem |
| `foreignProductIdIsRefused` | id de produto de outro projeto, e de outra família → 422; nada mudou no banco |
| `recipeWithoutLinesIsRefused` | `RECIPE` sem linhas → 422 |
| `supplyIndexOutOfRangeIsRefused` | `supplyIndex = 5` com 2 insumos → 422 |
| `limitsAreEnforced` | 61 insumos → 422; 31 linhas → 422 |
| `cardFeeShowsAsACost` | projeto com taxa 3% → `figures.cardFee` = receita × 3% |

- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*VenturesIT' --tests '*ProductCostingTest'`. Expected: FAIL.
- [ ] **Step 3: Implementar** o que o bloco Produces descreve. A auditoria continua `VENTURE` e o
  evento `VentureChanged` continua saindo.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Regerar o contrato.** `UPDATE_OPENAPI=true ./gradlew test --rerun --tests '*OpenApiDriftIT'`,
  depois `corepack pnpm --dir web gen:api`.
- [ ] **Step 6: Conferir.** `./gradlew build` e `corepack pnpm --dir web typecheck` → passam (a web
  ainda compila: os campos novos do pedido são opcionais).
- [ ] **Step 7: Commit** `feat(ventures): save supplies and recipes by id`.

### Task 5: O simulador com insumos e fichas

**Files:**
- Modify: `.../ventures/internal/SimulationRequest.java`, `SimulationService.java`
- Modify: `api/openapi.json`, `web/src/shared/api/schema.ts` (regerados)
- Test: `api/src/test/java/br/com/liberdadefamilia/ventures/SimulationIT.java`

**Interfaces:**
- Consumes: `SupplyInput`, `RecipeLineInput`, `ProductPlan`, `ProductCosting.resolve` (Task 4).
- Produces: `SimulationRequest` ganha `@Nullable BigDecimal hourlyRate`, `@Nullable BigDecimal
  cardFeePercent`, `@Nullable BigDecimal targetMarginPercent`, `@Nullable List<SupplyInput>
  supplies` (ids ignorados); `SimulationProduct` ganha os mesmos campos de ficha do `ProductInput`
  e `unitVariableCost` `@Nullable` (D6). A resposta é o `FiguresView` da Task 4.

- [ ] **Step 1: Escrever os testes** em `SimulationIT`: `simulatesARecipeProduct` (mesmos números
  de `recipeProductStoresTheComputedCost`, sem gravar nada: contar linhas de `venture_supplies`
  antes e depois); `simulationValidatesLikeTheSave` (`RECIPE` sem linhas → 422);
  `oldRequestStillWorks` (pedido só com os campos de hoje → mesmas figuras de antes).
- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*SimulationIT'`. Expected: FAIL.
- [ ] **Step 3: Implementar** reaproveitando `VentureValidation` e `ProductCosting`.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Regerar o contrato** como na Task 4, Step 5.
- [ ] **Step 6: Commit** `feat(ventures): simulate supplies and recipes`.

### Task 6: Exportação v12 e exclusão

**Files:**
- Create: `.../ventures/ExportedVentureSupply.java`, `ExportedRecipeLine.java`
- Modify: `.../ventures/ExportedVenture.java`, `ExportedVentureProduct.java`,
  `.../ventures/internal/JdbcVenturesExport.java`,
  `.../privacy/internal/ExportService.java` (JSON e CSV; `FORMAT_VERSION` 12)
- Test: `api/src/test/java/br/com/liberdadefamilia/privacy/VentureExportIT.java`,
  `AccountDeletionIT.java`, `FamilyDeletionIT.java`

**Interfaces:**
- Consumes: as tabelas da Task 1.
- Produces:
  - `record ExportedVentureSupply(UUID id, String name, String kind, String unit, BigDecimal packageQuantity, Money packagePrice, int position)`.
  - `record ExportedRecipeLine(UUID supplyId, BigDecimal quantity, String per, int position)`.
  - `ExportedVenture` ganha `Money hourlyRate`, `BigDecimal cardFeePercent`, `BigDecimal targetMarginPercent`, `List<ExportedVentureSupply> supplies`.
  - `ExportedVentureProduct` ganha `String costMode`, `@Nullable Integer recipeYield`, `BigDecimal lossPercent`, `int labourMinutes`, `List<ExportedRecipeLine> recipeLines`.
  - CSV: arquivo novo `projetos_insumos.csv` (`projeto, nome, tipo, unidade, pacote, preco, moeda`) e `projetos_fichas.csv` (`projeto, produto, insumo, quantidade, por`), com rótulos pt-BR em `Labels` (Ingrediente, Embalagem, Outro; por ficha, por unidade).

- [ ] **Step 1: Escrever os testes:** `exportCarriesSuppliesAndRecipes` (JSON com `formatVersion
  12`, os insumos e as linhas do projeto do esboço, e os dois CSVs com cabeçalho e uma linha
  conferida); em `AccountDeletionIT` e `FamilyDeletionIT`, afirmar que `venture_supplies` e
  `venture_recipe_lines` da família ficam vazias depois da exclusão.
- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*VentureExportIT' --tests '*DeletionIT'`. Expected: FAIL.
- [ ] **Step 3: Implementar.** A exclusão já vem pelo cascade da V44; se o projeto for apagado por
  outro caminho que não o cascade, apagar linhas e insumos antes.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(privacy): export supplies and recipes (format 12)`.

### Task 7: O último preço na busca de produtos da Feira

**Files:**
- Modify: `.../markets/internal/MarketViews.java` (`FamilyProductView`), `PriceRepository.java`,
  `MarketPricesService.java`
- Modify: `api/openapi.json`, `web/src/shared/api/schema.ts` (regerados)
- Test: o IT da busca de produtos (`api/src/test/java/br/com/liberdadefamilia/markets/…`; o
  implementador acha o que cobre `GET /markets/products`)

**Interfaces:**
- Produces:
  - `record LastPriceView(String unitPrice, ProductUnit unit, LocalDate observedOn, @Nullable String marketName)` (preço em texto com 4 casas, como `ProductPriceView`).
  - `FamilyProductView(UUID id, String name, String unit, @Nullable String gtin, @Nullable LastPriceView lastPrice)`.
  - `PriceRepository.latestOverall(UUID workspaceId, Collection<UUID> productIds) → Map<UUID, LatestPrice>`, uma consulta com `distinct on (product_id)`, ordem de D8, `MARKET_NAME` e `MARKET_JOIN` existentes.

- [ ] **Step 1: Escrever os testes:** `productsCarryTheLatestPrice` (dois preços em mercados e dias
  diferentes → vem o mais recente, com mercado e data); `productWithoutPriceHasNoLastPrice`;
  `latestPriceStaysInTheFamily` (preço do mesmo produto em outra família não aparece).
- [ ] **Step 2: Rodar e ver falhar.** Expected: FAIL.
- [ ] **Step 3: Implementar.** Quem já usa `FamilyProductView` (`ProductPicker`, `useReceipts`) não
  muda.
- [ ] **Step 4: Rodar e ver passar.** Expected: PASS.
- [ ] **Step 5: Regerar o contrato** como na Task 4, Step 5; `corepack pnpm --dir web typecheck` → passa.
- [ ] **Step 6: Commit** `feat(markets): add the latest price to the family products search`.

### Task 8: Web: preço e trabalho, insumos com a Feira e a ficha técnica

**Files:**
- Modify: `web/src/features/ventures/useVentureSimulation.ts` (+ `.test.ts`)
- Modify: `web/src/features/ventures/VentureForm.tsx` (+ `.test.tsx`)
- Create: `web/src/features/ventures/PricingSection.tsx`, `SuppliesSection.tsx`, `FeiraHint.tsx`,
  `RecipeEditor.tsx`, `supplyUnits.ts` (cada um com `.test.tsx`/`.test.ts`)
- Modify: `web/src/features/ventures/messages.pt-BR.ts`, `web/src/mocks/handlers.ts`,
  `web/src/mocks/data.ts`

**Interfaces:**
- Consumes: os tipos regerados (`SupplyInput`, `RecipeLineInput`, `ProductInput`, `SupplyView`,
  `ProductFiguresView`, `FamilyProductView.lastPrice`); `getFamilyProducts` e `marketsKeys.products`
  de `shared/api/markets.ts`.
- Produces:
  - `DraftSupply{key, id, name, kind, unit, packageQuantity, packagePrice}` (textos digitados).
  - `DraftRecipeLine{key, id, supplyKey, quantity, per}` (aponta o insumo pela `key` do rascunho).
  - `DraftProduct` ganha `costMode, recipeYield, lossPercent, labourMinutes, recipeLines`.
  - `VentureDraft` ganha `hourlyRate, cardFeePercent, targetMarginPercent, supplies`.
  - `buildSimulationRequest(draft)` e o pedido do PUT traduzem `supplyKey` em `supplyIndex` (posição
    entre os insumos legíveis; linha cujo insumo não é legível sai do pedido, como as linhas
    ilegíveis de hoje).
  - `supplyUnits.ts`: `toMeasure(quantity: string, typed: 'kg' | 'g' | 'l' | 'ml' | 'un') → {unit, quantity}` (kg → g × 1000, L → ml × 1000, só na tela, §5.1) e `fromFeira(lastPrice) → {unit?, packageQuantity?, packagePrice}` (D9).
  - `FeiraHint({workspace, name, onUse})`: busca com nome de 3+ letras, espera 400 ms, `retry: false`; mostra "Na Feira: R$ X em <mercado>, <data>" e "Usar" para o primeiro produto com `lastPrice`; omite mercado ou data que faltarem; em erro ou sem resultado não mostra nada.
- Copy (pt-BR): seções "Preço e trabalho" ("Valor da sua hora", "Taxa do cartão", "Margem
  desejada"), "Insumos" ("Ingrediente", "Embalagem", "Outro"; "Pacote", "Preço do pacote"), no
  produto "Digitar custo" / "Usar ficha técnica", "Rendimento", "Perda", "Minutos de trabalho",
  "por ficha" / "por unidade", "Custo da unidade", "Mão de obra por unidade", "Preço sugerido
  (<margem>% + cartão <taxa>%)", "Usar este preço", "Seu preço R$ X → margem Y%", e sem sugestão:
  "Sem preço sugerido: taxa do cartão e margem somam 100% ou mais." Remover insumo em uso: "Usado
  em: <produtos>. Tire das fichas antes."

- [ ] **Step 1: Escrever os testes:**

| Teste | Afirma |
|---|---|
| `buildsSupplyIndexFromTheDraftKeys` (`useVentureSimulation.test.ts`) | 2 insumos e uma linha que aponta o segundo → `supplyIndex: 1`; insumo ilegível antes dele → `supplyIndex: 0` |
| `convertsKilosAndLitres` (`supplyUnits.test.ts`) | "1" kg → `G`, "1000"; "1,5" L → `ML`, "1500" |
| `mapsTheFeiraUnit` | `KG` → 1000 g; `DZ` → 12 un; `PCT` → só o preço |
| `showsTheSuggestionAndUsesIt` (`RecipeEditor.test.tsx`) | com figuras do MSW (`suggestedPrice "30.50"`), clicar "Usar este preço" põe "30,50" no campo de preço |
| `explainsWhenThereIsNoSuggestion` | `suggestedPrice` nulo → a frase de "Sem preço sugerido" |
| `showsTheFeiraHintAndUsesIt` (`FeiraHint.test.tsx`) | MSW devolve manteiga com `lastPrice` 59,80 o kg → "Na Feira: R$ 59,80 em <mercado do mock>, <data>"; "Usar" preenche preço 59,80, `G`, 1000 |
| `hidesTheFeiraHintWhenTheSearchIsRefused` | MSW responde 403 → nada aparece, nenhum alerta |
| `refusesToRemoveASupplyInUse` (`SuppliesSection.test.tsx`) | insumo usado por "Chocotone" → aviso "Usado em: Chocotone…" e o insumo continua |
| `savesRecipeProduct` (`VentureForm.test.tsx`) | o PUT enviado ao MSW leva `supplies`, `costMode: 'RECIPE'` e as linhas com `supplyIndex` |
| `existingProjectFormIsUnchanged` | projeto do mock sem insumos abre com "Digitar custo" em todos os produtos e taxa 0 |

- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- src/features/ventures`. Expected: FAIL.
- [ ] **Step 3: Implementar.** `VentureForm` só monta as seções novas e passa o rascunho; a lógica
  fica nos componentes novos. MSW: o handler de simulação devolve os campos novos do
  `ProductFiguresView`, e `data.ts` ganha um projeto com ficha.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Conferir.** `corepack pnpm --dir web typecheck`, `lint`, `format:check` e `test` → passam.
- [ ] **Step 6: Commit** `feat(ventures): edit supplies, recipes and pricing in the project form`.

### Task 9: Números e "Como calculamos" com as contas novas

**Files:**
- Modify: `web/src/features/ventures/FiguresPanel.tsx`, `HowWeCalculate.tsx`, `figuresText.ts`,
  `messages.pt-BR.ts` (+ testes de cada um)

**Interfaces:**
- Consumes: `FiguresView.cardFee`, `profitPayingLabour`; `ProductFiguresView.unitCost`,
  `labourPerUnit`, `marginPayingLabour` (Task 4).

- [ ] **Step 1: Escrever os testes:** `showsTheCardFeeAsACost` (taxa > 0 → linha "Taxa do cartão"
  com o valor; taxa 0 → linha some); `showsThePayingLabourSurplus` (com `profitPayingLabour` →
  "Pagando o seu trabalho, sobra R$ X por mês" e por unidade em cada produto; nulo → some);
  `howWeCalculateExplainsTheRecipe` (o texto cita rendimento, perda só nos insumos por ficha, mão de
  obra, taxa como custo à parte e a despesa da maquininha marcada no projeto, em linguagem simples).
- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- src/features/ventures`. Expected: FAIL.
- [ ] **Step 3: Implementar.**
- [ ] **Step 4: Rodar e ver passar.** Expected: PASS.
- [ ] **Step 5: Commit** `feat(ventures): explain the card fee, labour and recipe in the figures`.

### Task 10: E2E da ficha técnica

**Files:**
- Modify: `web/e2e/ventures.spec.ts`

- [ ] **Step 1: Escrever** `recipeProductSuggestsAPriceAndSaves`: criar projeto em branco; em
  "Preço e trabalho", hora 15, taxa 3, margem 50; criar os quatro insumos da Task 2; produto com
  "Usar ficha técnica", três linhas por ficha e a forma por unidade, rendimento 4, perda 5, 45 min;
  ver "Custo da unidade R$ 11,46", "Mão de obra por unidade R$ 2,81", "Preço sugerido … R$ 30,50";
  "Usar este preço"; salvar; recarregar; os valores e a ficha continuam. A Feira não é usada (o e2e
  não depende de preço registrado).
- [ ] **Step 2: Conferir localmente o que dá:** `corepack pnpm --dir web typecheck` e `lint` →
  passam. O e2e roda só no CI.
- [ ] **Step 3: Conferir tudo.** `./gradlew build` em `api/`; em `web/`, `typecheck`, `lint`,
  `format:check`, `test`, `build` e `check:chunks` → passam.
- [ ] **Step 4: Commit** `test(e2e): cover the recipe cost sheet`.
