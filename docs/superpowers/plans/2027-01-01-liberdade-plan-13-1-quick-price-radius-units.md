# Liberdade · Plano 13.1: Preço rápido, raio de busca e normalização de unidades — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** a primeira entrega do Plano 13 (Feira v2).

- Registro rápido de preço avulso sem NFC-e (`POST /v1/workspaces/{ws}/markets/prices`), reaproveitando `price_records` com `receipt_id = NULL`, publicado via evento `PriceRecorded` para auditoria e SSE ao vivo.
- Componente reutilizável `QuickPriceSheet` acessível no cartão do mercado (`MarketPrices`), em `ProductsPage` e em `ShoppingListPage` (apenas `OWNER`/`ADULT`).
- Seletor de raio de busca (`1`, `2`, `3`, `5`, `10 km`; padrão `3 km`) em `FeiraPage`, salvo por pessoa no aparelho em `locationStore`.
- Normalização exata (`BigDecimal` via `movePointRight(3)` / `movePointLeft(3)`) de `G ↔ KG` e `ML ↔ L` no `ComparisonCalculator` e exibição calma de ambos os valores em `ComparePage`.

**Architecture:**

- **Domínio puro** (`markets/domain`): `UnitNormalizer` novo centraliza dimensões (`MASS`, `VOLUME`) e conversões decimais exatas para `ComparisonCalculator` (e será reutilizado na 13.2).
- **`markets/internal`:** sem migração de banco (`price_records.receipt_id` já é anulável desde `V41`). `PriceRepository.insert` aceita `@Nullable UUID receiptId`; `QuickPriceService` + `QuickPriceController` criam preço e produto/alias sob `list.lockAdds(ws)`, recusam mercado arquivado com `409 market.archived` e publicam `PriceRecorded`. `CompareService` repassa `products.unit` ao calculador e preenche `normalizedUnitPrice`/`normalizedUnit` quando houve conversão.
- **`audit` e `live`:** `AuditListeners` grava `price.recorded` (`target_type='MARKET'`, `metadata={"source":"QUICK"}`); `LiveRelay` emite `entity="shopping-list"` após o commit; a web invalida `['markets', 'prices']` junto com lista/comparação/produtos.
- **Web:** `locationStore` persiste `radiusKm`; `FeiraPage` ganha seletor de raio; `QuickPriceSheet` entra nas 3 telas existentes sem criar nova rota.

**Tech Stack:** o mesmo dos Planos 10 e 12 (Spring Boot, JdbcClient, Spring Modulith, React, react-query, react-intl, Vitest, MSW, OpenAPI/openapi-typescript). Sem dependências novas e sem migração Flyway.

**Spec:** [Spec do Plano 13](../specs/2026-12-28-liberdade-plan-13-feira-v2-design.md) (§5.1, §5.2, §5.3, §5.6, §5.7). O spec é a autoridade.

## Pré-requisito de execução

Antes da Task 1, o implementador confere contra a `main`:

- `price_records.receipt_id` continua `uuid NULL` em `V41__receipts.sql` (nenhuma migração nova nesta entrega);
- `MarketSearchService` já aceita `radiusKm` entre `1` e `10` (padrão `3`);
- `PriceRepository.insert`, `ComparisonCalculator`, `CompareService`, `MarketRuleException.archived()`, `ShoppingListRepository.lockAdds`, `ProductMatcher`, `ProductPicker` e `invalidation.ts` existem como descritos.
- Se o Plano 12.1 já tiver entrado na `main`, confirmar que `FamilyProductView.lastPrice` continua funcionando automaticamente com linhas `receipt_id = NULL` (§5.7 do spec).

## Decisões deste plano (D1 a D8)

- **D1. Sem tabela nova de preços:** `price_records` já aceita `receipt_id = NULL` (com FK composta). `PriceRepository.insert` passa `@Nullable UUID receiptId` com `Types.OTHER` quando nulo. Assim último preço, comparação, histórico (13.2), junção de produtos, sugestão do Plano 12 e `feira-precos.csv` enxergam preços rápidos automaticamente.
- **D2. Mercado arquivado recusado (`409 market.archived`):** diferente de notas NFC-e já emitidas (que aceitam mercado arquivado como histórico), preço rápido captura preço atual na gôndola/feira. Reaproveita o código existente `market.archived`, generalizando o texto de `MarketRuleException.archived()` para não falar apenas de conversão.
- **D3. Auditoria e SSE mínimos:** `PriceRecorded(workspaceId, priceId, marketId, productId, actorUserId)` gera `audit_events` com `action="price.recorded"`, `target_type="MARKET"`, `target_id=event.marketId()` e `metadata=Map.of("source", "QUICK")`. Nenhum preço, nome de produto ou coordenada entra em auditoria ou logs. `LiveRelay` envia a notificação existente `"shopping-list"` com `new Everyone()` e `ModuleKey.MARKETS`.
- **D4. Invalidação sem pesar no bundle inicial:** `web/src/shared/live/invalidation.ts` declara `const marketsPrices = ['markets', 'prices'] as const` (sem importar `shared/api/markets.ts`) e inclui no mapa de `'shopping-list'`. `invalidation.test.ts` garante que bate com `marketsKeys.prices(ws, ref)`.
- **D5. Compatibilidade de `ComparisonCalculator.ItemPrices`:** adiciona `@Nullable ProductUnit productUnit` como 4º campo e mantém construtor de 3 argumentos (passando `null`). Se todos os mercados tiverem a mesma unidade literal, o cálculo fica idêntico ao atual. Se diferirem dentro da mesma dimensão (`G`/`KG` ou `ML`/`L`), exige que `productUnit` pertença à mesma dimensão para converter; caso contrário (`productUnit == null` ou `UN`/`CX`/`PCT`/`DZ`), o item vai para `unitMismatch` para não adivinhar fator `1000×` na `quantity` da lista.
- **D6. Conversão decimal exata:** `G → KG` e `ML → L` multiplicam `unitPrice` por `1000` (`movePointRight(3)`) e dividem `quantity` por `1000` (`movePointLeft(3)`). Sem divisão aproximada e sem arredondamento intermediário; apenas o total de cada mercado é arredondado para 2 casas (`HALF_EVEN`).
- **D7. `radiusKm` local e estrito:** `StoredLocation.radiusKm?: 1 | 2 | 3 | 5 | 10`. Qualquer valor fora do conjunto em `localStorage` cai em `3`. `writeLocation` e `patchLocation` preservam `radiusKm` ao trocar modo ou consentimento. Fica em `liberdade.markets.<userId>` e é limpo no sign-out.
- **D8. Resolução de produto no preço rápido:** com `newProductName`, normaliza com `TextNorm.normalize`, tenta alias no mercado (`ProductMatcher.match(null, norm, known)`), depois `products.findByNormalizedName(workspaceId, norm)` (para não duplicar produto criado pela lista sem nota), e só então cria o produto com `unit` do pedido + alias (com `discard` defensivo em corrida, igual a `ReceiptSaveService`).

## Global Constraints

- Rotas novas usam `@RequiresModule(ModuleKey.MARKETS)` e `@RequiresPlan(value = PlanKey.FAMILY, openWhileBillingOff = true)`.
- `POST /v1/workspaces/{ws}/markets/prices`: apenas `OWNER` e `ADULT`. `YOUTH` e `VIEWER` recebem `403` e não veem os botões de preço rápido.
- Dinheiro: `numeric(19,4)`, `BigDecimal` com `HALF_EVEN` só no arredondamento final (2 casas em totais e exibição; 4 casas em `unitPrice` e `normalizedUnitPrice` na API, ADR-0006).
- Fuso horário: data padrão e trava de data futura usam `America/Sao_Paulo`.
- Privacidade: coordenadas continuam saindo com no máximo 2 casas decimais (`POST /markets/search`); nenhum valor monetário, nome de produto ou coordenada em log/auditoria.
- Linguagem neutra em `web/src/features/markets/messages.pt-BR.ts`: zero ocorrências de `/barato|economi|melhor|vencedor/i` (`messagesNeutral.test.ts`).
- Acessibilidade WCAG 2.2 AA (alvos `≥ 48 px`, foco visível). Sem gravação offline na fila (`shared/api/markets.ts` segue fora do barrel).
- Orçamento de pacote: `check:chunks` com `initialKb <= 200` e `chunkKb <= 260`.
- PT-BR calmo e neutro na interface e documentação; inglês em código, endpoints e commits. Sem nomes reais de lojas, pessoas ou bancos.

## Review Focus

1. **Mercado arquivado no preço rápido:** recusa com `409` (`market.archived`), diferente de notas NFC-e que aceitam mercado arquivado como histórico (Task 3: `archivedMarketRefusedForQuickPrice`).
2. **Produto cadastrado como `UN` com preços em `G` e `KG`:** não adivinha `1000×` na `quantity` da lista; mantém o item em `unitMismatch` com orientação neutra (Task 2: `productUnitOutsideDimensionStaysMismatch`; Task 7: `showsConvertedPriceAndMismatchHint`).
3. **Preço unitário fracionado em `G`/`ML` (ex.: `0.0375`/g, `quantity = 500`):** converte sem arredondamento intermediário via `movePointRight(3)`/`movePointLeft(3)` (`37.5000`/kg × `0.5` kg = `18.75`) (Task 1: `convertsWithoutIntermediateRounding`; Task 2: `fractionalUnitPriceNormalizedWithoutRounding`).
4. **`radiusKm` inválido ou alterado em `localStorage` e preservação ao trocar modo:** valor `7` ou `"5"` cai em `3`; valor válido `5` permanece após `writeLocation`/`patchLocation` (Task 5: `invalidRadiusKmFallsBackAndValidIsPreserved`).
5. **Papéis `YOUTH`/`VIEWER` e data futura em `America/Sao_Paulo`:** `YOUTH`/`VIEWER` recebem `403` na API e não veem ações de preço rápido nas 3 telas; `observedOn` = amanhã em `America/Sao_Paulo` retorna `422 price.date_invalid` (Task 3: `futureDateRefusedAndRoleMatrixEnforced`; Task 6: `quickPriceHiddenForYouthAndViewer`).

---

### Task 1: `UnitNormalizer` no domínio de `markets`

**Files:**

- Create: `api/src/main/java/br/com/liberdadefamilia/markets/domain/UnitNormalizer.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/markets/domain/UnitNormalizerTest.java`

**Interfaces:**

- Consumes: `ProductUnit` (`UN`, `KG`, `G`, `L`, `ML`, `CX`, `PCT`, `DZ`).
- Produces:
  - `enum Dimension { MASS, VOLUME, EXACT }`
  - `record NormalizedPrice(BigDecimal unitPrice, ProductUnit unit, boolean converted)`
  - `UnitNormalizer.dimensionOf(ProductUnit unit) → Dimension` (`G`/`KG` → `MASS`, `ML`/`L` → `VOLUME`, demais → `EXACT`)
  - `UnitNormalizer.canonicalUnit(ProductUnit unit) → ProductUnit` (`G` → `KG`, `ML` → `L`, demais → própria)
  - `UnitNormalizer.compatible(ProductUnit a, ProductUnit b) → boolean` (`a == b`, ou ambas `MASS`, ou ambas `VOLUME`)
  - `UnitNormalizer.normalizePrice(BigDecimal unitPrice, ProductUnit unit) → NormalizedPrice` (`G`/`ML` usam `unitPrice.movePointRight(3)`, `converted = true`; demais mantêm `unitPrice`, `converted = false`)
  - `UnitNormalizer.normalizeQuantity(BigDecimal quantity, ProductUnit unit) → BigDecimal` (`G`/`ML` usam `quantity.movePointLeft(3)`; demais mantêm `quantity`)

- [ ] **Step 1: Escrever os testes** em `UnitNormalizerTest`:
  - `mapsDimensionsAndCanonicalUnits`: `G`/`KG` → `MASS`/`KG`; `ML`/`L` → `VOLUME`/`L`; `UN`/`CX`/`PCT`/`DZ` → `EXACT`/própria.
  - `compatibilityChecksOnlySameDimension`: `compatible(G, KG)` true, `compatible(ML, L)` true, `compatible(KG, L)` false, `compatible(G, UN)` false, `compatible(CX, PCT)` false, `compatible(UN, UN)` true.
  - `convertsWithoutIntermediateRounding`: `normalizePrice(new BigDecimal("0.0375"), G)` → `unitPrice` compareTo `"37.5000"`, `unit = KG`, `converted = true`; `normalizePrice(new BigDecimal("0.0049"), ML)` → `"4.9000"`, `L`, `true`; `normalizeQuantity(new BigDecimal("500"), G)` → `"0.5"`; `normalizeQuantity(new BigDecimal("250"), ML)` → `"0.25"`.
  - `exactUnitsStayUntouched`: `UN`, `CX`, `PCT`, `DZ`, `KG`, `L` retornam `converted = false` e o mesmo `BigDecimal`.

- [ ] **Step 2: Rodar e ver falhar.** Run (em `api/`): `./gradlew test --tests '*UnitNormalizerTest'`. Expected: FAIL (classe não existe).
- [ ] **Step 3: Implementar `UnitNormalizer`** usando `movePointRight(3)` e `movePointLeft(3)` (zero divisão e zero `RoundingMode`).
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(markets): add exact unit normalizer for mass and volume`.

---

### Task 2: Normalização de unidades em `ComparisonCalculator`, `CompareService` e `MarketViews`

**Files:**

- Modify: `api/src/main/java/br/com/liberdadefamilia/markets/domain/ComparisonCalculator.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/markets/internal/CompareService.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/markets/internal/MarketViews.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/markets/domain/ComparisonCalculatorTest.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/markets/CompareIT.java`

**Interfaces:**

- Consumes: `UnitNormalizer` (Task 1).
- Produces:
  - `ComparisonCalculator.ItemPrices(UUID productId, BigDecimal quantity, Map<UUID, PricePoint> byMarket, @Nullable ProductUnit productUnit)` + construtor de 3 args delegando com `null`.
  - `MarketViews.ComparePriceView(String ref, String unitPrice, ProductUnit unit, LocalDate observedOn, boolean old, @Nullable String normalizedUnitPrice, @Nullable ProductUnit normalizedUnit)` (`normalizedUnitPrice` com 4 casas quando convertido; ambos `null` quando não houve conversão).

- [ ] **Step 1: Escrever os testes unitários** em `ComparisonCalculatorTest`:
  - `normalizesGramsAndKilogramsWhenProductUnitMatchesDimension`: produto `G`, `quantity = 500`, mercado A `0.0400/G`, mercado B `35.0000/KG` → item em `common`, `totals.get(A) = 20.00`, `totals.get(B) = 17.50`.
  - `normalizesMillilitersAndLiters`: produto `L`, `quantity = 2`, mercado A `0.0065/ML`, mercado B `6.0000/L` → `common`, `A = 13.00`, `B = 12.00`.
  - `fractionalUnitPriceNormalizedWithoutRounding`: produto `G`, `quantity = 500`, mercado A `0.0375/G`, mercado B `38.0000/KG` → `A = 18.75`, `B = 19.00`.
  - `sameLiteralUnitKeepsOriginalCalculation`: dois mercados em `G` (mesmo com `productUnit = G` ou `UN`) → mantém `unitPrice × quantity` sem conversão.
  - `productUnitOutsideDimensionStaysMismatch`: produto `UN`, `quantity = 2`, mercado A `0.0400/G`, mercado B `35.0000/KG` → item em `unitMismatch`, fora de `common` e dos totais.
  - `crossDimensionStillMismatch`: `KG` vs `L`, `L` vs `CX` → `unitMismatch`.
- [ ] **Step 2: Escrever o teste de integração** em `CompareIT`: `comparesConvertedUnitsAndExposesNormalizedFields` — produto em `G`, quantidade `500`, preço em `G` no mercado A e em `KG` no mercado B → `commonCount = 1`, totais exatos, preço em `G` volta com `unitPrice = "0.0400"`, `unit = "G"`, `normalizedUnitPrice = "40.0000"`, `normalizedUnit = "KG"`; preço em `KG` volta com `normalizedUnitPrice = null`, `normalizedUnit = null`.
- [ ] **Step 3: Rodar e ver falhar.** Run: `./gradlew test --tests '*ComparisonCalculatorTest' --tests '*CompareIT'`. Expected: FAIL.
- [ ] **Step 4: Implementar:**
  - Em `ComparisonCalculator.compute`: se `units.size() > 1`, checa se todas têm a mesma dimensão conversível (`MASS` ou `VOLUME`) **e** `item.productUnit() != null` na mesma dimensão. Se sim, soma `UnitNormalizer.normalizePrice(...).unitPrice() × UnitNormalizer.normalizeQuantity(item.quantity(), item.productUnit())`. Senão, adiciona em `mismatch`.
  - Em `CompareService`: passa `ProductUnit.valueOf(row.unit())` em `ItemPrices`; em `priceView`, quando o item usou conversão (preços de mercados escolhidos diferem em unidade mas compartilham dimensão compatível com `row.unit()`), preenche `normalizedUnitPrice` (`setScale(4, HALF_EVEN).toPlainString()`) e `normalizedUnit` para pontos convertidos (`G` ou `ML`).
- [ ] **Step 5: Rodar e ver passar.** Run: `./gradlew test --tests '*ComparisonCalculatorTest' --tests '*CompareIT'`. Expected: PASS.
- [ ] **Step 6: Commit** `feat(markets): normalize G/KG and ML/L in price comparison`.

---

### Task 3: Backend do preço rápido (`POST /v1/workspaces/{ws}/markets/prices`), `PriceRecorded`, auditoria e SSE

**Files:**

- Create: `api/src/main/java/br/com/liberdadefamilia/markets/PriceRecorded.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/markets/internal/QuickPriceException.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/markets/internal/QuickPriceService.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/markets/internal/QuickPriceController.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/markets/internal/PriceRepository.java:44-69` (`@Nullable UUID receiptId`, `Types.OTHER` quando nulo)
- Modify: `api/src/main/java/br/com/liberdadefamilia/markets/internal/MarketRuleException.java:72-75` (generalizar mensagem de `archived()`)
- Modify: `api/src/main/java/br/com/liberdadefamilia/markets/internal/MarketViews.java` (`RecordQuickPriceRequest`, `QuickPriceView`)
- Modify: `api/src/main/java/br/com/liberdadefamilia/audit/internal/AuditListeners.java` (`on(PriceRecorded)`)
- Modify: `api/src/main/java/br/com/liberdadefamilia/live/internal/LiveRelay.java` (`on(PriceRecorded)`)
- Test: `api/src/test/java/br/com/liberdadefamilia/markets/QuickPriceIT.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/RoleMatrixIT.java`

**Interfaces:**

- Consumes: `MarketRepository.ensureOsmRow`/`findByRef`, `ProductRepository`, `ShoppingListRepository.lockAdds`, `PriceRepository.insert`, `ProductMatcher`, `TextNorm`, `Clock` (`America/Sao_Paulo`).
- Produces:
  - `public record PriceRecorded(UUID workspaceId, UUID priceId, UUID marketId, UUID productId, UUID actorUserId) {}`
  - `PriceRepository.insert(UUID workspaceId, UUID marketId, UUID productId, @Nullable UUID receiptId, LocalDate observedOn, String unit, @Nullable BigDecimal quantity, BigDecimal unitPrice, UUID createdBy) → UUID` (usa `returning id` para preencher `QuickPriceView.id` e `PriceRecorded.priceId`; `ReceiptSaveService` continua compilando ignorando o retorno).
  - `POST /v1/workspaces/{ws}/markets/prices` → HTTP `201` com `QuickPriceView(UUID id, String marketRef, UUID productId, String productName, ProductUnit unit, @Nullable String quantity, String unitPrice, LocalDate observedOn, String source)` (`source = "QUICK"`, `unitPrice` com 4 casas).
  - `RecordQuickPriceRequest(@NotNull String marketRef, @Nullable UUID productId, @Nullable String newProductName, @NotNull ProductUnit unit, @Nullable String quantity, @NotNull String unitPrice, @Nullable LocalDate observedOn)`.
  - `QuickPriceException`: `productRequired()` (422 `price.product_required`), `dateInvalid()` (422 `price.date_invalid`), `priceInvalid()` (422 `price.price_invalid`), `quantityInvalid()` (422 `price.quantity_invalid`).

- [ ] **Step 1: Escrever os testes** em `QuickPriceIT` e adicionar rota em `RoleMatrixIT`:
  - `recordsQuickPriceForOsmAndFamilyMarkets`: cria linha em `markets` para `osm-node-...` e usa mercado `FAMILY` existente; `price_records.receipt_id IS NULL`; HTTP `201` com `source = "QUICK"` e `unitPrice` com 4 casas.
  - `createsProductAndAliasOrReusesNormalizedName`: `newProductName = "Tomate Exemplo"` cria produto com `unit` do pedido + alias; repetir com `"tomate exemplo"` no mesmo mercado ou em outro mercado reusa o mesmo `productId` sem duplicar.
  - `validatesXorPriceQuantityAndDate`: `productId` e `newProductName` ambos presentes ou ausentes → `422 price.product_required`; `unitPrice` `"0"` / `"-1"` / `"1.12345"` → `422 price.price_invalid`; `quantity` `"0"` / `"abc"` → `422 price.quantity_invalid`.
  - `futureDateRefusedAndRoleMatrixEnforced`: `observedOn` = hoje + 1 dia em `America/Sao_Paulo` → `422 price.date_invalid`; `observedOn = null` grava hoje em `America/Sao_Paulo`; `RoleMatrixIT` confirma `OWNER`/`ADULT` → 201, `YOUTH`/`VIEWER` → 403, outra família → 404.
  - `archivedMarketRefusedForQuickPrice`: mercado com `archived_at != null` → `409` com `code = "market.archived"`.
  - `writesPrivacySafeAuditAndPublishesLiveNotice`: grava `audit_events` com `action = "price.recorded"`, `target_type = "MARKET"`, `target_id = marketId`, `metadata = {"source":"QUICK"}` (sem preço, nome ou coordenada); `LiveRelay` publica `LiveChange("shopping-list", null)` após commit quando `MARKETS` está ligado.
- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*QuickPriceIT' --tests '*RoleMatrixIT'`. Expected: FAIL.
- [ ] **Step 3: Implementar:**
  - `PriceRepository.insert` com `@Nullable UUID receiptId` (`.param("receipt", receiptId, Types.OTHER)`) e `returning id` (`.query(UUID.class).single()`).
  - `MarketRuleException.archived()` com mensagem neutra: `"Este mercado está arquivado e não aceita esta ação."` (conferir se algum teste existente afirma o texto antigo antes de editar).
  - `QuickPriceService.record(WorkspaceMember member, RecordQuickPriceRequest req)` seguindo os 7 passos do §5.3 do spec (validação → `list.lockAdds(ws)` → resolve mercado / recusa arquivado → resolve produto por id/alias/nome normalizado → `prices.insert` com `receiptId = null` → publica `PriceRecorded` → retorna `QuickPriceView`).
  - `QuickPriceController` com `@RequiresModule(ModuleKey.MARKETS)`, `@WorkspaceScoped(allow = {OWNER, ADULT})`, `@RequiresPlan(value = PlanKey.FAMILY, openWhileBillingOff = true)`.
  - `AuditListeners.on(PriceRecorded)` e `LiveRelay.on(PriceRecorded)` (`AFTER_COMMIT`, `new Everyone()`, `ModuleKey.MARKETS`).
- [ ] **Step 4: Rodar e ver passar.** Run: `./gradlew test --tests '*QuickPriceIT' --tests '*RoleMatrixIT' --tests '*ReceiptSaveIT' --tests '*ApplicationModulesTest'`. Expected: PASS.
- [ ] **Step 5: Commit** `feat(markets): add quick price recording endpoint, audit and live notice`.

---

### Task 4: Contrato API web, invalidação ao vivo e tipos

**Files:**

- Modify: `web/src/shared/api/schema.ts` (regenerar via comando OpenAPI do projeto)
- Modify: `web/src/shared/api/markets.ts` (`QuickPriceBody`, `QuickPrice`, `recordQuickPrice`, `useRecordQuickPrice`)
- Modify: `web/src/shared/live/invalidation.ts` (`marketsPrices = ['markets', 'prices'] as const`)
- Test: `web/src/shared/live/invalidation.test.ts`

**Interfaces:**

- Consumes: OpenAPI da Task 2 e Task 3.
- Produces:
  - `export type QuickPriceBody = Schemas['RecordQuickPriceRequest']`
  - `export type QuickPrice = Schemas['QuickPriceView']`
  - `export function recordQuickPrice(ws: string, body: QuickPriceBody): Promise<QuickPrice>`
  - `invalidationPrefixes('shopping-list')` inclui `['markets', 'prices']` antes/junto com `list`, `compare`, `products`.

- [ ] **Step 1: Atualizar o teste** em `web/src/shared/live/invalidation.test.ts`:
  - `shoppingListInvalidatesListCompareProductsAndPrices`: espera `[['markets', 'list'], ['markets', 'compare'], ['markets', 'products'], ['markets', 'prices']]`.
  - `prefixesMatchTheRealMarketsKeys`: inclui `marketsKeys.prices('ws1', 'osm-node-1')`.
- [ ] **Step 2: Rodar e ver falhar.** Run (em `web/`): `pnpm vitest run src/shared/live/invalidation.test.ts`. Expected: FAIL.
- [ ] **Step 3: Implementar:**
  - Regenerar `web/src/shared/api/schema.ts` pelo script de OpenAPI do repositório.
  - Adicionar `recordQuickPrice` e tipos em `web/src/shared/api/markets.ts` (sem exportar no barrel `shared/api/index.ts`).
  - Adicionar `const marketsPrices = ['markets', 'prices'] as const` em `web/src/shared/live/invalidation.ts` e incluir em `PREFIXES['shopping-list']`.
- [ ] **Step 4: Rodar e ver passar.** Run (em `web/`): `pnpm vitest run src/shared/live/invalidation.test.ts`. Expected: PASS.
- [ ] **Step 5: Commit** `feat(markets-web): add quick price api client and live invalidation`.

---

### Task 5: Seletor de raio (`1–10 km`) em `locationStore` e `FeiraPage`

**Files:**

- Modify: `web/src/features/markets/locationStore.ts`
- Modify: `web/src/features/markets/FeiraPage.tsx`
- Modify: `web/src/features/markets/messages.pt-BR.ts`
- Test: `web/src/features/markets/locationStore.test.ts`
- Test: `web/src/features/markets/FeiraPage.test.tsx`

**Interfaces:**

- Produces:
  - `export type SearchRadiusKm = 1 | 2 | 3 | 5 | 10`
  - `export const SEARCH_RADII: readonly SearchRadiusKm[] = [1, 2, 3, 5, 10]`
  - `StoredLocation.radiusKm?: SearchRadiusKm`
  - `readRadiusKm(location: StoredLocation | null): SearchRadiusKm` (retorna `3` quando ausente/inválido)

- [ ] **Step 1: Escrever os testes:**
  - Em `locationStore.test.ts`:
    - `invalidRadiusKmFallsBackAndValidIsPreserved`: grava `{ mode: 'approximate', point: ..., radiusKm: 7 }` → `readLocation` descarta `radiusKm` (cai em `3`); grava `radiusKm: 5`, depois `writeLocation` mudando modo e `patchLocation({ mapConsent: true })` → `radiusKm` continua `5`.
  - Em `FeiraPage.test.tsx`:
    - `sendsSelectedRadiusKmToSearchAndPersistsPerUser`: seleciona `"10 km"`, verifica requisição `POST /markets/search` com `radiusKm: 10`, filtra lista com `10 km` e persiste em `liberdade.markets.<userId>`.
- [ ] **Step 2: Rodar e ver falhar.** Run (em `web/`): `pnpm vitest run src/features/markets/locationStore.test.ts src/features/markets/FeiraPage.test.tsx`. Expected: FAIL.
- [ ] **Step 3: Implementar:**
  - `locationStore.ts`: valida `radiusKm` em `readLocation` (somente `1 | 2 | 3 | 5 | 10`), preserva em `writeLocation` e `patchLocation`.
  - `FeiraPage.tsx`: adiciona `<select>` acessível (rótulo `"Raio"`, opções `1 km`, `2 km`, `3 km`, `5 km`, `10 km`, `min-h-12`), estado derivado de `location?.radiusKm ?? DEFAULT_RADIUS_KM`, persiste via `patchLocation` quando já existe `location` salva, e passa `radiusKm` para `useMarketSearch(ws, from, radiusKm)` e `listMarkets(search.data, from, radiusKm)`.
  - Chaves de mensagem em `messages.pt-BR.ts`: `'markets.radius.label': 'Raio de busca'`, `'markets.radius.option': '{km} km'`.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(markets-web): add configurable search radius selector`.

---

### Task 6: `QuickPriceSheet` nas 3 telas (`MarketPrices`, `ProductsPage`, `ShoppingListPage`)

**Files:**

- Create: `web/src/features/markets/QuickPriceSheet.tsx`
- Create: `web/src/features/markets/useQuickPrice.ts`
- Modify: `web/src/features/markets/MarketPrices.tsx`
- Modify: `web/src/features/markets/products/ProductsPage.tsx`
- Modify: `web/src/features/markets/list/ShoppingListPage.tsx`
- Modify: `web/src/features/markets/list/ListItemRow.tsx`
- Modify: `web/src/features/markets/messages.pt-BR.ts`
- Test: `web/src/features/markets/QuickPriceSheet.test.tsx`
- Test: `web/src/features/markets/MarketPrices.test.tsx`
- Test: `web/src/features/markets/products/ProductsPage.test.tsx`
- Test: `web/src/features/markets/list/ShoppingListPage.test.tsx`

**Interfaces:**

- Consumes: `recordQuickPrice`, `marketsKeys` (Task 4), `ProductPicker`, `Sheet`, `useMarketSearch`, `useMarketHome`, `readLocation`, `useToast`.
- Produces:
  - `QuickPriceSheetProps`: `{ ws: string; open: boolean; onClose: () => void; fixedMarket?: { ref: string; name: string | null }; fixedProduct?: { id: string; name: string; unit: ProductUnit }; knownMarkets?: ReadonlyArray<{ ref: string; name: string | null }> }`.
  - Invalidação ao salvar: `marketsKeys.prices(ws, marketRef)`, prefixo `['ws', ws, 'markets', 'products']`, `marketsKeys.list(ws)` e prefixo `['ws', ws, 'markets', 'compare']`.

- [ ] **Step 1: Escrever os testes:**
  - `QuickPriceSheet.test.tsx`:
    - `submitsQuickPriceWithFixedMarketAndProductPicker`: escolhe produto existente ou novo no `ProductPicker`, informa preço `"12,50"`, quantidade `"500"`, salva → envia `unitPrice: "12.50"`, `quantity: "500"`, `observedOn` padrão hoje em `America/Sao_Paulo`, exibe toast/mensagem `"Preço registrado. Ele não vira um gasto no orçamento."`.
    - `showsKnownAndNearbyMarketsWhenMarketNotFixed`: não aciona geolocalização sozinho; lista mercados conhecidos e oferece link para `/mais/feira`.
    - `showsErrorMessageOn409Archived`: `code: "market.archived"` mostra erro calmo em `role="alert"`.
  - `MarketPrices.test.tsx`, `ProductsPage.test.tsx`, `ShoppingListPage.test.tsx`:
    - `quickPriceHiddenForYouthAndViewer`: `YOUTH` e `VIEWER` não veem o botão `"Registrar preço rápido"` / ação por item; `OWNER` e `ADULT` veem e abrem o sheet pré-preenchido (e `MarketPrices` oculta quando `canRegister` é `false` / mercado arquivado).
- [ ] **Step 2: Rodar e ver falhar.** Run (em `web/`): `pnpm vitest run src/features/markets/QuickPriceSheet.test.tsx src/features/markets/MarketPrices.test.tsx src/features/markets/products/ProductsPage.test.tsx src/features/markets/list/ShoppingListPage.test.tsx`. Expected: FAIL.
- [ ] **Step 3: Implementar:**
  - `useQuickPrice(ws)`: `useMutation` chamando `recordQuickPrice` e invalidando as 4 chaves de cache.
  - `QuickPriceSheet.tsx`: usa `Sheet` + `ProductPicker` (quando `fixedProduct` não vem) + `<select>` de mercado (quando `fixedMarket` não vem; junta `knownMarkets` com mercados da busca cacheada/salva sem disparar `navigator.geolocation`) + campos preço unitário, unidade (padrão `fixedProduct?.unit ?? 'UN'`), quantidade opcional e data (`max` = hoje em `America/Sao_Paulo`). Mensagem de confirmação: `"Preço registrado. Ele não vira um gasto no orçamento."`.
  - Plugar em `MarketPrices` (botão `"Registrar preço rápido"` quando `canRegister`), `ProductsPage` (ação por produto quando `canWrite`) e `ShoppingListPage`/`ListItemRow` (ação no menu `⋯` quando `canRemove`, isto é, apenas `OWNER`/`ADULT`).
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(markets-web): add QuickPriceSheet to market card, products and list`.

---

### Task 7: Exibição de preços normalizados em `ComparePage` e verificação transversal

**Files:**

- Modify: `web/src/features/markets/compare/ComparePage.tsx`
- Modify: `web/src/features/markets/messages.pt-BR.ts`
- Test: `web/src/features/markets/compare/ComparePage.test.tsx`
- Test: `web/src/features/markets/messagesNeutral.test.ts` (executar)

**Interfaces:**

- Consumes: `ComparePriceView.normalizedUnitPrice` e `normalizedUnit` (Task 2 e 4).

- [ ] **Step 1: Escrever o teste** em `ComparePage.test.tsx`:
  - `showsConvertedPriceAndMismatchHint`: preço com `unitPrice: "0.0400"`, `unit: "G"`, `normalizedUnitPrice: "40.0000"`, `normalizedUnit: "KG"` renderiza o preço original e o equivalente (`equiv. R$ 40,00/kg`); item com `unitMismatch: true` exibe aviso neutro orientando a ajustar a unidade em Produtos.
- [ ] **Step 2: Rodar e ver falhar.** Run (em `web/`): `pnpm vitest run src/features/markets/compare/ComparePage.test.tsx`. Expected: FAIL.
- [ ] **Step 3: Implementar:**
  - Em `ComparePage.tsx`, dentro de `Result.line`: quando `price.normalizedUnitPrice !== null && price.normalizedUnit !== null`, renderizar `markets.compare.priceConverted` (`'{price}/{unit} · equiv. {normalizedPrice}/{normalizedUnit} ({date})'`).
  - Em `markets.compare.mismatch`, complementar com orientação neutra para ajustar a unidade do produto em Produtos quando não for possível converter (zero palavras vedadas por `messagesNeutral.test.ts`).
- [ ] **Step 4: Rodar verificação completa da 13.1:**
  - `web/`: `pnpm vitest run src/features/markets/ src/shared/live/invalidation.test.ts && pnpm build && node scripts/check-chunks.mjs`
  - `api/`: `./gradlew test --tests '*markets*' --tests '*RoleMatrixIT' --tests '*ApplicationModulesTest'`
  - Expected: todos `PASS`; `initial load <= 200 KB` gzip e todo chunk `<= 260 KB` gzip.
- [ ] **Step 5: Commit** `feat(markets-web): display normalized unit prices in comparison`.

---

## Verificação da entrega 13.1

- Registro rápido sem NFC-e funciona em mercado `OSM` e `FAMILY`, grava `receipt_id = NULL`, audita `price.recorded` sem vazar preço/nome/coordenada e dispara atualização ao vivo em outro aparelho.
- `radiusKm` (`1,2,3,5,10`, padrão `3`) persiste por aparelho em `locationStore`.
- `ComparisonCalculator` normaliza `G ↔ KG` e `ML ↔ L` com precisão exata quando `products.unit` está na mesma dimensão, mantendo `UN`/`CX`/`PCT`/`DZ` exatos e `unitMismatch` quando incompatível.
- `messagesNeutral.test.ts` e `check:chunks` verdes.
