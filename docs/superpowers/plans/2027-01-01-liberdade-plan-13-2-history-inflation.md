# Liberdade · Plano 13.2: Histórico de preços e inflação da cesta vs. IPCA 12m — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** a segunda entrega do Plano 13 (Feira v2).

- Interface pública somente leitura `InflationReference` + `InflationSnapshot` no módulo `indicators`, permitindo que `markets` leia `IPCA_12M` sem ciclo no Spring Modulith.
- Histórico cronológico por produto (`GET /v1/workspaces/{ws}/markets/products/{id}/history?window=90d|12m`) e inflação pessoal da cesta vs. `IPCA_12M` (`GET /v1/workspaces/{ws}/markets/inflation?window=12m`), compartilhando exatamente o mesmo helper de média diária (`MathContext.DECIMAL128`).
- Extração enxuta de `EChart` para `web/src/shared/ui/EChart.tsx` (fora do barrel, 6 módulos ECharts, sem `TooltipComponent`/`LegendComponent`) para desenhar gráficos SVG acessíveis com legenda HTML e alternância **Gráfico / Tabela** nas novas telas `/mais/feira/produtos/:id/historico` e `/mais/feira/inflacao`.
- `SourceStamp` do Banco Central, nota educativa/CVM permanente e dicas em `help/catalog.ts` (`helpCoverage.test.ts`).

**Architecture:**

- **`indicators`:** expõe `InflationReference` e `InflationSnapshot` na raiz do pacote; implementação em `indicators.internal` reaproveita `IndicatorRepository`, `IndicatorCode.IPCA_12M` e `Staleness.isStale`. `indicators` continua dependendo apenas de `{"workspace", "shared"}`.
- **`markets/domain`:** `DailyPriceMeans` concentra agrupamento diário por `observed_on` com `MathContext.DECIMAL128` e cálculo de variação percentual; `BasketInflationCalculator` aplica elegibilidade (≥ 2 dias, intervalo ≥ 30 dias, ≥ 3 produtos) e média aritmética simples.
- **`markets/internal`:** `package-info.java` adiciona `"indicators"` em `allowedDependencies`. `ProductHistoryService` e `BasketInflationService` consultam `price_records` e checam `Modules.isEnabled(ws, ModuleKey.INDICATORS)` antes de ler `InflationReference`.
- **Web:** duas rotas lazy em `MarketsRoutes.tsx`, `EChart` compartilhado fora do barrel `shared/ui/index.ts`, legenda HTML fora do SVG (`aria-hidden="true"`), tabela semântica acessível e chaves de query sob `['markets', 'products', ...]` para invalidarem automaticamente pelo SSE `'shopping-list'`.

**Tech Stack:** o mesmo dos Planos 10, 12 e 13.1 (Spring Boot, JdbcClient, Spring Modulith, React, react-query, react-intl, ECharts SVG já instalado, Vitest, MSW, OpenAPI). Sem dependências novas e sem migração Flyway.

**Spec:** [Spec do Plano 13](../specs/2026-12-28-liberdade-plan-13-feira-v2-design.md) (§5.1, §5.2, §5.4, §5.6). O spec é a autoridade.

## Pré-requisito de execução

Executar **depois** da [entrega 13.1](2027-01-01-liberdade-plan-13-1-quick-price-radius-units.md) (usa `UnitNormalizer` em `markets/domain`). Antes da Task 1, o implementador confere:

- `indicators/package-info.java` tem `allowedDependencies = {"workspace", "shared"}`;
- `IndicatorCode.IPCA_12M` tem `decimals() = 2` e `IndicatorRepository.recentPoints`/`latestSourceUrl` existem;
- `web/src/features/dashboard/EChart.tsx` usa exatamente 6 módulos (`PieChart`, `LineChart`, `BarChart`, `GridComponent`, `DatasetComponent`, `SVGRenderer`);
- `web/src/shared/ui/SourceStamp.tsx` aceita `{ source, url, updatedAt, stale }`.

## Decisões deste plano (D1 a D7)

- **D1. Fronteira Modulith `markets → indicators`:** apenas a interface `InflationReference` e o record `InflationSnapshot` ficam públicos em `br.com.liberdadefamilia.indicators`. `markets` nunca toca `indicator_series`/`indicator_points` nem `indicators.internal`.
- **D2. Helper diário único com `MathContext.DECIMAL128`:** tanto `ProductHistoryView.summary.variationPercent` (`12m`) quanto `BasketInflationCalculator` usam `DailyPriceMeans.dailySeries(...)` e `variationPercent(...)` (`MathContext.DECIMAL128`, impedindo `ArithmeticException` em dízimas como `÷ 3`, com escala final 2 e `HALF_EVEN`). Assim os números de `12m` coincidem exatamente entre as duas telas.
- **D3. Origem derivada sem coluna extra:** `source = "RECEIPT"` quando `receipt_id IS NOT NULL`, `"QUICK"` quando `receipt_id IS NULL`.
- **D4. Degradação graciosa do `IPCA_12M`:** quando `Modules.isEnabled(ws, ModuleKey.INDICATORS)` é `false`, retorna `ipcaStatus = "MODULE_OFF"` e `ipca12m = null`. Quando ligado mas sem pontos, `UNAVAILABLE` + `null`. Quando `stale = true`, retorna o snapshot completo com `ipcaStatus = "STALE"`. Quando atual, `OK`. A variação pessoal continua disponível em todos esses casos.
- **D5. `EChart` enxuto fora do barrel:** mover `web/src/features/dashboard/EChart.tsx` para `web/src/shared/ui/EChart.tsx` **sem** reexportar em `web/src/shared/ui/index.ts` e **sem** adicionar `TooltipComponent` ou `LegendComponent`. Mantém o pacote inicial abaixo de `200 KB` gzip e preserva os mocks de `EChart.test.tsx`.
- **D6. Formatação de percentual com sinal:** `unitPriceToCents` (em `features/markets/price.ts`) aceita apenas decimais não-negativos. Percentuais de histórico e inflação podem ser negativos e devem usar helper próprio com `Intl.NumberFormat('pt-BR', { signDisplay: 'exceptZero', minimumFractionDigits: 2, maximumFractionDigits: 2 })` (ou `intl.formatNumber`).
- **D7. Invalidação automática via prefixo `['markets', 'products', ...]`:** as query keys de histórico e inflação vivem sob `['ws', ws, 'markets', 'products', { view: 'history', ... }]` e `['ws', ws, 'markets', 'products', { view: 'inflation' }]`, reaproveitando a invalidação SSE `'shopping-list'` existente sem editar `invalidation.ts`.

## Global Constraints

- Rotas novas usam `@RequiresModule(ModuleKey.MARKETS)`, `@RequiresPlan(value = PlanKey.FAMILY, openWhileBillingOff = true)` e `@WorkspaceScoped(allow = {OWNER, ADULT, YOUTH, VIEWER})`.
- Sem ciclo no Spring Modulith (`ApplicationModulesTest` deve passar).
- Dinheiro e cálculos: `BigDecimal` (`HALF_EVEN` só no arredondamento final; `IPCA_12M` segue `HALF_UP` do `IndicatorService`, 2 casas).
- Janelas calculadas em `America/Sao_Paulo`: `90d` = `[hoje − 90 dias, hoje]`, `12m` = `[hoje − 12 meses, hoje]`.
- Nota educativa/CVM permanente na tela de inflação, exatamente como no §5.4 do spec.
- Acessibilidade WCAG 2.2 AA: alternância explícita **Gráfico / Tabela**, legenda HTML fora do SVG (`aria-hidden="true"`), símbolos + texto (não depender só de cor), alvos `≥ 48 px`.
- Linguagem neutra: zero ocorrências de `/barato|economi|melhor|vencedor/i` em `messages.pt-BR.ts`.
- Ajuda contextual: dicas em `web/src/shared/help/messages.pt-BR.ts` com `≤ 140` caracteres, `≤ 2` frases e sem palavras de `LOSS` (`helpCoverage.test.ts` e `shared/help/messages.test.ts`).
- `check:chunks`: `initialKb <= 200`, `chunkKb <= 260`. PT-BR na UI e docs; inglês em código, endpoints e commits.

## Review Focus

1. **Três preços no mesmo dia gerando dízima periódica (ex.: `10.00`, `10.00`, `10.01` ÷ 3):** média diária com `MathContext.DECIMAL128` sem `ArithmeticException` (Task 2: `threePricesSameDayUseDecimal128MeanWithoutArithmeticException`).
2. **Consistência entre `/products/{id}/history?window=12m` e `/inflation?window=12m`:** quando há vários preços no mesmo dia, `summary.variationPercent` do histórico é idêntico ao `variationPercent` do produto em `/inflation` (Task 3: `historyVariationMatchesBasketInflationOn12m`).
3. **Módulo `indicators` desligado, `IPCA_12M` ausente ou `stale`:** API retorna `MODULE_OFF` / `UNAVAILABLE` / `STALE` sem erro 4xx/5xx, e a tela continua mostrando a variação pessoal com explicação calma (Task 3: `indicatorsModuleOffOrMissingOrStaleDegradesGracefully`; Task 6: `handlesModuleOffUnavailableAndStale`).
4. **Pontos de unidade incompatível no histórico de um produto (ex.: produto `KG` com um registro antigo em `UN`):** ponto é mantido na lista com `normalizedUnitPrice = null`, liga `hasIncompatibleUnits = true`, e fica fora do `summary` (Task 2: `excludesIncompatibleUnitsFromAggregation`; Task 3: `incompatibleUnitHistoryPointsAreKeptButExcludedFromSummary`).
5. **Alternância Gráfico/Tabela e legenda HTML acessível sem hover:** SVG fica `aria-hidden="true"`, legenda usa símbolos e rótulos em HTML fora do SVG, e a tabela exibe todos os pontos sem depender de tooltip (Task 6: `chartToggleAndAccessibleHtmlLegendWorkWithoutHover`).

---

### Task 1: `InflationReference` em `indicators` e dependência em `markets`

**Files:**

- Create: `api/src/main/java/br/com/liberdadefamilia/indicators/InflationReference.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/indicators/InflationSnapshot.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/indicators/internal/JdbcInflationReference.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/markets/package-info.java` (`allowedDependencies = {"workspace", "billing", "indicators", "shared"}`)
- Test: `api/src/test/java/br/com/liberdadefamilia/indicators/InflationReferenceIT.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/ApplicationModulesTest.java` (executar)

**Interfaces:**

- Produces:
  - `public interface InflationReference { Optional<InflationSnapshot> latestIpca12m(); }`
  - `public record InflationSnapshot(String code, String value, LocalDate referenceDate, String sourceName, String sourceRef, @Nullable String sourceUrl, @Nullable Instant updatedAt, boolean stale) {}`
  - Valores fixos: `code = "IPCA_12M"`, `sourceName = "Banco Central do Brasil"`, `sourceRef = "13522"`, `value` formatado com `IndicatorCode.IPCA_12M.decimals()` (`2`, `RoundingMode.HALF_UP`), `stale = Staleness.isStale(series.lastSuccessAt(), clock.instant(), ZoneId.of("America/Sao_Paulo"))`.

- [ ] **Step 1: Escrever os testes** em `InflationReferenceIT`:
  - `returnsEmptyWhenNoIpcaPointsExist`: limpa pontos de `IPCA_12M` → `latestIpca12m()` retorna `Optional.empty()`.
  - `returnsFormattedSnapshotAndStaleness`: insere ponto `4.567` com `last_success_at` recente → `value = "4.57"`, `code = "IPCA_12M"`, `sourceName = "Banco Central do Brasil"`, `sourceRef = "13522"`, `stale = false`; com `last_success_at` antigo (> 3 dias úteis) → `stale = true`.
- [ ] **Step 2: Rodar e ver falhar.** Run (em `api/`): `./gradlew test --tests '*InflationReferenceIT'`. Expected: FAIL.
- [ ] **Step 3: Implementar** `InflationReference`, `InflationSnapshot`, `JdbcInflationReference` (lendo `IndicatorRepository.allSeries()`, `recentPoints(IPCA_12M, 1)`, `latestSourceUrl(IPCA_12M)`) e atualizar `markets/package-info.java`.
- [ ] **Step 4: Rodar e ver passar.** Run: `./gradlew test --tests '*InflationReferenceIT' --tests '*ApplicationModulesTest'`. Expected: PASS (zero ciclo).
- [ ] **Step 5: Commit** `feat(indicators): expose read-only InflationReference for markets`.

---

### Task 2: `DailyPriceMeans` e `BasketInflationCalculator` (domínio puro)

**Files:**

- Create: `api/src/main/java/br/com/liberdadefamilia/markets/domain/DailyPriceMeans.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/markets/domain/BasketInflationCalculator.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/markets/domain/BasketInflationCalculatorTest.java`

**Interfaces:**

- Consumes: `UnitNormalizer` (13.1 Task 1).
- Produces:
  - `DailyPriceMeans`:
    - `record Observation(LocalDate observedOn, BigDecimal normalizedUnitPrice)`
    - `record DailyPoint(LocalDate date, BigDecimal meanPrice)`
    - `static List<DailyPoint> aggregateByDay(List<Observation> observations) → List<DailyPoint>` (ordenado por `date`, média aritmética com `MathContext.DECIMAL128`)
    - `static @Nullable BigDecimal variationPercentHighPrecision(BigDecimal firstMean, BigDecimal lastMean)` (`((last - first) / first) * 100` em escala `8`, `HALF_EVEN`, `MathContext.DECIMAL128` na divisão; `null` se `firstMean <= 0`)
    - `static @Nullable BigDecimal variationPercentRounded(List<DailyPoint> dailyPoints)` (`null` se `< 2` dias; escala `2`, `HALF_EVEN`).
  - `BasketInflationCalculator`:
    - `static final int MIN_COMPARABLE_PRODUCTS = 3;`
    - `static final int MIN_SPAN_DAYS = 30;`
    - `enum Status { OK, INSUFFICIENT_DATA }`
    - `record ProductSample(UUID productId, String productName, ProductUnit productUnit, List<PriceEntry> entries)`
    - `record PriceEntry(LocalDate observedOn, BigDecimal unitPrice, ProductUnit unit)`
    - `record ProductResult(UUID productId, String productName, ProductUnit canonicalUnit, LocalDate firstDate, BigDecimal firstPrice, LocalDate lastDate, BigDecimal lastPrice, long spanDays, BigDecimal variationPercent)`
    - `record Result(Status status, @Nullable String methodology, @Nullable BigDecimal personalVariationPercent, int comparableCount, int requiredCount, int excludedShortSpanCount, int incompatibleProductCount, List<ProductResult> products)`
    - `static Result compute(List<ProductSample> samples) → Result` (`methodology = "EQUAL_WEIGHT_MEAN"` quando `OK`, `null` quando `INSUFFICIENT_DATA`; `products` ordenado por `productName`).

- [ ] **Step 1: Escrever os testes** em `BasketInflationCalculatorTest`:
  - `threePricesSameDayUseDecimal128MeanWithoutArithmeticException`: 3 preços no mesmo dia (`10.00`, `10.00`, `10.01`) e outro dia 35 dias depois → sem exceção e média exata em `DECIMAL128`.
  - `fewerThanThreeEligibleReturnsInsufficientData`: 2 produtos elegíveis → `status = INSUFFICIENT_DATA`, `personalVariationPercent = null`, `comparableCount = 2`, `requiredCount = 3`.
  - `excludesShortSpanUnder30Days`: produto com intervalo de 29 dias → `excludedShortSpanCount = 1`; 30 dias exatos → elegível.
  - `excludesIncompatibleUnitsFromAggregation`: produto `KG` com 1 registro `UN` e 2 em `G`/`KG` → `incompatibleProductCount = 1`, cálculo usa apenas os compatíveis.
  - `computesEqualWeightSimpleMeanWithHalfEven`: 3 produtos com variações `+10%`, `+20%`, `0%` → `personalVariationPercent = 10.00`, `methodology = "EQUAL_WEIGHT_MEAN"`.
  - `normalizesGramsAndKilogramsAcrossHistory`: produto `G` com preço inicial `0.0200/G` (`20.00/KG`) e final `22.00/KG` 40 dias depois → `variationPercent = 10.00`.
- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*BasketInflationCalculatorTest'`. Expected: FAIL.
- [ ] **Step 3: Implementar** `DailyPriceMeans` e `BasketInflationCalculator` (puro: zero Spring/JDBC/rede).
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(markets): add pure daily price means and basket inflation calculator`.

---

### Task 3: Endpoints `/products/{id}/history` e `/inflation` + OpenAPI + `RoleMatrixIT`

**Files:**

- Modify: `api/src/main/java/br/com/liberdadefamilia/markets/internal/PriceRepository.java` (adicionar `historyForProduct(ws, productId, from, to)` e `workspacePricesInWindow(ws, from, to)`)
- Modify: `api/src/main/java/br/com/liberdadefamilia/markets/internal/MarketViews.java` (`ProductHistoryView`, `HistorySummaryView`, `HistoryPointView`, `BasketInflationView`, `InflationProductView`, `IpcaStatus`)
- Modify: `api/src/main/java/br/com/liberdadefamilia/markets/internal/MarketsOpenApiConfig.java` (embrulhar nullable `$ref` de `ProductHistoryView.summary` e `BasketInflationView.ipca12m`)
- Create: `api/src/main/java/br/com/liberdadefamilia/markets/internal/HistoryException.java` (`422 history.window_invalid`)
- Create: `api/src/main/java/br/com/liberdadefamilia/markets/internal/ProductHistoryService.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/markets/internal/BasketInflationService.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/markets/internal/PriceAnalyticsController.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/markets/ProductHistoryIT.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/markets/MarketsInflationIT.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/RoleMatrixIT.java`

**Interfaces:**

- Consumes: `InflationReference` (Task 1), `DailyPriceMeans` e `BasketInflationCalculator` (Task 2), `UnitNormalizer` (13.1 Task 1), `Modules.isEnabled(ws, ModuleKey.INDICATORS)`.
- Produces:
  - `GET /v1/workspaces/{ws}/markets/products/{id}/history?window=90d|12m` (padrão `12m`) → `ProductHistoryView(productId, productName, productUnit, canonicalUnit, window, hasIncompatibleUnits, @Nullable HistorySummaryView summary, List<HistoryPointView> points)`.
  - `GET /v1/workspaces/{ws}/markets/inflation?window=12m` (padrão `12m`; qualquer valor != `"12m"` → `422 history.window_invalid`) → `BasketInflationView(window, periodStart, periodEnd, status, methodology, @Nullable String personalVariationPercent, int comparableCount, int requiredCount, int excludedShortSpanCount, int incompatibleProductCount, IpcaStatus ipcaStatus, @Nullable InflationSnapshot ipca12m, List<InflationProductView> products)`.

- [ ] **Step 1: Escrever os testes** em `ProductHistoryIT`, `MarketsInflationIT` e `RoleMatrixIT`:
  - `ProductHistoryIT`:
    - `returnsChronologicalHistoryWithReceiptAndQuickSources`: verifica `observed_on ASC, created_at ASC, id ASC`, `source = "RECEIPT"` vs `"QUICK"`, `90d` exclui registros mais antigos que 90 dias.
    - `incompatibleUnitHistoryPointsAreKeptButExcludedFromSummary`: produto `KG` com 1 ponto `UN` e 2 pontos `G`/`KG` → `hasIncompatibleUnits = true`, ponto `UN` tem `normalizedUnitPrice = null`, `summary` usa apenas pontos compatíveis.
    - `returns404ForOtherWorkspaceAnd422ForInvalidWindow`.
    - `historyVariationMatchesBasketInflationOn12m`: cria cenário com 3 produtos (um com 3 preços no mesmo dia em `10.00`/`10.00`/`10.01`) → `ProductHistoryView.summary.variationPercent` (`12m`) == `BasketInflationView.products[i].variationPercent`.
  - `MarketsInflationIT`:
    - `indicatorsModuleOffOrMissingOrStaleDegradesGracefully`: testa os 4 estados (`MODULE_OFF`, `UNAVAILABLE`, `STALE`, `OK`) mantendo `personalVariationPercent` íntegro em todos.
  - `RoleMatrixIT`: ambos os GETs liberados para `OWNER`, `ADULT`, `YOUTH`, `VIEWER` e `404` para outra família.
- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*ProductHistoryIT' --tests '*MarketsInflationIT' --tests '*RoleMatrixIT'`. Expected: FAIL.
- [ ] **Step 3: Implementar** queries em `PriceRepository` (com `LEFT JOIN markets/osm_markets` para nome/ref e `(r.receipt_id is not null)`), services, controller e `MarketsOpenApiConfig`.
- [ ] **Step 4: Rodar e ver passar.** Run: `./gradlew test --tests '*ProductHistoryIT' --tests '*MarketsInflationIT' --tests '*RoleMatrixIT' --tests '*ApplicationModulesTest'`. Expected: PASS.
- [ ] **Step 5: Commit** `feat(markets): add product history and basket inflation endpoints`.

---

### Task 4: Extrair `EChart` enxuto para `web/src/shared/ui/EChart.tsx`

**Files:**

- Move/Create: `web/src/shared/ui/EChart.tsx` (copiado de `web/src/features/dashboard/EChart.tsx`, **sem** exportar em `web/src/shared/ui/index.ts`, **mantendo** exatamente os 6 módulos atuais)
- Move/Create: `web/src/shared/ui/EChart.test.tsx`
- Delete: `web/src/features/dashboard/EChart.tsx` e `web/src/features/dashboard/EChart.test.tsx`
- Modify: `web/src/features/dashboard/DashboardPage.tsx` (importar de `@/shared/ui/EChart`)

**Interfaces:**

- Produces: `export function EChart({ option, height, onItemClick }: EChartProps)` em `@/shared/ui/EChart` (fora do barrel `@/shared/ui`). Allowlist estrito: `PieChart`, `LineChart`, `BarChart`, `GridComponent`, `DatasetComponent`, `SVGRenderer`.

- [ ] **Step 1: Atualizar o teste** em `web/src/shared/ui/EChart.test.tsx` (movido de `dashboard/EChart.test.tsx`) e confirmar que `DashboardPage.test.tsx` continua passando.
- [ ] **Step 2: Mover `EChart.tsx` e atualizar import** em `DashboardPage.tsx`; garantir que `web/src/shared/ui/index.ts` **não** importa `EChart`.
- [ ] **Step 3: Rodar testes e checar orçamento de pacote.** Run (em `web/`): `pnpm vitest run src/shared/ui/EChart.test.tsx src/features/dashboard/DashboardPage.test.tsx && pnpm build && node scripts/check-chunks.mjs`. Expected: PASS; `initialKb <= 200`, `chunkKb <= 260`.
- [ ] **Step 4: Commit** `refactor(ui): extract lean EChart outside shared barrel`.

---

### Task 5: Cliente API web, chaves de cache e rotas/ajuda

**Files:**

- Modify: `web/src/shared/api/schema.ts` (regenerar via OpenAPI)
- Modify: `web/src/shared/api/markets.ts` (`ProductHistory`, `BasketInflation`, `getProductHistory`, `getBasketInflation`, `marketsKeys.productHistory`, `marketsKeys.inflation`)
- Modify: `web/src/shared/help/catalog.ts` (`TipId`, `screenTips`, `routeHelp`)
- Modify: `web/src/shared/help/messages.pt-BR.ts` (`tips.productHistory`, `tips.basketInflation`)
- Test: `web/src/shared/live/invalidation.test.ts` (estender `prefixesMatchTheRealMarketsKeys` para checar as 2 novas chaves)

**Interfaces:**

- Produces:
  - `marketsKeys.productHistory(ws: string, id: string, window: '90d' | '12m')` = `[...marketsKeys.all(ws), 'products', { view: 'history', id, window }]`
  - `marketsKeys.inflation(ws: string)` = `[...marketsKeys.all(ws), 'products', { view: 'inflation' }]`
  - `routeHelp['/mais/feira/produtos/:id/historico'] = { tip: 'product-history' }`
  - `routeHelp['/mais/feira/inflacao'] = { tip: 'basket-inflation' }`
  - Dicas PT-BR (`≤ 140` caracteres, `≤ 2` frases, sem palavras de `LOSS`):
    - `'tips.productHistory': 'Acompanhe como o preço mudou em cada mercado ao longo do tempo. Alterne para tabela quando preferir.'`
    - `'tips.basketInflation': 'Compara a média simples dos seus preços com o IPCA 12 meses. É apenas educativo.'`

- [ ] **Step 1: Atualizar `invalidation.test.ts`** verificando que `marketsKeys.productHistory(...)` e `marketsKeys.inflation(...)` casam com o prefixo `['markets', 'products']` de `'shopping-list'`.
- [ ] **Step 2: Rodar e ver falhar.** Run (em `web/`): `pnpm vitest run src/shared/live/invalidation.test.ts`. Expected: FAIL.
- [ ] **Step 3: Regenerar `schema.ts`, adicionar funções/chaves em `markets.ts` e entradas em `help/catalog.ts` e `help/messages.pt-BR.ts`.**
- [ ] **Step 4: Rodar e ver passar.** Run (em `web/`): `pnpm vitest run src/shared/live/invalidation.test.ts src/shared/help/messages.test.ts`. Expected: PASS.
- [ ] **Step 5: Commit** `feat(markets-web): add history and inflation api client and help tips`.

---

### Task 6: Telas `ProductHistoryPage` e `BasketInflationPage` (gráfico SVG + legenda HTML + tabela acessível)

**Files:**

- Create: `web/src/features/markets/percent.ts` (formatação de percentual com sinal em PT-BR)
- Create: `web/src/features/markets/history/ProductHistoryPage.tsx`
- Create: `web/src/features/markets/inflation/BasketInflationPage.tsx`
- Modify: `web/src/features/markets/MarketsRoutes.tsx` (rotas lazy `produtos/:id/historico` e `inflacao`)
- Modify: `web/src/features/markets/products/ProductsPage.tsx` (link para histórico por produto + link para `/mais/feira/inflacao`)
- Modify: `web/src/features/markets/FeiraPage.tsx` (link para `/mais/feira/inflacao`)
- Modify: `web/src/features/markets/messages.pt-BR.ts`
- Test: `web/src/features/markets/history/ProductHistoryPage.test.tsx`
- Test: `web/src/features/markets/inflation/BasketInflationPage.test.tsx`

**Interfaces:**

- Consumes: `EChart` (`@/shared/ui/EChart`), `SourceStamp` (`@/shared/ui/SourceStamp`), `PageTip` (`@/shared/help`), `getProductHistory`/`getBasketInflation`/`marketsKeys` (Task 5).
- Nota educativa/CVM exata em `BasketInflationPage` (copiada do §5.4 do spec):

  > `"Esta comparação é apenas educativa. Ela mostra a média simples da variação dos produtos que a família registrou com pelo menos 30 dias de intervalo, sem pesar quanto foi comprado de cada um. O IPCA 12 meses é medido pelo IBGE para uma cesta fixa de consumo e divulgado pelo Banco Central; não é recomendação financeira nem de investimento."`

- [ ] **Step 1: Escrever os testes:**
  - `ProductHistoryPage.test.tsx`:
    - `chartToggleAndAccessibleHtmlLegendWorkWithoutHover`: carrega histórico com 2 mercados, verifica legenda HTML (símbolos distintos + nomes) fora do contêiner `aria-hidden="true"`, alterna botão **Gráfico / Tabela** (`aria-pressed`) e confirma todas as linhas (data, mercado, origem `Nota`/`Rápido`, preço original e normalizado) na tabela semântica.
    - `switchesBetween90dAnd12mAndWarnsIncompatibleUnits`: troca para `90 dias`, verifica nova query; com `hasIncompatibleUnits = true` exibe aviso calmo.
  - `BasketInflationPage.test.tsx`:
    - `showsPersonalBasketVsIpcaWithSourceStampAndCvmNote`: verifica barras horizontais neutras (via mock de `EChart`), alternância para tabela, `SourceStamp` com `"Banco Central do Brasil"` e texto exato da nota educativa/CVM.
    - `handlesModuleOffUnavailableAndStale`: `MODULE_OFF` explica que Indicadores está desligado sem bloquear a variação pessoal; `UNAVAILABLE` explica ausência de coleta; `STALE` mantém `SourceStamp` com aviso de desatualizado; `INSUFFICIENT_DATA` mostra `comparableCount / requiredCount`.
- [ ] **Step 2: Rodar e ver falhar.** Run (em `web/`): `pnpm vitest run src/features/markets/history/ProductHistoryPage.test.tsx src/features/markets/inflation/BasketInflationPage.test.tsx`. Expected: FAIL.
- [ ] **Step 3: Implementar:**
  - `percent.ts`: `formatSignedPercent(value: string)` usando `Intl.NumberFormat('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2, signDisplay: 'exceptZero' })` + `'%'`.
  - `ProductHistoryPage.tsx` (`<PageTip id="product-history" />`): seletor `90 dias` / `12 meses`, resumo (primeiro/último/mín/máx/variação), toggle `Gráfico` / `Tabela`, `EChart` com séries por mercado (símbolos `circle`, `rect`, `triangle`, `diamond` + traço), legenda HTML acessível fora do SVG e tabela HTML semântica.
  - `BasketInflationPage.tsx` (`<PageTip id="basket-inflation" />`): toggle `Gráfico` / `Tabela`, `EChart` barras horizontais neutras (cesta pessoal vs `IPCA_12M`), tabela com produtos elegíveis, `SourceStamp` do Banco Central e nota educativa/CVM sempre visível.
  - Registrar rotas lazy em `MarketsRoutes.tsx` e links em `ProductsPage.tsx` e `FeiraPage.tsx`.
- [ ] **Step 4: Rodar verificação completa da 13.2:**
  - `web/`: `pnpm vitest run src/features/markets/ src/app/helpCoverage.test.ts src/shared/help/messages.test.ts && pnpm build && node scripts/check-chunks.mjs`
  - `api/`: `./gradlew test --tests '*indicators*' --tests '*markets*' --tests '*ApplicationModulesTest'`
  - Expected: todos `PASS`; `initialKb <= 200`, `chunkKb <= 260`.
- [ ] **Step 5: Commit** `feat(markets-web): add product history and basket inflation pages`.

---

## Verificação da entrega 13.2

- `ApplicationModulesTest` confirma zero ciclo com `markets → indicators` e nenhum acesso a `indicators.internal`.
- Variação `12m` do histórico bate exatamente com `/markets/inflation` (helper diário `MathContext.DECIMAL128`).
- `EChart` extraído fora do barrel `shared/ui/index.ts`, sem `TooltipComponent`/`LegendComponent`.
- `messagesNeutral.test.ts`, `helpCoverage.test.ts`, `shared/help/messages.test.ts` e `check:chunks` verdes.
