# Liberdade · Plano 13.3: Modelos de lista e comparação dividida entre dois mercados — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** a terceira entrega do Plano 13 (Feira v2).

- Migração `V50__feira_v2_templates.sql` (ou próximo número sequencial livre na `main`) criando `shopping_list_templates`, `shopping_list_template_items` e o índice `price_records_by_workspace_date`.
- CRUD completo de modelos de lista (incluindo "Salvar lista atual como modelo") e aplicação idempotente na lista única ativa (`POST .../apply`, liberada para `YOUTH`, respeitando `MAX_ITEMS = 300`).
- Preservação de itens de modelos ao juntar produtos em `ProductMergeService`.
- Seção neutra "Dividir a lista entre dois mercados" (`splitTwoMarkets` com subconjunto `tied` e diferenças consistentes com os totais arredondados) em `ComparisonCalculator`, `CompareService` e `ComparePage`.
- Exportação `feira-modelos.csv` + chave `"shoppingListTemplates"` no JSON + bump de `FORMAT_VERSION` (`+1` sobre a `main`), e dica em `help/catalog.ts`.

**Architecture:**

- **Banco (`V50`):** `shopping_list_templates` (único por `(workspace_id, lower(btrim(name)))`, `created_by` com `ON DELETE SET NULL`), `shopping_list_template_items` (FKs compostas `ON DELETE CASCADE`) e índice `price_records_by_workspace_date`.
- **`markets/domain`:** `ComparisonCalculator.splitTwoMarkets(...)` (ou parte do `Comparison`) calcula `first`, `second`, `tied`, `combinedTotal`, `differenceVsFirst` e `differenceVsSecond` somente quando há exatamente 2 mercados e `commonCount > 0`.
- **`markets/internal`:** `ShoppingListTemplateRepository`/`Service`/`Controller` sob `list.lockAdds(ws)`. `ProductMergeService` soma ou move `shopping_list_template_items` antes de apagar o produto removido. `JdbcMarketsExport` implementa `listTemplates(ws)`.
- **`privacy`:** `ExportService` gera `feira-modelos.csv`, inclui `"shoppingListTemplates"` no JSON e incrementa `FORMAT_VERSION` em `+1` sobre a `main`.
- **Web:** rota lazy `/mais/feira/modelos` (`ListTemplatesPage`), atalhos em `ShoppingListPage` e seção `SplitComparisonSection` em `ComparePage`.

**Tech Stack:** o mesmo dos Planos 10, 12, 13.1 e 13.2 (Spring Boot, JdbcClient, Flyway, React, react-query, react-intl, Vitest, MSW, OpenAPI). Sem dependências novas.

**Spec:** [Spec do Plano 13](../specs/2026-12-28-liberdade-plan-13-feira-v2-design.md) (§5.1, §5.2, §5.5, §5.6, §5.7). O spec é a autoridade.

## Pré-requisito de execução

- **Flyway sequencial (`out-of-order = false`):** as migrações `V40`–`V43` são do Plano 10 e `V44`–`V46` são do Plano 12. **`V50__feira_v2_templates.sql` só deve ir para a `main` depois que `V44`–`V46` estiverem mescladas**; se não estiverem ou houver outra migração posterior, usar o próximo número sequencial livre na `main` ao abrir o PR (nunca habilitar `out-of-order`).
- **`FORMAT_VERSION`:** conferir `ExportService.FORMAT_VERSION` na `main` no momento do PR e somar exatamente `+1` (na base atual está em `11`; após Planos 12.1–12.3 pode estar em `14` → viraria `15`).
- Executar depois da [13.1](2027-01-01-liberdade-plan-13-1-quick-price-radius-units.md) (reutiliza a normalização `G ↔ KG` e `ML ↔ L` no `ComparisonCalculator`).

## Decisões deste plano (D1 a D7)

- **D1. Lista única mantida:** modelos não criam várias listas ativas. `apply` mescla na lista ativa com `INSERT ... ON CONFLICT (workspace_id, product_id) DO NOTHING`, preservando quantidade e estado marcado dos itens que já estão lá e colocando novos no final (`max(position) + 1`).
- **D2. `apply` atômico e teto `MAX_ITEMS = 300`:** sob `list.lockAdds(ws)`, calcula quantos produtos do modelo ainda não estão na lista. Se `atual + novos > ShoppingListService.MAX_ITEMS`, falha atomicamente com `422 list.full` (zero itens inseridos). Publica `ShoppingListChanged(ws)` apenas quando `addedCount > 0`.
- **D3. Limites de modelos:** máximo `20` modelos por família (`422 template.limit_reached`) e `100` itens por modelo (`422 template.too_many_items`), verificados sob `list.lockAdds(ws)`. `fromCurrentList = true` exige lista não vazia e `<= 100` itens e recusa `items` junto (`422 template.invalid_items`).
- **D4. Junção de produtos preserva modelos:** `ProductMergeService.merge` executa `moveTemplateItems(ws, keepId, removeId)` antes do `DELETE FROM products`. Em modelos com os dois produtos, soma `quantity` (recusando com `422 list.quantity_too_large` se `>= QUANTITY_LIMIT`) na linha de `keepId` e apaga `removeId`; em modelos com apenas `removeId`, atualiza `product_id = keepId`.
- **D5. Empate neutro e consistência aritmética na divisão em 2 mercados:** `splitTwoMarkets` só existe quando `chosen.size() == 2` e `commonCount > 0`. Compara o custo exato da linha (normalizado se aplicável) sem arredondar: menor vai para `first` ou `second`; igual vai para `tied`. `combinedTotal` soma custos escolhidos exatos e arredonda uma vez (`HALF_EVEN`, 2 casas). `differenceVsFirst = totalFirst - combinedTotal` e `differenceVsSecond = totalSecond - combinedTotal` são calculados **a partir dos totais arredondados** exibidos na mesma tela para não haver divergência de 1 centavo aos olhos da família.
- **D6. Exportação de modelo vazio:** `feira-modelos.csv` tem colunas `modelo_id`, `nome`, `criado_em`, `atualizado_em`, `produto_id`, `quantidade`, `posicao`. Um modelo sem itens sai como **uma linha** com `produto_id`, `quantidade` e `posicao` vazios. Quantidades usam `fourDecimals` (4 casas e vírgula, como `feira-lista.csv`).
- **D7. Auditoria cotidiana:** operações de modelos não gravam conteúdo de lista em logs ou `audit_events` (mesma política de `ShoppingListService`).

## Global Constraints

- Todas as rotas novas usam `@RequiresModule(ModuleKey.MARKETS)` e `@RequiresPlan(value = PlanKey.FAMILY, openWhileBillingOff = true)`.
- Papéis: `GET /list/templates` (`OWNER`, `ADULT`, `YOUTH`, `VIEWER`); `POST`/`PATCH`/`DELETE /list/templates` (`OWNER`, `ADULT`); `POST /list/templates/{id}/apply` (`OWNER`, `ADULT`, `YOUTH`).
- Texto em `ComparePage` estritamente neutro: zero ocorrências de `/barato|economi|melhor|vencedor/i` (`messagesNeutral.test.ts`).
- Ajuda contextual: `/mais/feira/modelos` → `{ tip: 'list-templates' }` (`≤ 140` caracteres, `≤ 2` frases, sem `LOSS`).
- LGPD: `ON DELETE CASCADE` em workspace e `ON DELETE SET NULL (created_by)` na saída de membro; adicionar as 2 tabelas novas em `FamilyPurgeJobIT`.
- `check:chunks`: `initialKb <= 200`, `chunkKb <= 260`. PT-BR na UI e docs; inglês em código, SQL e commits.

## Review Focus

1. **Aplicação idempotente de modelo e teto atômico de `300` itens:** itens já na lista mantêm quantidade e estado marcado; aplicar modelo que levaria a lista a `301` itens falha atomicamente com `422 list.full` sem gravar nenhum item (Task 3: `applyTemplateIsIdempotentAndAtomicAt300Items`).
2. **Junção de produtos presentes em modelos:** modelo com ambos soma quantidades (ou recusa com `422 list.quantity_too_large`); modelo só com `removeId` troca para `keepId` sem cascata silenciosa (Task 4: `productMergePreservesTemplateItemsAcrossBothAndSingleCases`).
3. **Empate e consistência entre totais arredondados e diferenças na divisão em 2 mercados:** itens empatados caem em `tied`; `differenceVsFirst == totalFirst - combinedTotal` com os valores exibidos; `splitTwoMarkets` é `null` com 3 mercados ou 0 itens comuns (Task 2: `splitComparisonHandlesTiesAndConsistentRoundedDifferences`).
4. **Exportação de modelo vazio e preço rápido:** modelo sem itens sai com 1 linha e colunas de item vazias em `feira-modelos.csv`; preço rápido sai com `nota_id` vazio em `feira-precos.csv` (Task 5: `emptyTemplateExportsOneRowWithBlankItemColumns`).
5. **Nome único case-insensitive com `btrim` e saída de membro:** `" Compra do mês "` colide com `"compra do mês"` (`409 template.name_taken`); remover membro anula `shopping_list_templates.created_by` sem apagar o modelo (Task 1: `templateNameUniqueIgnoringCaseAndTrim`; Task 3: `templateNameUniquenessIgnoresCaseAndOuterSpaces`).

---

### Task 1: Migração `V50__feira_v2_templates.sql` e `FamilyPurgeJobIT`

**Files:**

- Create: `api/src/main/resources/db/migration/V50__feira_v2_templates.sql` (ou próximo número sequencial livre na `main`)
- Modify: `api/src/test/java/br/com/liberdadefamilia/workspace/FamilyPurgeJobIT.java:190-205` (incluir `shopping_list_templates`, `shopping_list_template_items`)
- Create: `api/src/test/java/br/com/liberdadefamilia/markets/ShoppingListTemplatesSchemaIT.java`
- Modify: `docs/data-model.md` (acrescentar bloco da migração da 13.3)

**Interfaces:**

- Produces (SQL exato do §5.5 do spec):
  - `shopping_list_templates(id, workspace_id, name, created_by, created_at, updated_at)` + `UNIQUE (workspace_id, id)` + FK `(workspace_id, created_by) REFERENCES memberships(workspace_id, id) ON DELETE SET NULL (created_by)` + `CREATE UNIQUE INDEX shopping_list_templates_name_once ON shopping_list_templates (workspace_id, lower(btrim(name)))`.
  - `shopping_list_template_items(id, workspace_id, template_id, product_id, quantity numeric(19,4) > 0, position int)` + `UNIQUE (workspace_id, template_id, product_id)` + FKs compostas `ON DELETE CASCADE`.
  - `CREATE INDEX price_records_by_workspace_date ON price_records (workspace_id, observed_on DESC)`.

- [ ] **Step 1: Escrever os testes** em `ShoppingListTemplatesSchemaIT`:
  - `templateNameUniqueIgnoringCaseAndTrim`: `" Compra do mês "` e `"compra do mês"` no mesmo workspace → violação; em workspaces distintos → ok.
  - `memberRemovalSetsCreatedByToNull`: apagar `membership` mantém modelo com `created_by = null`.
  - `workspaceDeletionCascadesTemplatesAndItems`: apagar workspace remove ambos.
  - `checksHoldNameAndQuantityLimits`: nome vazio/`> 60` chars e `quantity <= 0` → violação.
- [ ] **Step 2: Rodar e ver falhar.** Run (em `api/`): `./gradlew test --tests '*ShoppingListTemplatesSchemaIT'`. Expected: FAIL.
- [ ] **Step 3: Escrever `V50__feira_v2_templates.sql`**, atualizar `FamilyPurgeJobIT` e `docs/data-model.md`.
- [ ] **Step 4: Rodar e ver passar.** Run: `./gradlew test --tests '*ShoppingListTemplatesSchemaIT' --tests '*FamilyPurgeJobIT'`. Expected: PASS.
- [ ] **Step 5: Commit** `feat(markets): add shopping list templates schema and price date index (v50)`.

---

### Task 2: Comparação dividida neutra em `ComparisonCalculator`, `CompareService` e `MarketsOpenApiConfig`

**Files:**

- Modify: `api/src/main/java/br/com/liberdadefamilia/markets/domain/ComparisonCalculator.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/markets/internal/CompareService.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/markets/internal/MarketViews.java` (`SplitComparisonView`, `SplitBucketView`, `SplitTiedView`, campo `@Nullable SplitComparisonView splitTwoMarkets` em `CompareView`)
- Modify: `api/src/main/java/br/com/liberdadefamilia/markets/internal/MarketsOpenApiConfig.java` (embrulhar nullable `$ref` de `CompareView.splitTwoMarkets`)
- Test: `api/src/test/java/br/com/liberdadefamilia/markets/domain/ComparisonCalculatorTest.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/markets/CompareIT.java`

**Interfaces:**

- Produces:
  - `ComparisonCalculator.SplitTwoMarkets(Set<UUID> firstIds, BigDecimal firstSubtotal, Set<UUID> secondIds, BigDecimal secondSubtotal, Set<UUID> tiedIds, BigDecimal tiedSubtotal, BigDecimal combinedTotal, BigDecimal differenceVsFirst, BigDecimal differenceVsSecond)`
  - `ComparisonCalculator.computeSplit(List<ItemPrices> items, List<UUID> markets, Comparison comparison) → @Nullable SplitTwoMarkets` (retorna `null` se `markets.size() != 2` ou `comparison.commonCount() == 0`).
  - `MarketViews.SplitComparisonView(SplitBucketView first, SplitBucketView second, SplitTiedView tied, String combinedTotal, String differenceVsFirst, String differenceVsSecond)`.
  - `SplitBucketView(String ref, @Nullable String name, int itemCount, String subtotal, List<UUID> productIds)`.
  - `SplitTiedView(int itemCount, String subtotal, List<UUID> productIds)`.

- [ ] **Step 1: Escrever os testes:**
  - Em `ComparisonCalculatorTest`:
    - `splitComparisonHandlesTiesAndConsistentRoundedDifferences`: 3 itens comuns (1 menor em A, 1 menor em B, 1 empatado) + caso com frações onde `sum(rounded)` diferiria de `rounded(sum)` → verifica `tied`, `combinedTotal` arredondado uma vez `HALF_EVEN`, e `differenceVsFirst == totals.get(A) - combinedTotal`, `differenceVsSecond == totals.get(B) - combinedTotal`.
    - `splitComparisonUsesNormalizedUnitPrices`: produto em `G`, `quantity = 500`, preço em `G` vs `KG` → escolhe o menor custo normalizado.
    - `splitComparisonNullForThreeMarketsOrNoCommon`.
  - Em `CompareIT`: `returnsSplitTwoMarketsOnlyWhenTwoMarketsHaveCommonItems`.
- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*ComparisonCalculatorTest' --tests '*CompareIT'`. Expected: FAIL.
- [ ] **Step 3: Implementar** `computeSplit`, conectar em `CompareService.compare`, adicionar `splitTwoMarkets` em `CompareView` e registrar nullable `$ref` em `MarketsOpenApiConfig`.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(markets): add neutral split comparison for two markets`.

---

### Task 3: CRUD e aplicação idempotente de modelos + `RoleMatrixIT`

**Files:**

- Create: `api/src/main/java/br/com/liberdadefamilia/markets/internal/TemplateException.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/markets/internal/ShoppingListTemplateRepository.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/markets/internal/ShoppingListTemplateService.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/markets/internal/ShoppingListTemplateController.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/markets/internal/MarketViews.java` (`ListTemplateView`, `TemplateItemView`, `CreateTemplateRequest`, `UpdateTemplateRequest`, `TemplateItemInput`, `ApplyTemplateView`, `TemplatesView`)
- Test: `api/src/test/java/br/com/liberdadefamilia/markets/ShoppingListTemplatesIT.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/RoleMatrixIT.java`

**Interfaces:**

- Consumes: `ShoppingListRepository.lockAdds`/`count`, `ProductRepository.exists`, `ShoppingListService.MAX_ITEMS` (`300`), `ShoppingListChanged`.
- Produces:
  - `GET /v1/workspaces/{ws}/markets/list/templates` (`OWNER`, `ADULT`, `YOUTH`, `VIEWER`) → `TemplatesView(List<ListTemplateView> templates)`.
  - `POST /v1/workspaces/{ws}/markets/list/templates` (`OWNER`, `ADULT`) → HTTP `201` `ListTemplateView`.
  - `PATCH /v1/workspaces/{ws}/markets/list/templates/{id}` (`OWNER`, `ADULT`) → `ListTemplateView`.
  - `DELETE /v1/workspaces/{ws}/markets/list/templates/{id}` (`OWNER`, `ADULT`) → HTTP `204`.
  - `POST /v1/workspaces/{ws}/markets/list/templates/{id}/apply` (`OWNER`, `ADULT`, `YOUTH`) → `ApplyTemplateView(UUID templateId, int addedCount, int skippedCount)`.
  - Códigos de erro em `TemplateException`: `template.not_found` (404), `template.name_invalid` (422), `template.name_taken` (409), `template.limit_reached` (422, máx 20), `template.too_many_items` (422, máx 100), `template.items_invalid` (422, duplicado / `fromCurrentList` com `items` / lista vazia ao salvar da lista atual).

- [ ] **Step 1: Escrever os testes** em `ShoppingListTemplatesIT` e `RoleMatrixIT`:
  - `crudAndLimitsEnforced`: cria, lista (ordenado por `lower(name), id`), edita nome e substitui itens, exclui (`204`); 21º modelo → `422 template.limit_reached`; 101º item → `422 template.too_many_items`.
  - `fromCurrentListCopiesActiveListAndRejectsEmptyOrItemsTogether`.
  - `templateNameUniquenessIgnoresCaseAndOuterSpaces`: `" Compra do mês "` colide com `"compra do mês"` → `409 template.name_taken` (tanto no POST quanto no PATCH).
  - `applyTemplateIsIdempotentAndAtomicAt300Items`: item já na lista mantém `quantity` e `checked_at`; novos entram ao final; segunda chamada retorna `addedCount = 0` e não publica `ShoppingListChanged`; lista com 299 itens + modelo com 2 novos → `422 list.full` e contagem segue 299.
  - `RoleMatrixIT`: todos os 5 endpoints conforme tabela do §5.2 do spec.
- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*ShoppingListTemplatesIT' --tests '*RoleMatrixIT'`. Expected: FAIL.
- [ ] **Step 3: Implementar** repository, service (todos os métodos mutantes sob `list.lockAdds(ws)`), exception e controller. Mapear `DuplicateKeyException` de `shopping_list_templates_name_once` para `409 template.name_taken`.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(markets): add shopping list templates CRUD and idempotent apply`.

---

### Task 4: Preservar itens de modelos em `ProductMergeService`

**Files:**

- Modify: `api/src/main/java/br/com/liberdadefamilia/markets/internal/ProductMergeService.java` (chamar `moveTemplateItems(workspaceId, keepId, removeId)` logo após `moveListItem`)
- Test: `api/src/test/java/br/com/liberdadefamilia/markets/ProductMergeIT.java`

**Interfaces:**

- Consumes: `shopping_list_template_items`, `ShoppingListRepository.QUANTITY_LIMIT`, `ShoppingListException.quantityTooLarge()`.

- [ ] **Step 1: Escrever o teste** em `ProductMergeIT`:
  - `productMergePreservesTemplateItemsAcrossBothAndSingleCases`:
    - modelo 1 contém `keepId` (qty `2`) e `removeId` (qty `3`) → após merge, modelo 1 mantém `keepId` com qty `5`;
    - modelo 2 contém apenas `removeId` (qty `4`) → após merge, modelo 2 aponta para `keepId` com qty `4`;
    - soma `>= QUANTITY_LIMIT` → `422 list.quantity_too_large` e nada é alterado.
- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*ProductMergeIT'`. Expected: FAIL.
- [ ] **Step 3: Implementar `moveTemplateItems(UUID ws, UUID keepId, UUID removeId)`** no mesmo padrão SQL de `moveListItem`: checar overflow por `template_id`, somar `quantity` e apagar `removeId` onde ambos existem no mesmo modelo, depois `UPDATE product_id = :keep` nos restantes.
- [ ] **Step 4: Rodar e ver passar.** Run: `./gradlew test --tests '*ProductMergeIT'`. Expected: PASS.
- [ ] **Step 5: Commit** `feat(markets): preserve shopping list template items during product merge`.

---

### Task 5: Exportação LGPD (`feira-modelos.csv`, JSON e bump de `FORMAT_VERSION`)

**Files:**

- Create: `api/src/main/java/br/com/liberdadefamilia/markets/ExportedListTemplate.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/markets/ExportedListTemplateItem.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/markets/MarketsExport.java` (`listTemplates(UUID workspaceId)`)
- Modify: `api/src/main/java/br/com/liberdadefamilia/markets/internal/JdbcMarketsExport.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/privacy/internal/ExportService.java` (`FORMAT_VERSION` `+1` sobre `main`, `"shoppingListTemplates"` no JSON, `feira-modelos.csv`)
- Create: `api/src/test/java/br/com/liberdadefamilia/privacy/ExportTemplatesIT.java`

**Interfaces:**

- Produces:
  - `public record ExportedListTemplate(UUID id, String name, Instant createdAt, Instant updatedAt, List<ExportedListTemplateItem> items) {}`
  - `public record ExportedListTemplateItem(UUID productId, BigDecimal quantity, int position) {}`
  - `feira-modelos.csv`: cabeçalho `modelo_id;nome;criado_em;atualizado_em;produto_id;quantidade;posicao`, quantidade com `fourDecimals` (coluna `5` como numérica).

- [ ] **Step 1: Escrever o teste** em `ExportTemplatesIT` (no padrão de `ExportShoppingListIT`):
  - `emptyTemplateExportsOneRowWithBlankItemColumns`: cria 1 modelo com 2 itens, 1 modelo vazio e 1 preço rápido (`receipt_id = null`) → `feira-modelos.csv` tem 3 linhas de dados (2 itens + 1 modelo vazio com `;;;` final); JSON contém `"shoppingListTemplates"` e `"formatVersion"` igual ao novo valor; `feira-precos.csv` tem `nota_id` vazio para o preço rápido.
- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*ExportTemplatesIT'`. Expected: FAIL.
- [ ] **Step 3: Implementar** records públicos, query em `JdbcMarketsExport` e exportação em `ExportService` (incrementando `FORMAT_VERSION` em **`+1` sobre a `main`**).
- [ ] **Step 4: Rodar e ver passar.** Run: `./gradlew test --tests '*ExportTemplatesIT' --tests '*ExportShoppingListIT' --tests '*ExportIT'`. Expected: PASS.
- [ ] **Step 5: Commit** `feat(privacy): export shopping list templates in feira-modelos.csv`.

---

### Task 6: Cliente API web, ajuda e `ListTemplatesPage` + atalhos em `ShoppingListPage`

**Files:**

- Modify: `web/src/shared/api/schema.ts` (regenerar via OpenAPI)
- Modify: `web/src/shared/api/markets.ts` (`ListTemplate`, `ApplyTemplateResult`, `marketsKeys.templates`, CRUD + `applyListTemplate`)
- Modify: `web/src/shared/help/catalog.ts` (`'list-templates'`, `routeHelp['/mais/feira/modelos']`)
- Modify: `web/src/shared/help/messages.pt-BR.ts` (`'tips.listTemplates'`)
- Create: `web/src/features/markets/list/useListTemplates.ts`
- Create: `web/src/features/markets/list/ListTemplatesPage.tsx`
- Create: `web/src/features/markets/list/SaveTemplateSheet.tsx`
- Modify: `web/src/features/markets/list/ShoppingListPage.tsx` (link `"Modelos"` e botão `"Salvar lista atual como modelo"`)
- Modify: `web/src/features/markets/MarketsRoutes.tsx` (rota lazy `modelos`)
- Modify: `web/src/features/markets/messages.pt-BR.ts`
- Test: `web/src/features/markets/list/ListTemplatesPage.test.tsx`
- Test: `web/src/features/markets/list/ShoppingListPage.test.tsx`

**Interfaces:**

- Produces:
  - `marketsKeys.templates(ws: string)` = `[...marketsKeys.all(ws), 'list', 'templates']` (invalida automaticamente pelo prefixo `['markets', 'list']`).
  - Dica PT-BR (`≤ 140` chars, `≤ 2` frases, sem `LOSS`): `'tips.listTemplates': 'Guarde cestas que a família repete. Aplicar copia só os itens que ainda não estão na lista.'`

- [ ] **Step 1: Escrever os testes:**
  - `ListTemplatesPage.test.tsx`:
    - `youthCanApplyButCannotCreateEditOrDelete`: `YOUTH` vê `"Aplicar na lista"` e recebe aviso calmo `"{added} itens adicionados. {skipped} já estavam na lista."`, sem botões de criar/editar/excluir; `VIEWER` só lê.
    - `ownerCreatesEditsAndDeletesTemplate`: cria modelo com itens via `ProductPicker`, renomeia/edita quantidade, exclui com confirmação.
  - `ShoppingListPage.test.tsx`:
    - `savesCurrentListAsTemplateForOwnerAndAdult`: botão `"Salvar lista atual como modelo"` aparece para `OWNER`/`ADULT` com lista não vazia, envia `{ name, fromCurrentList: true }`.
- [ ] **Step 2: Rodar e ver falhar.** Run (em `web/`): `pnpm vitest run src/features/markets/list/ListTemplatesPage.test.tsx src/features/markets/list/ShoppingListPage.test.tsx`. Expected: FAIL.
- [ ] **Step 3: Implementar** regeneração OpenAPI, hooks, `ListTemplatesPage` (`<PageTip id="list-templates" />`), `SaveTemplateSheet`, atalhos em `ShoppingListPage`, rota lazy e dicas de ajuda.
- [ ] **Step 4: Rodar e ver passar.** Run: `pnpm vitest run src/features/markets/list/ src/app/helpCoverage.test.ts src/shared/help/messages.test.ts`. Expected: PASS.
- [ ] **Step 5: Commit** `feat(markets-web): add shopping list templates page and save shortcut`.

---

### Task 7: Seção neutra "Dividir a lista entre dois mercados" em `ComparePage`

**Files:**

- Modify: `web/src/features/markets/compare/ComparePage.tsx` (componente interno `SplitComparisonSection`)
- Modify: `web/src/features/markets/messages.pt-BR.ts`
- Test: `web/src/features/markets/compare/ComparePage.test.tsx`
- Test: `web/src/features/markets/messagesNeutral.test.ts` (executar)

**Interfaces:**

- Consumes: `MarketComparison.splitTwoMarkets` (Task 2 e 6).
- Copy exato e neutro (§5.5 do spec, zero ocorrência de `/barato|economi|melhor|vencedor/i`):
  - Título: `"Dividir a lista entre dois mercados"`
  - Subtítulo: `"Considerando o menor preço registrado em cada item comum."`
  - Linhas: `"{market} ({n} itens): {subtotal}"`, `"Mesmo preço nos dois ({t} itens): {subtotal}"`, `"Total combinado: {combinedTotal}"`, `"Diferença em relação a comprar tudo em {market}: {difference}"`, e quando ambas forem `0,00`: `"Não há diferença entre dividir e comprar tudo em um só mercado."`
  - Nota de fonte: `"Com base nos últimos preços registrados pela família; valores e estoque podem variar na loja."`
  - Subconjuntos expansíveis via `<details>`/`<summary>` nativo acessível.

- [ ] **Step 1: Escrever o teste** em `ComparePage.test.tsx`:
  - `rendersNeutralSplitComparisonWithTieAndDetails`: 2 mercados com itens comuns + empate exibe título, subtotais, total combinado, diferenças e itens expansíveis em `<details>`; com ambas diferenças `0.00` exibe mensagem de sem diferença; com `splitTwoMarkets = null` (3 mercados) a seção não aparece.
- [ ] **Step 2: Rodar e ver falhar.** Run (em `web/`): `pnpm vitest run src/features/markets/compare/ComparePage.test.tsx`. Expected: FAIL.
- [ ] **Step 3: Implementar `SplitComparisonSection`** em `ComparePage.tsx` e mensagens em `messages.pt-BR.ts`.
- [ ] **Step 4: Rodar verificação completa da 13.3:**
  - `web/`: `pnpm vitest run src/features/markets/ src/app/helpCoverage.test.ts src/shared/help/messages.test.ts && pnpm build && node scripts/check-chunks.mjs`
  - `api/`: `./gradlew test --tests '*markets*' --tests '*Export*' --tests '*FamilyPurgeJobIT' --tests '*RoleMatrixIT' --tests '*ApplicationModulesTest'`
  - Expected: todos `PASS`; `initialKb <= 200`, `chunkKb <= 260`.
- [ ] **Step 5: Commit** `feat(markets-web): add neutral two-market split section to ComparePage`.

---

## Verificação da entrega 13.3

- `V50__feira_v2_templates.sql` (ou próximo número sequencial na `main`) aplicada com `out-of-order = false`.
- `ProductMergeService` preserva itens de modelos sem cascata silenciosa.
- `YOUTH` aplica modelos de forma idempotente; `MAX_ITEMS = 300` falha atomicamente.
- `ComparePage` exibe divisão neutra apenas com 2 mercados e `commonCount > 0`, passando em `messagesNeutral.test.ts`.
- `ExportService` entrega `feira-modelos.csv` (inclusive modelos vazios), chave JSON `"shoppingListTemplates"` e `FORMAT_VERSION` `+1` sobre a `main`.
