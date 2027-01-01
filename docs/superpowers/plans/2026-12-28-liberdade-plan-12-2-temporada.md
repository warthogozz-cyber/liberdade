# Liberdade · Plano 12.2: Temporada e modelo "Doces de Natal" — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** a segunda entrega do Plano 12.

- O projeto passa a ter período **Mensal** (padrão, como hoje) ou **Temporada**, com data de início e
  data de fim (até 366 dias entre elas).
- Em **Temporada**, a venda planejada (`plannedUnits`, aceitando o alias `plannedUnitsMonth` na
  entrada por uma versão) é da temporada inteira, os itens `FIXED_MONTHLY` são "Custos fixos da
  temporada", o equilíbrio inclui investimento + custos fixos, a tela mostra "Sobra da temporada",
  investimento por unidade, retorno na temporada, "Se paga na unidade N" / "Não se paga nesta
  temporada" e os cenários de 50%, 100% e 150% vindos do servidor.
- O **Real × planejado** da temporada soma tudo desde antes da temporada (compras pré-temporada) até
  `season_ends_on` (ou `closedOn`, se vier antes), mostra o planejado numa única linha total e deixa
  as linhas mensais com o real de cada mês e o planejado vazio.
- O catálogo ganha o modelo **"Doces de Natal"** (`food-christmas`, trilha Culinária, `VentureType.FOOD`,
  `SEASON` de 1/11 a 24/12), com insumos de exemplo, ficha de `"Chocotone 250 g"` e passos curtos,
  resultando em equilíbrio exato de 19 unidades.

**Architecture:**

- **Domínio puro** (`ventures/domain`): `PeriodKind` novo; `VentureCalculator` ganha a sobrecarga com
  `PeriodKind` (`MONTHLY` mantém os números idênticos); `ActualVsPlanned` ganha o cálculo de janela
  e total único de temporada.
- **`ventures/internal`:** a V45 adiciona `period_kind`, `season_starts_on` e `season_ends_on` em
  `ventures`. A API expõe `plannedUnits` e mantém fallback de entrada para `plannedUnitsMonth`.
  `TemplateCatalog` ganha `food-christmas` usando a infraestrutura de insumos/fichas da 12.1.
- **`ledger`:** `LedgerFigures` ganha `ventureMonthsUntil` para cortar a temporada exatamente em
  `season_ends_on` (ou `closedOn`), sem vazar lançamentos do fim do mesmo mês.
- **Web:** `VentureForm` ganha seletor de período e datas; `FiguresPanel`, `HowWeCalculate`,
  `RealPaybackCards`, `MonthsTable`, `VenturesListPage`, `StartPage` e `NewVentureSheet` adaptam os
  rótulos para temporada e exibem o simulador 50% / 100% / 150% via servidor.

**Tech Stack:** o mesmo dos Planos 9, 10 e 12.1 (Spring Boot, JdbcClient, Flyway, React,
react-query, react-intl, Vitest, MSW, Playwright). Sem dependências novas.

**Spec:** [Spec do Plano 12](../specs/2026-11-29-liberdade-plan-12-ficha-tecnica-design.md),
aprovado pelo mantenedor em 2026-12-02. Este plano cobre a 12.2: §5.4 e §5.9 (e os ajustes de
temporada do §5.8). Insumos/fichas/preço sugerido (§5.1 a §5.3, §5.6, §5.7) são da 12.1; vendas por
produto (§5.5), da 12.3. O spec é a autoridade.

## Pré-requisito de execução

Executar **somente depois** que o [Plano 12.1](2026-12-02-liberdade-plan-12-1-ficha-tecnica.md)
estiver na `main` (sequência: 12.1 = `V44__recipe_cost_sheet.sql` e `FORMAT_VERSION` `11 → 12`;
**12.2 = `V45__venture_season.sql` e `FORMAT_VERSION` `12 → 13`**; 12.3 =
`V46__transaction_venture_product.sql` e `FORMAT_VERSION` `13 → 14`). Antes da Task 1, conferir
contra a `main`:

- a última migração é a `V44__recipe_cost_sheet.sql`;
- `ExportService.FORMAT_VERSION` é `12`;
- `VentureCalculator.calculate(..., Pricing)`, `ProductCosting`, `SupplyInput`, `RecipeLineInput`,
  `VentureRepository.upsertSupply`/`upsertProduct`/`upsertRecipeLine` e `TemplateCatalog` existem
  conforme entregues pela 12.1. Diferenças vão para o relatório.

> **Nota sobre `VentureType`:** o enum existente no código é `VentureType.FOOD` (trilha `"food"`,
> rótulo PT-BR `"Culinária"`), não existe `CULTURE`. `food-christmas` usa `VentureType.FOOD`.

## Decisões deste plano (D1 a D10)

- **D1. Limite de 366 dias:** no banco, `season_ends_on >= season_starts_on AND (season_ends_on -
season_starts_on) <= 366`; no Java, `ChronoUnit.DAYS.between(startsOn, endsOn) <= 366`.
  Literalmente "no máximo 366 dias entre elas" (§5.4): 366 dias é aceito e 367 dias é recusado com 422.
- **D2. `plannedUnits` e compatibilidade por uma versão:** a coluna do banco continua
  `venture_products.planned_units_month` (sem renomeação destrutiva). Na API de entrada
  (`ProductInput` e `SimulationProduct`), ambos `@Nullable Integer plannedUnits` e
  `@Nullable @Deprecated Integer plannedUnitsMonth` são declarados (não usar `@JsonAlias`, pois a
  ordem das chaves JSON faria o último campo vencer); se ambos vierem, **`plannedUnits` sempre
  vence**. Se ambos forem nulos → 422. Na saída (`ProductView`, `TemplateProductView`,
  `ExportedVentureProduct`), o campo chama-se `plannedUnits`.
- **D3. Campos monetários da temporada em `VentureFigures` e `FiguresView`:** para não quebrar
  consumidores `MONTHLY`, mantêm-se os nomes existentes (`fixedMonthly`, `plannedCost`,
  `monthlyProfit`, `roi12mPercent`, `paybackMonths`) e somam-se `periodKind`,
  `@Nullable BigDecimal investmentPerUnit` e `@Nullable Long paybackUnits` (além de
  `PaybackState.UNITS`). Em `SEASON`:
  - `fixedMonthly` guarda a soma dos custos fixos da temporada;
  - `plannedCost = variableCost + cardFee + fixed + initialInvestment`;
  - `monthlyProfit = plannedRevenue - plannedCost` (a sobra da temporada, §5.4);
  - `profitPayingLabour = monthlyProfit - Σ(plannedUnits × labourPerUnit)` quando `hourlyRate > 0`;
  - `roi12mPercent` guarda `(sobra ÷ investimento) × 100` (1 casa, `HALF_EVEN`) quando
    `initialInvestment > 0`;
  - `investmentPerUnit = initialInvestment ÷ totalPlannedUnits` (escala 2, `HALF_EVEN`) quando
    `totalPlannedUnits > 0`; nulo quando `MONTHLY` ou `totalPlannedUnits == 0`.
  - A UI lê `figures.periodKind` para exibir os rótulos de temporada.
- **D4. Equilíbrio e payback da temporada:** base a recuperar = `investimento + custos fixos`.
  - 1 produto: se `margem <= 0`, `NO_BREAK_EVEN`; senão `breakEvenUnits[0] = ceil((inv + fixo) ÷
margem)` e `breakEvenRevenue = breakEvenUnits[0] × unitPrice` (mesmo com `plannedUnits == 0`).
  - Vários produtos: se `totalPlanned == 0`, `NEEDS_PLANNED_UNITS`; se `totalMargin <= 0`,
    `NO_BREAK_EVEN`; senão `breakEvenRevenue = (inv + fixo) × revenue ÷ totalMargin` e
    `breakEvenUnits[i] = ceil(planned[i] × (inv + fixo) ÷ totalMargin)`.
  - Payback em unidades: quando `breakEven.state == OK` e `totalPlanned > 0`,
    `neededTotal = (products.size() == 1) ? breakEvenUnits[0] : ceil(totalPlanned × (inv + fixo) ÷
totalMargin)`. Se `totalPlanned >= neededTotal` → `PaybackState.UNITS`, `paybackUnits =
neededTotal`; caso contrário (incluindo `totalPlanned == 0` ou `NO_BREAK_EVEN`) →
    `PaybackState.NEVER`, `paybackUnits = null`.
  - Com o modelo `food-christmas` (100 un.), `sobra >= 0 ⇔ plannedUnits >= 19`.
- **D5. Corte diário no Real × planejado da temporada:** `endDate = (closedOn != null &&
closedOn.isBefore(seasonEndsOn)) ? closedOn : seasonEndsOn`. Lançamentos com `occurred_on <=
endDate` entram todos, **inclusive compras antes de `season_starts_on` e de `startedOn`** (§5.4);
  lançamentos após `endDate` (mesmo dentro do mesmo mês de dezembro) ficam de fora. Para isso,
  `LedgerFigures` ganha `ventureMonthsUntil(UUID workspaceId, UUID ventureId, LocalDate until)`.
- **D6. Payback real em unidades (fronteira 12.2 → 12.3):** `RealPayback` e
  `ActualVsPlannedView.RealView` ganham `@Nullable Integer units`. Como `transactions.quantity` só
  nasce na 12.3, na 12.2 o controlador passa `List.of()` para `ActualVsPlanned.computeSeason(...)`:
  se o acumulado ficou negativo e voltou a `>= 0`, `state = PAID_BACK` e `units = null` (a tela
  mostra `"Se pagou nesta temporada"`, sem inventar número); se segue negativo, `NOT_YET` com
  `missing` (`"Ainda não se pagou: faltam R$ X"`). Na 12.3, passar as vendas com `quantity` preenche
  `units` e a tela passa a mostrar `"Se pagou na unidade N"`.
- **D7. Janela do `startedOn` na temporada:** como no §5.4, `periodKind` não altera regras de
  `status` nem `startedOn`. As linhas mensais da temporada vão do mês mais antigo (entre `startedOn`
  e o primeiro lançamento até `endDate`) até `YearMonth.from(endDate)`, sem limite de 12 meses quando
  a temporada tem até 366 dias (no máximo 13 meses civis), todas com `planned* = null`, `comparison =
null`, `difference = null`. O `totals` traz o plano único da temporada quando `status != PLANNING`
  (comparando `real.result` contra `planned.monthlyProfit`).
- **D8. Simulador 50% / 100% / 150%:** na tela (`VentureForm` / `SeasonScenariosPanel`), quando
  `periodKind === 'SEASON'`, o simulador dispara 3 chamadas ao servidor (`simulateVenture`) com
  `Math.round(planned * factor)` (limitado a `1_000_000`) para fatores `0.5`, `1.0` e `1.5`, exibindo
  unidades, receita, sobra e sobra pagando o trabalho — zero cálculo financeiro no navegador.
- **D9. Modelo `food-christmas` ("Doces de Natal"):** datas padrão no ano corrente da família ao
  criar (ex.: `LocalDate.of(year, 11, 1)` a `LocalDate.of(year, 12, 24)` no fuso do membro; em
  `templates()` usa o ano do `clock`). Nomes genéricos sem loja nem pessoa; todos os custos, insumos
  e o produto marcados `is_example = true`. Como `"food"` passa a ter 2 modelos (`food-sweets` e
  `food-christmas`), `StartPage` automaticamente expande a trilha `"Culinária"` (mesmo comportamento
  de `"Revenda e serviços"`).
- **D10. Exportação v13:** `FORMAT_VERSION` `12 → 13`. `dados.json` leva `periodKind`,
  `seasonStartsOn`, `seasonEndsOn` no projeto e `plannedUnits` no produto; `projetos.csv` ganha
  `periodo`, `temporada_inicio`, `temporada_fim` (`Mensal`/`Temporada`); `projetos_produtos.csv`
  troca o cabeçalho `venda_prevista_mes` por `venda_prevista`; `Labels.ventureItemKind` passa a
  aceitar `periodKind` (`"Fixo mensal"` ou `"Fixo da temporada"`).

## Global Constraints

- Nomes na interface: "Temporada", "Custos fixos da temporada", "Sobra da temporada", "Se paga na
  unidade N", "Não se paga nesta temporada", "Se pagou na unidade N", "Ainda não se pagou", "Vendas
  previstas na temporada", "Investimento por unidade". Nunca "receita" no sentido de preparo.
- Dinheiro `numeric(19,4)`, `BigDecimal` com `HALF_EVEN`, duas casas na resposta (ADR-0006).
- Números saem do servidor; o navegador usa `useVentureSimulation` (e `simulateVenture` nos atalhos
  50% / 100% / 150%).
- Compatibilidade: todo projeto existente vira `MONTHLY` com datas nulas e mantém números idênticos.
- LGPD: exportação v13 e exclusão de conta incluem os campos novos. Auditoria continua `VENTURE`.
- Limites: `SEASON` exige `season_starts_on` e `season_ends_on`, `fim >= início`, no máximo 366 dias
  entre elas; `plannedUnits` de `0` a `1.000.000`.
- Toda consulta filtra por `workspace_id` (ADR-0008); a versão otimista do projeto continua valendo.
- Passos de modelo: 5 a 7 passos, 1 a 80 caracteres, sem `R$`, `%`, `obrigat`, `prazo` ou dígitos
  (`TemplateCatalogTest.stepsMakeNoLegalClaims`).
- Linguagem neutra, sem pressão de venda nem promessa de retorno (gamificação ética / CVM).
- PT-BR na interface e nos documentos; inglês no código e nos commits. Sem nome de loja, pessoa ou
  banco em código, teste ou documento.

## Review Focus

1. **Temporada com 366 dias vs 367 dias (e fim antes do início):** 366 dias é aceito; 367 dias e fim
   anterior ao início são recusados (Task 1: `seasonSpanLimitAllows366AndRefuses367`; Task 4:
   `seasonDatesLimitsAreEnforced`).
2. **Entrada com `plannedUnits` e `plannedUnitsMonth` juntos (em qualquer ordem JSON):**
   `plannedUnits` vence sempre; só `plannedUnitsMonth` continua aceito; nenhum dos dois → 422
   (Task 4: `plannedUnitsWinsOverLegacyAlias`).
3. **Temporada com 0 unidades planejadas:** sem divisão por zero; `investmentPerUnit` nulo; payback
   `NEVER` ("Não se paga nesta temporada"); a tela pede a quantidade (Task 2:
   `seasonWithZeroPlannedUnitsDoesNotDivideByZero`; Task 7: `asksForUnitsWhenSeasonPlannedIsZero`).
4. **Compra antes de `season_starts_on` e lançamento depois de `season_ends_on`:** compra
   pré-temporada entra no real e no investimento real com planejado mensal vazio; lançamento após
   `season_ends_on` (mesmo em dezembro) fica fora da temporada (Task 3:
   `preSeasonPurchaseEntersAndPostSeasonStaysOut`; Task 5: `seasonActualCutsAtSeasonEndsOn`).
5. **Projeto `MONTHLY` existente após migração e recálculo:** defaults `period_kind = 'MONTHLY'`,
   datas nulas; números idênticos campo a campo (Task 1: `existingMonthlyProjectGetsDefaults`; Task
   2: `monthlyVentureRemainsUnchanged`).

---

### Task 1: V45, colunas de temporada em `ventures`

**Files:**

- Create: `api/src/main/resources/db/migration/V45__venture_season.sql`
- Modify: `api/src/test/java/br/com/liberdadefamilia/ventures/VenturesSchemaIT.java`
- Modify: `docs/data-model.md` (seção §5: acrescentar bloco "V45: temporada (Plano 12.2)")

**Interfaces:**

- Produces:
  - `ventures.period_kind text NOT NULL DEFAULT 'MONTHLY' CHECK (period_kind IN ('MONTHLY', 'SEASON'))`
  - `ventures.season_starts_on date NULL`
  - `ventures.season_ends_on date NULL`
  - `CONSTRAINT ventures_season_dates CHECK ((period_kind = 'SEASON' AND season_starts_on IS NOT NULL AND season_ends_on IS NOT NULL AND season_ends_on >= season_starts_on AND season_ends_on - season_starts_on <= 366) OR (period_kind = 'MONTHLY' AND season_starts_on IS NULL AND season_ends_on IS NULL))`

- [ ] **Step 1: Escrever os testes** em `VenturesSchemaIT`:

| Teste                                            | Afirma                                                                                                                                                |
| ------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------- |
| `existingMonthlyProjectGetsDefaults`             | projeto inserido sem as colunas novas lê `period_kind = 'MONTHLY'`, `season_starts_on = null`, `season_ends_on = null`                                |
| `seasonSpanLimitAllows366AndRefuses367`          | `2026-01-01` a `2027-01-02` (366 dias) → ok; `2026-01-01` a `2027-01-03` (367 dias) → violação; `2026-12-24` a `2026-11-01` (fim < início) → violação |
| `monthlyRejectsSeasonDatesAndSeasonRequiresThem` | `MONTHLY` com datas → violação; `SEASON` sem início ou sem fim → violação                                                                             |

- [ ] **Step 2: Rodar e ver falhar.** Run (em `api/`): `./gradlew test --tests '*VenturesSchemaIT'`.
      Expected: FAIL (colunas não existem).
- [ ] **Step 3: Escrever a V45** com o `ALTER TABLE ventures` do bloco Produces (D1).
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Atualizar `docs/data-model.md`** com o bloco V45 no formato do bloco V44.
- [ ] **Step 6: Commit** `feat(ventures): add season period columns (v45)`.

### Task 2: `PeriodKind` e cálculo de temporada em `VentureCalculator`

**Files:**

- Create: `api/src/main/java/br/com/liberdadefamilia/ventures/domain/PeriodKind.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/domain/PaybackState.java` (adicionar `UNITS`)
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/domain/VentureFigures.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/domain/VentureCalculator.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/ventures/domain/VentureCalculatorTest.java`

**Interfaces:**

- Consumes: `Pricing`, `ProductLine`, `CostLine` e `RecipeCalculator` (Plan 12.1 Tasks 2–3).
- Produces:
  - `enum PeriodKind { MONTHLY, SEASON }`
  - `PaybackState` = `{ MONTHS, UNITS, NEVER }`
  - `VentureFigures` ganha `PeriodKind periodKind`, `@Nullable BigDecimal investmentPerUnit`, `@Nullable Long paybackUnits` (D3, D4).
  - `VentureCalculator.calculate(List<CostLine> initial, List<CostLine> fixed, List<ProductLine> products, Pricing pricing, PeriodKind periodKind) → VentureFigures`; sobrecargas de 3 e 4 argumentos delegam com `PeriodKind.MONTHLY`.

Números de referência do estudo de Natal (usados também na Task 6):

- `initial = 260.00`, `fixed = 120.00` (`380.00` a recuperar)
- 1 produto `"Chocotone 250 g"`: `unitVariableCost = 11.5800`, `labourPerUnit = 3.7500`, `unitPrice = 33.00`, `plannedUnits = 100`
- `Pricing(hourlyRate = 15.00, cardFeePercent = 3.0, targetMarginPercent = 50.0)`
- Margem sem trabalho = `33.00 × 0.97 − 11.58 = 20.43`
- Equilíbrio = `ceil(380.00 ÷ 20.43) = 19` unidades (`breakEvenRevenue = 627.00`)
- Sobra (100 un.) = `3300.00 − 99.00 − 1158.00 − 120.00 − 260.00 = 1663.00`
- Sobra pagando o trabalho = `1663.00 − 375.00 = 1288.00`
- Investimento por unidade = `260.00 ÷ 100 = 2.60`
- ROI da temporada = `1663.00 ÷ 260.00 × 100 = 639.6%`
- Payback = `UNITS`, `paybackUnits = 19`

- [ ] **Step 1: Escrever os testes** em `VentureCalculatorTest`:

| Teste                                           | Afirma                                                                                                                                                                                                                                                                                                             |
| ----------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `monthlyVentureRemainsUnchanged`                | para os casos existentes de `VentureCalculatorTest`, `calculate(..., PeriodKind.MONTHLY)` produz figuras idênticas às da sobrecarga anterior; `periodKind = MONTHLY`, `investmentPerUnit = null`, `paybackUnits = null`                                                                                            |
| `christmasSeasonBreakEvenIs19Units`             | dados acima com `SEASON` → `plannedRevenue = 3300.00`, `cardFee = 99.00`, `plannedCost = 1637.00`, `monthlyProfit = 1663.00`, `profitPayingLabour = 1288.00`, `breakEvenUnits = 19`, `breakEvenRevenue = 627.00`, `investmentPerUnit = 2.60`, `roi12mPercent = 639.6`, `paybackState = UNITS`, `paybackUnits = 19` |
| `seasonAt50And150Percent`                       | 50 un. → `monthlyProfit = 641.50`, `profitPayingLabour = 454.00`, `investmentPerUnit = 5.20`, `paybackUnits = 19`; 150 un. → `monthlyProfit = 2684.50`, `profitPayingLabour = 2122.00`, `investmentPerUnit = 1.73`, `paybackUnits = 19`                                                                            |
| `seasonBelowBreakEvenNeverPaysBack`             | 15 un. → `monthlyProfit = -73.55`, `paybackState = NEVER`, `paybackUnits = null`, `breakEvenUnits = 19`                                                                                                                                                                                                            |
| `seasonWithZeroPlannedUnitsDoesNotDivideByZero` | 0 un. (1 produto) → `investmentPerUnit = null`, `paybackState = NEVER`, `paybackUnits = null`, `breakEvenUnits = 19`; (2 produtos, 0 un. cada) → `breakEven.state = NEEDS_PLANNED_UNITS`, `investmentPerUnit = null`                                                                                               |
| `seasonWithMultipleProductsWeightsBreakEven`    | 2 produtos com margens e unidades planejadas diferentes → `breakEvenRevenue = (inv + fixo) × rev ÷ totalMargin`, `paybackUnits = ceil(totalPlanned × (inv + fixo) ÷ totalMargin)`                                                                                                                                  |
| `seasonWithoutInvestmentHasNoRoi`               | `initial = 0`, `fixed = 100` → `roiState = NO_INVESTMENT`, `investmentPerUnit = 0.00` (com 100 un.)                                                                                                                                                                                                                |

- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*VentureCalculatorTest'`. Expected: FAIL.
- [ ] **Step 3: Implementar** `PeriodKind`, `PaybackState.UNITS`, campos em `VentureFigures` e a lógica de `SEASON` em `VentureCalculator` (D3, D4). Atualizar os construtores de `VentureFigures` / `switch (paybackState)` existentes para compilar sem alterar o comportamento `MONTHLY`.
- [ ] **Step 4: Rodar e ver passar.** Run: `./gradlew test --tests '*ventures*'`. Expected: PASS.
- [ ] **Step 5: Commit** `feat(ventures): calculate season figures and unit break-even`.

### Task 3: `ActualVsPlanned` da temporada e `LedgerFigures.ventureMonthsUntil`

**Files:**

- Modify: `api/src/main/java/br/com/liberdadefamilia/ledger/LedgerFigures.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ledger/internal/JdbcLedgerFigures.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/domain/RealPayback.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/domain/ActualVsPlanned.java`
- Create: `api/src/test/java/br/com/liberdadefamilia/ventures/domain/ActualVsPlannedSeasonTest.java`

**Interfaces:**

- Consumes: `VentureFigures` com `PeriodKind.SEASON` (Task 2), `VentureMonth`.
- Produces:
  - `LedgerFigures.ventureMonthsUntil(UUID workspaceId, UUID ventureId, LocalDate until) → List<VentureMonth>` (mesma consulta de `ventureMonths`, com `and t.occurred_on <= :until`).
  - `RealPayback` ganha `@Nullable Integer units` (sobrecarga de 4 argumentos mantém `units = null` para `MONTHLY`).
  - `ActualVsPlanned.computeSeason(VentureFigures planned, @Nullable LocalDate startedOn, @Nullable LocalDate closedOn, LocalDate seasonStartsOn, LocalDate seasonEndsOn, VentureStatus status, List<VentureMonth> actualUntilEnd, @Nullable Integer paidBackUnit) → ActualVsPlannedResult`. (Em 12.2, `paidBackUnit` é `null`; em 12.3, `ActualVsPlannedController` calcula a unidade real pelas vendas registradas e passa o inteiro.)

- [ ] **Step 1: Escrever os testes** em `ActualVsPlannedSeasonTest`:

| Teste                                          | Afirma                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                    |
| ---------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `preSeasonPurchaseEntersAndPostSeasonStaysOut` | temporada `2026-11-01` a `2026-12-24`, `startedOn = 2026-11-01`, `actualUntilEnd` com `2026-10` (despesa `260.00`), `2026-11` (receita `660.00`), `2026-12` (receita `1320.00`) → `months` tem `2026-12`, `2026-11`, `2026-10` todos com `plannedIncome`/`plannedCost`/`plannedResult`/`comparison`/`difference` nulos; `totals.income = 1980.00`, `totals.expense = 260.00`, `totals.result = 1720.00`, `totals.plannedResult = 1663.00`, `totals.comparison = ABOVE`, `totals.difference = 57.00`; `real.investment = 260.00`, `real.state = PAID_BACK` |
| `closedBeforeSeasonEndCutsWindow`              | `closedOn = 2026-11-20` → meses vão até `2026-11`, ignorando `2026-12`                                                                                                                                                                                                                                                                                                                                                                                                                                                                                    |
| `planningSeasonHasNoPlannedTotal`              | `status = PLANNING` → `totals.plannedIncome = null`, `totals.plannedResult = null`, `totals.comparison = null`                                                                                                                                                                                                                                                                                                                                                                                                                                            |
| `seasonRealPaybackNotYetShowsMissing`          | acumulado `-260 + 99 = -161` → `real.state = NOT_YET`, `real.investment = 260.00`, `real.missing = 161.00`, `real.units = null`                                                                                                                                                                                                                                                                                                                                                                                                                           |
| `seasonRealPaybackCarriesUnitWhenGiven`        | `paidBackUnit = 19` com `PAID_BACK` → `real.units = 19`, `real.months = null`                                                                                                                                                                                                                                                                                                                                                                                                                                                                             |

- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*ActualVsPlannedSeasonTest'`. Expected: FAIL.
- [ ] **Step 3: Implementar** `ventureMonthsUntil`, `RealPayback.units` e `ActualVsPlanned.computeSeason` (D5, D6, D7). Em `computeSeason`, os meses mostrados vão de `earliest(realStart, startedOn/seasonStartsOn)` até `YearMonth.from(endDate)` sem truncar em 12 meses, todos sem plano individual, e `totals` recebe o plano único da temporada (se `status != PLANNING`).
- [ ] **Step 4: Rodar e ver passar.** Run: `./gradlew test --tests '*ventures.domain*'`. Expected: PASS.
- [ ] **Step 5: Commit** `feat(ventures): compute season actual-vs-planned window and totals`.

### Task 4: API de temporada, alias `plannedUnitsMonth` e simulador

**Files:**

- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/internal/StoredVenture.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/internal/VentureRepository.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/internal/VentureValidation.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/internal/CreateVentureRequest.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/internal/UpdateVentureRequest.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/internal/ProductInput.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/internal/ProductView.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/internal/VentureView.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/internal/VentureSummary.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/internal/FiguresView.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/internal/SimulationRequest.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/internal/SimulationService.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/internal/VentureService.java`
- Modify: `api/openapi.json`, `web/src/shared/api/schema.ts` (regerados)
- Test: `api/src/test/java/br/com/liberdadefamilia/ventures/VenturesIT.java`,
  `api/src/test/java/br/com/liberdadefamilia/ventures/SimulationIT.java`

**Interfaces:**

- Consumes: `PeriodKind`, `VentureCalculator.calculate(..., PeriodKind)` (Task 2).
- Produces:
  - `CreateVentureRequest` ganha `@Nullable PeriodKind periodKind`, `@Nullable LocalDate seasonStartsOn`, `@Nullable LocalDate seasonEndsOn` (para `templateKey != null`, o período vem do modelo; se ausentes no projeto em branco, assume `MONTHLY`).
  - `UpdateVentureRequest` ganha `@Nullable PeriodKind periodKind` (padrão `MONTHLY` quando nulo), `@Nullable LocalDate seasonStartsOn`, `@Nullable LocalDate seasonEndsOn`.
  - `ProductInput` e `SimulationRequest.SimulationProduct` declaram `@Nullable Integer plannedUnits` e `@Nullable @Deprecated Integer plannedUnitsMonth`; método `resolvedPlannedUnits()` devolve `plannedUnits != null ? plannedUnits : plannedUnitsMonth` (D2).
  - `SimulationRequest` ganha `@Nullable PeriodKind periodKind` (padrão `MONTHLY`).
  - `VentureView` ganha `PeriodKind periodKind`, `@Nullable LocalDate seasonStartsOn`, `@Nullable LocalDate seasonEndsOn`.
  - `VentureSummary` ganha `PeriodKind periodKind`, `@Nullable Long paybackUnits`.
  - `ProductView` e `TemplatesView.TemplateProductView` expõem `int plannedUnits` (renomeando `plannedUnitsMonth`).
  - `FiguresView` ganha `PeriodKind periodKind`, `@Nullable Money investmentPerUnit`, `@Nullable Long paybackUnits`.
  - Mensagens de validação PT-BR (`VentureRejectedException.invalid`):
    - `"Informe as datas de início e fim da temporada."`
    - `"O fim da temporada não pode ser antes do início."`
    - `"A temporada pode ter no máximo 366 dias."`
    - `"Um projeto mensal não tem datas de temporada."`
    - `"A venda prevista precisa ficar entre 0 e 1.000.000."`

- [ ] **Step 1: Escrever os testes** em `VenturesIT` e `SimulationIT`:

| Teste                                            | Afirma                                                                                                                                                                                                                                                                              |
| ------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `createAndUpdateSeasonVenture` (`VenturesIT`)    | cria projeto `SEASON` `2026-11-01`..`2026-12-24`, salva produto com `plannedUnits: 100` → resposta traz `periodKind = "SEASON"`, `figures.investmentPerUnit.amount`, `figures.paybackState = "UNITS"`, `figures.paybackUnits`                                                       |
| `seasonDatesLimitsAreEnforced` (`VenturesIT`)    | `SEASON` sem datas → 422; fim < início → 422; 367 dias → 422; 366 dias → 200; `MONTHLY` com datas → 422                                                                                                                                                                             |
| `plannedUnitsWinsOverLegacyAlias` (`VenturesIT`) | PUT com `{ "plannedUnitsMonth": 50, "plannedUnits": 100 }` e com as chaves invertidas → grava `100` nos dois casos; PUT só com `plannedUnitsMonth: 50` → grava `50`; PUT sem nenhum → 422                                                                                           |
| `simulatesSeasonScenarios` (`SimulationIT`)      | `periodKind = "SEASON"` com os números de `christmasSeasonBreakEvenIs19Units` → `breakEvenUnits = 19`, `monthlyProfit = "1663.00"`, `investmentPerUnit.amount = "2.60"`, `paybackUnits = 19`; pedido antigo só com `plannedUnitsMonth` e sem `periodKind` → funciona como `MONTHLY` |

- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*VenturesIT' --tests '*SimulationIT'`. Expected: FAIL.
- [ ] **Step 3: Implementar** validação (`VentureValidation.seasonDates`, `plannedUnits`), persistência no `VentureRepository`, mapeamento em `VentureService` / `SimulationService` e `FiguresView`. Incluir `investmentPerUnit` nulo em `VentureValidation.figuresResult` (não pode estourar `MONEY_LIMIT`).
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Regerar contrato OpenAPI + schema TS.** Run: `UPDATE_OPENAPI=true ./gradlew test --rerun --tests '*OpenApiDriftIT'` (em `api/`), depois `corepack pnpm --dir web gen:api`.
- [ ] **Step 6: Commit** `feat(ventures): expose season period and plannedUnits alias in API`.

### Task 5: Rota `GET /actual-vs-planned` para temporada

**Files:**

- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/internal/ActualVsPlannedView.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/internal/ActualVsPlannedController.java`
- Modify: `api/openapi.json`, `web/src/shared/api/schema.ts` (regerados)
- Test: `api/src/test/java/br/com/liberdadefamilia/ventures/ActualVsPlannedIT.java`

**Interfaces:**

- Consumes: `LedgerFigures.ventureMonthsUntil` (Task 3), `ActualVsPlanned.computeSeason` (Task 3), `StoredVenture.periodKind`/`seasonStartsOn`/`seasonEndsOn` (Task 4).
- Produces:
  - `ActualVsPlannedView` ganha `PeriodKind periodKind`, `@Nullable LocalDate seasonStartsOn`, `@Nullable LocalDate seasonEndsOn`.
  - `ActualVsPlannedView.PlannedView` ganha `@Nullable Long paybackUnits` (`NOT_REQUIRED`).
  - `ActualVsPlannedView.RealView` ganha `@Nullable Integer units` (`NOT_REQUIRED`).

- [ ] **Step 1: Escrever os testes** em `ActualVsPlannedIT`:
  - `seasonActualCutsAtSeasonEndsOn`: projeto `SEASON` `2026-11-01`..`2026-12-24`, `startedOn = 2026-11-01`, despesa `260.00` em `2026-10-15` (pré-temporada), receita `100.00` em `2026-12-20` (dentro), receita `999.00` em `2026-12-28` (pós-temporada no mesmo mês!) → `totals.income = "100.00"`, `totals.expense = "260.00"`, `months[*].plannedResult` todos nulos, `totals.plannedResult` = sobra da temporada, `periodKind = "SEASON"`, `real.state = "NOT_YET"`, `real.missing = "160.00"`.
  - `monthlyActualStillShowsMonthlyPlan`: projeto `MONTHLY` existente mantém `periodKind = "MONTHLY"`, `seasonStartsOn = null`, `paybackUnits = null` e todos os valores anteriores.
- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*ActualVsPlannedIT'`. Expected: FAIL.
- [ ] **Step 3: Implementar.** Em `ActualVsPlannedController`, quando `venture.periodKind() == SEASON`, calcular `endDate = (closedOn != null && closedOn.isBefore(seasonEndsOn)) ? closedOn : seasonEndsOn`, buscar `ledger.ventureMonthsUntil(ws, id, endDate)` e chamar `ActualVsPlanned.computeSeason(..., null)`.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Regerar contrato** (como na Task 4, Step 5).
- [ ] **Step 6: Commit** `feat(ventures): serve season actual-vs-planned with daily cutoff`.

### Task 6: Modelo "Doces de Natal" (`food-christmas`) e exportação v13

**Files:**

- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/internal/Template.java` (adicionar `PeriodKind`, `MonthDay seasonStart`, `MonthDay seasonEnd`, `BigDecimal hourlyRate`, `BigDecimal cardFeePercent`, `BigDecimal targetMarginPercent`, `List<TemplateSupply>`)
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/internal/TemplateProduct.java` (adicionar `CostMode`, `Integer recipeYield`, `BigDecimal lossPercent`, `int labourMinutes`, `List<TemplateRecipeLine>`)
- Create: `api/src/main/java/br/com/liberdadefamilia/ventures/internal/TemplateSupply.java`, `TemplateRecipeLine.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/internal/TemplateCatalog.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/internal/TemplatesView.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/internal/VentureService.java` (copiar período, precificação, insumos e ficha do modelo em `create(...)`, todos com `is_example = true`)
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/ExportedVenture.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/ExportedVentureProduct.java` (`plannedUnits`)
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/internal/JdbcVenturesExport.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/privacy/internal/ExportService.java` (`FORMAT_VERSION` `12 → 13`, JSON e CSVs)
- Modify: `api/openapi.json`, `web/src/shared/api/schema.ts` (regerados)
- Test: `api/src/test/java/br/com/liberdadefamilia/ventures/internal/TemplateCatalogTest.java`,
  `api/src/test/java/br/com/liberdadefamilia/ventures/VenturesIT.java`,
  `api/src/test/java/br/com/liberdadefamilia/privacy/VentureExportIT.java`

**Interfaces:**

- Consumes: `PeriodKind` (Task 2), `ProductCosting` / `RecipeCalculator` (Plan 12.1), `VentureRepository` upsert de insumos/produtos/linhas (Plan 12.1).
- Produces:
  - Modelo `food-christmas` (`"Doces de Natal"`, `VentureType.FOOD`, `PeriodKind.SEASON`, `MonthDay.of(11, 1)` a `MonthDay.of(12, 24)`):
    - Pricing: `hourlyRate = 15.00`, `cardFeePercent = 3.0`, `targetMarginPercent = 50.0`.
    - Insumos de exemplo (11, sem nomes de loja/pessoa): `Farinha de trigo` (`INGREDIENT`, `G`, `1000`, `6.20`), `Manteiga` (`INGREDIENT`, `G`, `500`, `28.00`), `Ovos` (`INGREDIENT`, `UN`, `12`, `12.00`), `Açúcar` (`INGREDIENT`, `G`, `1000`, `5.00`), `Fermento biológico` (`INGREDIENT`, `G`, `10`, `2.50`), `Essência de panetone` (`INGREDIENT`, `ML`, `30`, `9.00`), `Gotas de chocolate` (`INGREDIENT`, `G`, `1000`, `48.00`), `Gás por fornada` (`OTHER`, `UN`, `1`, `2.40`), `Forma 250 g` (`PACKAGING`, `UN`, `25`, `25.00`), `Saco plástico` (`PACKAGING`, `UN`, `50`, `15.00`), `Fita decorativa` (`PACKAGING`, `UN`, `50`, `10.00`).
    - Custos `INITIAL`: `Formas e utensílios` (`180.00`), `Balança e termômetro` (`80.00`) = `260.00`.
    - Custos `FIXED_MONTHLY` (custos fixos da temporada): `Divulgação` (`60.00`), `Transporte das entregas` (`60.00`) = `120.00`.
    - Produto `"Chocotone 250 g"` (`RECIPE`, `recipeYield = 4`, `lossPercent = 5.0`, `labourMinutes = 60`, `unitPrice = 33.00`, `plannedUnits = 100`): linhas `BATCH` (`500 g` farinha, `150 g` manteiga, `4 un` ovos, `120 g` açúcar, `10 g` fermento, `10 ml` essência, `300 g` gotas, `1 un` gás) e `UNIT` (`1 un` forma, `1 un` saco, `1 un` fita) → `unitCost = 11.5800`, `labourPerUnit = 3.7500`, `suggestedPrice = 33.00`, equilíbrio = `19` unidades.
    - 6 passos curtos (sem `R$`, `%`, `obrigat`, `prazo` nem dígitos), ex.: `"Defina quantas fornadas cabem na sua semana"`, `"Teste a massa e anote o rendimento"`, `"Pesquise o preço dos ingredientes na Feira"`, `"Defina os sabores e o formato da embalagem"`, `"Anote as encomendas com data de entrega"`, `"Confira o que sobrou quando a temporada acabar"`.
  - `ExportedVenture` ganha `String periodKind`, `@Nullable LocalDate seasonStartsOn`, `@Nullable LocalDate seasonEndsOn`.
  - `ExportService.FORMAT_VERSION = 13` (D10); `projetos.csv` adiciona `periodo;temporada_inicio;temporada_fim`; `projetos_produtos.csv` usa `venda_prevista`.

- [ ] **Step 1: Escrever os testes:**
  - `TemplateCatalogTest`: atualizar `KEYS` para incluir `"food-christmas"`; `foodChristmasIsTheSeasonStudy` (afirma `SEASON`, `11-01`..`12-24`, `11` insumos, `Chocotone 250 g`, `unitCost = 11.5800`, `breakEvenUnits = 19`, `monthlyProfit = 1663.00`, `paybackState = UNITS`, `paybackUnits = 19`); atualizar `everyTemplatePaysBackWithinAYear` para aceitar `paybackState == UNITS` em modelos `SEASON`; manter `stepsMakeNoLegalClaims` verde nos 6 modelos.
  - `VenturesIT.createFromChristmasTemplateCopiesSeasonSuppliesAndRecipe`: `POST /ventures` com `templateKey: "food-christmas"` → `periodKind = "SEASON"`, `11` insumos e `1` produto com ficha e `isExample = true` (família não-BRL continua recebendo só tipo, período e passos).
  - `VentureExportIT`: atualizar `formatVersion` para `13`, conferir `periodKind`, `seasonStartsOn`, `seasonEndsOn`, `plannedUnits`, colunas novas de `projetos.csv` e cabeçalho `venda_prevista` em `projetos_produtos.csv`, e rótulo `"Fixo da temporada"` em `projetos_itens.csv` para projetos `SEASON`.
- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*TemplateCatalogTest' --tests '*VenturesIT' --tests '*VentureExportIT'`. Expected: FAIL.
- [ ] **Step 3: Implementar** `food-christmas`, `TemplateView` (com `periodKind`, `seasonStartsOn`, `seasonEndsOn` resolvidos no ano do `clock`), cópia em `VentureService.create`, e exportação v13.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Regerar contrato** (como na Task 4, Step 5).
- [ ] **Step 6: Commit** `feat(ventures): add Doces de Natal season template and export v13`.

### Task 7: Web — período, temporada, cenários 50%/100%/150% e "Como calculamos"

**Files:**

- Modify: `web/src/features/ventures/useVentureSimulation.ts` (+ `.test.tsx`)
- Create: `web/src/features/ventures/SeasonScenariosPanel.tsx` (+ `.test.tsx`)
- Modify: `web/src/features/ventures/VentureForm.tsx` (+ `.test.tsx`)
- Modify: `web/src/features/ventures/FiguresPanel.tsx` (+ `.test.tsx`)
- Modify: `web/src/features/ventures/figuresText.ts` (+ `.test.ts`)
- Modify: `web/src/features/ventures/HowWeCalculate.tsx` (+ `.test.tsx`)
- Modify: `web/src/features/ventures/VenturePage.tsx` (+ `.test.tsx`)
- Modify: `web/src/features/ventures/VenturesListPage.tsx` (+ `.test.tsx`)
- Modify: `web/src/features/ventures/NewVentureSheet.tsx` (+ `.test.tsx`)
- Modify: `web/src/features/ventures/RealPaybackCards.tsx` (+ `.test.tsx`)
- Modify: `web/src/features/ventures/MonthsTable.tsx` (+ `.test.tsx`)
- Modify: `web/src/features/ventures/ActualVsPlannedPage.tsx` (+ `.test.tsx`)
- Modify: `web/src/features/ventures/StartPage.test.tsx` (trilha `Culinária` passa a expandir 2 modelos; testar template único em `Produtos digitais`)
- Modify: `web/src/features/ventures/messages.pt-BR.ts`
- Modify: `web/src/mocks/data.ts`, `web/src/mocks/handlers.ts`

**Interfaces:**

- Consumes: tipos regerados da API (`PeriodKind`, `VentureView.periodKind`/`seasonStartsOn`/`seasonEndsOn`, `FiguresView.periodKind`/`investmentPerUnit`/`paybackUnits`, `PaybackState = 'UNITS'`, `ActualVsPlanned.real.units`, `ProductInput.plannedUnits`), `simulateVenture`.
- Produces:
  - `VentureDraft` ganha `periodKind: PeriodKind`, `seasonStartsOn: string`, `seasonEndsOn: string`.
  - `buildSimulationRequest(draft)` envia `periodKind` e `plannedUnits` (sem `plannedUnitsMonth`).
  - `SeasonScenariosPanel({ workspaceId, draft, currency })`: dispara `simulateVenture` para fatores `0.5`, `1.0`, `1.5` (com `Math.round(units * factor)`, teto `1_000_000`, debounce `400 ms`, `useQueries`) e exibe tabela/cartões `"50%"`, `"100%"`, `"150%"` com unidades, receita, sobra e sobra pagando o trabalho (quando `hourlyRate > 0`).
- Copy PT-BR obrigatória:
  - Seletor `"Período"`: `"Mensal"` / `"Temporada"`, `"Início da temporada"`, `"Fim da temporada"`.
  - Em `SEASON`: `"Custos fixos da temporada"`, `"Vendas previstas na temporada"`, `"Sobra da temporada"`, `"Retorno na temporada"`, `"Investimento por unidade"`, `"Se paga na unidade {units}"`, `"Não se paga nesta temporada"`, `"informe a quantidade planejada"`.
  - Em `ActualVsPlanned` (`SEASON`): `"Se pagou na unidade {units}"` (quando `real.units !== null`), `"Se pagou nesta temporada"` (quando `real.state === 'PAID_BACK' && real.units === null`), `"Ainda não se pagou: faltam {missing}"`, linha total `"Total da temporada"`.

- [ ] **Step 1: Escrever os testes:**

| Teste                                                                                                            | Afirma                                                                                                                                                                                                                  |
| ---------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `switchesToSeasonAndSendsPlannedUnits` (`VentureForm.test.tsx`)                                                  | trocar para `"Temporada"`, preencher `2026-11-01` e `2026-12-24`, salvar → PUT leva `periodKind: 'SEASON'`, datas e `plannedUnits` (não `plannedUnitsMonth`); cabeçalho lê `"Custos fixos da temporada"`                |
| `showsSeasonFiguresAndPaybackInUnits` (`FiguresPanel.test.tsx`)                                                  | `periodKind: 'SEASON'`, `paybackState: 'UNITS'`, `paybackUnits: 19`, `investmentPerUnit: "2.60"` → mostra `"Sobra da temporada"`, `"Investimento por unidade"`, `"Se paga na unidade 19"`                               |
| `asksForUnitsWhenSeasonPlannedIsZero` (`FiguresPanel.test.tsx`)                                                  | `periodKind: 'SEASON'`, `investmentPerUnit: null`, `paybackState: 'NEVER'` → mostra `"informe a quantidade planejada"` e `"Não se paga nesta temporada"`                                                                |
| `renders50_100_150ScenariosFromServer` (`SeasonScenariosPanel.test.tsx`)                                         | MSW responde aos 3 pedidos (`50`, `100`, `150` un.) → exibe `50%`, `100%`, `150%` com os valores devolvidos pelo servidor; offline mostra aviso neutro                                                                  |
| `howWeCalculateExplainsSeasonMath` (`HowWeCalculate.test.tsx`)                                                   | cita `(investimento + custos fixos) ÷ margem`, sobra da temporada, investimento por unidade e ROI da temporada                                                                                                          |
| `actualVsPlannedSeasonShowsSingleTotalAndEmptyMonthlyPlan` (`MonthsTable.test.tsx`, `RealPaybackCards.test.tsx`) | linhas de mês exibem `—` no previsto; linha `"Total da temporada"` exibe o previsto e a diferença; `PAID_BACK` com `units: 19` exibe `"Se pagou na unidade 19"`, e com `units: null` exibe `"Se pagou nesta temporada"` |
| `paybackTextHandlesUnits` (`figuresText.test.ts`)                                                                | `UNITS` + `19` → `"Se paga na unidade 19"`; `SEASON` + `NEVER` → `"Não se paga nesta temporada"`; `MONTHLY` inalterado                                                                                                  |

- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- src/features/ventures`. Expected: FAIL.
- [ ] **Step 3: Implementar.** Atualizar também `web/src/mocks/data.ts` (adicionando `food-christmas` aos templates e fixture de projeto de temporada) e `web/src/mocks/handlers.ts` (cálculo `SEASON` no handler de simulação e `actual-vs-planned`).
- [ ] **Step 4: Rodar e ver passar.** Run: `corepack pnpm --dir web test -- src/features/ventures`. Expected: PASS.
- [ ] **Step 5: Conferir.** `corepack pnpm --dir web typecheck`, `lint`, `format:check` e `test` → passam.
- [ ] **Step 6: Commit** `feat(ventures): support season period and scenarios in web UI`.

### Task 8: E2E de "Doces de Natal" e atualização do teste da trilha Culinária

**Files:**

- Modify: `web/e2e/ventures.spec.ts`

- [ ] **Step 1: Atualizar `createFoodVenture`** em `web/e2e/ventures.spec.ts`: como `"Culinária"` agora tem dois modelos (`Doces por encomenda` e `Doces de Natal`), clicar em `Culinária` expande a lista e depois clicar no botão `"Doces por encomenda"`.
- [ ] **Step 2: Escrever** `createChristmasSeasonTemplateAndCheckScenarios`: abrir `Começar`, expandir `Culinária`, escolher `Doces de Natal`, criar projeto; conferir `"Temporada"`, datas `01/11` a `24/12` (`YYYY-11-01` e `YYYY-12-24`), `"Custos fixos da temporada"`, `"19 unidades"` / `"Se paga na unidade 19"`, `"Sobra da temporada"`, cenários `50%`, `100%` e `150%`, salvar e recarregar confirmando que tudo permanece.
- [ ] **Step 3: Conferir tudo.** Em `api/`: `./gradlew build`. Em `web/`: `corepack pnpm --dir web typecheck`, `lint`, `format:check`, `test`, `build` e `check:chunks` → passam. (O Playwright E2E roda no CI.)
- [ ] **Step 4: Commit** `test(e2e): cover Doces de Natal season template`.
