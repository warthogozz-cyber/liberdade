# Liberdade · Plano 12.3: "Registrar venda" e vendas por produto — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** a terceira entrega do Plano 12.

- A tabela `transactions` ganha `venture_product_id` e `quantity`, validados pelo banco (FK composta
  para `venture_products` com `ON DELETE SET NULL (venture_product_id)`) e pelo serviço `ledger`.
- O projeto ganha a tela offline **"Registrar venda"** (`/mais/projetos/:id/vender`, disponível em
  qualquer status exceto `CLOSED`), que envia um lançamento `INCOME` normal pela fila offline
  (`Idempotency-Key`, UUIDv7), com padrões vindos da última venda daquele projeto.
- O detalhe do lançamento exibe `"Venda: 3 × <produto>"` ou `"Venda: 3 × (produto removido)"`.
- O **Real × planejado** ganha **"Vendas por produto"** (mês a mês no projeto mensal, total na
  temporada) e **"Outras receitas do projeto"** (receita sem produto ou de produto removido), e
  alimenta o payback real em unidades (`"Se pagou na unidade N"`) na temporada.
- Remover um produto que já tem vendas pede confirmação antes: `"As N vendas continuam no
orçamento, sem produto."`

**Architecture:**

- **`ledger` (sem depender de `ventures`):** respeita Spring Modulith (`allowedDependencies =
{"workspace", "shared", "billing"}`). A V46 adiciona as colunas e a FK composta
  `(workspace_id, venture_id, venture_product_id) → venture_products`; `TransactionService` valida
  regras de forma/tipo/edição e traduz violações de FK para `422`. `LedgerFigures` expõe as vendas
  por produto, contagens por produto e ordem cronológica para o payback real em unidades.
- **`ventures`:** `ProductView` ganha `salesCount`; `ActualVsPlanned` e `ActualVsPlannedController`
  passam a somar vendas por produto, `"Outras receitas do projeto"` e a unidade real de payback na
  temporada.
- **Web:** nova rota lazy `:id/vender` (`RegisterSalePage.tsx`), `useVenture` passa a persistir no
  dispositivo (`meta: { persist: true }`) para abrir offline; `TransactionDetailSheet` mostra a linha
  `"Venda: …"`; `TransactionForm` comum **não** ganha campos novos; `VentureForm` confirma remoção
  de produto com vendas; `ActualVsPlannedPage` exibe a tabela de vendas por produto.

**Tech Stack:** o mesmo dos Planos 9, 10, 12.1 e 12.2 (Spring Boot, Spring Modulith, JdbcClient,
Flyway, PostgreSQL 18, React, Dexie/outbox, react-query, react-intl, Vitest, MSW, Playwright). Sem
dependências novas.

**Spec:** [Spec do Plano 12](../specs/2026-11-29-liberdade-plan-12-ficha-tecnica-design.md),
aprovado pelo mantenedor em 2026-12-02. Este plano cobre a 12.3: §5.5 e a confirmação de remoção de
produto com vendas do §5.7 (e o payback real em unidades do §5.4 alimentado por `quantity`). O spec
é a autoridade.

## Pré-requisito de execução

Executar **somente depois** que o [Plano 12.1](2026-12-02-liberdade-plan-12-1-ficha-tecnica.md) e o
[Plano 12.2](2026-12-28-liberdade-plan-12-2-temporada.md) estiverem na `main` (sequência: 12.1 =
`V44__recipe_cost_sheet.sql` e `FORMAT_VERSION` `11 → 12`; 12.2 = `V45__venture_season.sql` e
`FORMAT_VERSION` `12 → 13`; **12.3 = `V46__transaction_venture_product.sql` e `FORMAT_VERSION`
`13 → 14`**). Antes da Task 1, conferir contra a `main`:

- a última migração é a `V45__venture_season.sql`;
- `ExportService.FORMAT_VERSION` é `13`;
- conferir em `V44__recipe_cost_sheet.sql` se `venture_products` já possui
  `UNIQUE (workspace_id, venture_id, id)` (se não possuir, a V46 adiciona);
- `ActualVsPlanned.computeSeason(..., @Nullable Integer paidBackUnit)` e `RealPayback.units` existem
  conforme a 12.2; `ProductView`, `VentureForm` (salvamento por id) e `LedgerFigures` existem
  conforme 12.1/12.2. Diferenças vão para o relatório.

## Decisões deste plano (D1 a D10)

- **D1. FK composta e ordem de triggers no PostgreSQL 18:** `ON DELETE SET NULL
(venture_product_id)` com FK composta é sintaxe válida desde o PostgreSQL 15 (e no PostgreSQL 18,
  cf. `ddl-constraints.html` §5.5.5). Porém, há uma sutileza crítica quando um **projeto inteiro** é
  excluído (`DELETE FROM ventures`): `transactions` tem `CHECK (venture_product_id IS NULL OR
(venture_id IS NOT NULL AND kind = 'INCOME'))`. Se a trigger RI da V31 (`ON DELETE SET NULL
(venture_id)`) disparar antes do cascade `ventures → venture_products` (`ON DELETE SET NULL
(venture_product_id)`) — o PostgreSQL ordena triggers RI por `tgname` alfabético
  (`RI_ConstraintTrigger_a_<oid>`), o que não é garantido após `pg_dump`/restore ou virada de dígitos
  de OID —, o `UPDATE` intermediário deixando `venture_id = NULL` e `venture_product_id != NULL`
  falha imediatamente com erro `23514` (CHECK não é deferível). Para tornar o comportamento 100%
  determinístico no PostgreSQL 18, a V46 cria também um trigger `BEFORE DELETE ON ventures` de 3
  linhas que anula `transactions.venture_product_id` daquele projeto (mantendo `quantity`) antes das
  ações de FK. Assim, excluir o produto anula só `venture_product_id`, e excluir o projeto sempre
  anula ambos os ids e preserva `quantity`.
- **D2. Fronteira Spring Modulith:** `ledger` **não** importa `ventures`. Toda checagem de produto
  pertencer ao mesmo projeto e família acontece pela FK composta
  `transactions_venture_product_fkey` no banco, traduzida em `TransactionService.translated(...)`
  para `422 transaction.venture-product-invalid`.
- **D3. Regras de gravação e idempotência em `ledger`:**
  - `POST /transactions`: `ventureProductId` e `quantity` devem vir **juntos** (ambos nulos ou ambos
    preenchidos); com eles, exige `ventureId != null`, `kind == INCOME`, `quantity` entre `1` e
    `100_000` e papel diferente de `YOUTH`. `sameContent(...)` passa a comparar também `ventureId`,
    `ventureProductId` e `quantity` (reenvio idêntico → `200`; mesmo id com produto/quantidade
    diferentes → `409`).
  - `PATCH /transactions/{id}`: o formulário comum não envia `ventureProductId` nem `quantity`, e o
    `UPDATE` preserva os valores armazenados. Se o lançamento atual tem `ventureProductId != null`
    ou `quantity != null` e o pedido tenta mudar `kind` para `EXPENSE`/`TRANSFER`, ou manda
    `clearVenture = true`, ou manda `ventureId` diferente do atual → `422
transaction.sale-kind-invalid` (`"Esta venda está ligada a um produto. Para mudar o tipo, apague
e lance de novo."`). Quem quiser trocar produto/quantidade/tipo apaga e registra de novo (§5.5).
  - `TransactionView.withoutVenture()` (visão do `YOUTH`) zera também `ventureProductId` e
    `quantity`.
- **D4. `ventureProductId` e `quantity` em `Outras receitas`:** no Real × planejado, entram em
  `"Vendas por produto"` apenas receitas confirmadas não excluídas com `venture_product_id IS NOT
NULL` (cujo produto existe). Receitas com `venture_product_id IS NULL` — seja lançamento comum
  marcado com o projeto, seja venda cujo produto foi apagado — entram em `"Outras receitas do
projeto"`. Sempre vale `Σ productSales.revenue + otherIncome == income`.
- **D5. Unidade real de payback na temporada:** em ordem cronológica `(occurred_on, created_at, id)`
  dos lançamentos confirmados não excluídos com `venture_id = :id` e `occurred_on <= :endDate`,
  acumula-se `running` (`+amount` para `INCOME`, `-amount` para `EXPENSE`) e `soldUnits` (`+quantity`
  quando `INCOME` e `quantity != null`). Quando `running` sai de `< 0` para `>= 0` pela primeira
  vez após uma venda com quantidade, `paidBackUnit = soldUnits` (inteiro positivo; se `soldUnits ==
0`, ou seja, só houve receita sem produto, `paidBackUnit = null` e a tela diz `"Se pagou nesta
temporada"`).
- **D6. Padrões da tela "Registrar venda" (sem configuração nova no servidor):** salvos em
  `localStorage` na chave `liberdade:last-sale:${workspaceId}:${ventureId}` (`{ accountId,
paymentMethod, categoryId }`, dentro de `try/catch` como `readLastAccount` de
  `TransactionForm.tsx`). Se a conta/categoria salva ainda estiver ativa, pré-preenche; senão:
  primeira conta ativa + categoria `INCOME` ativa de nome `"Vendas"` (sem diferenciar maiúsculas),
  ou a primeira categoria `INCOME` ativa. Forma de pagamento é opcional.
- **D7. Offline e rota lazy:** `useVenture(ws, id)` em `web/src/shared/api/ventures.ts` muda de
  `meta: { persist: false }` para `meta: { persist: true }`, garantindo que os produtos estejam no
  aparelho ao abrir `"Registrar venda"` sem sinal. A rota é `/mais/projetos/:id/vender` (lazy chunk
  em `VenturesRoutes.tsx`); em `web/src/shared/help/catalog.ts`, usa `{ inherits:
'/mais/projetos/:id' }` (mantendo `screenTips` com 20 itens em `catalog.test.ts`).
- **D8. Detalhe do lançamento:** exibe `"Venda: {qty} × {produto}"` quando `quantity != null` e o
  produto é encontrado em `useVenture`; exibe `"Venda: {qty} × (produto removido)"` quando
  `ventureId != null && quantity != null && ventureProductId == null` (ou produto ausente na lista).
  Se o projeto inteiro foi apagado (`ventureId == null && quantity != null`), o lançamento já não
  pertence a nenhum projeto e mostra `"Venda: {qty} × (produto removido)"` somente se `venturesOn`,
  mantendo o histórico sem link para projeto.
- **D9. Remoção de produto com vendas:** `ProductView` expõe `int salesCount` (contagem de
  transações não excluídas com aquele `venture_product_id`, lida via `LedgerFigures.ventureSaleCounts`).
  No `VentureForm`, se `salesCount > 0`, clicar em remover abre `ConfirmDialog` com
  `{count, plural, one {A # venda continua no orçamento, sem produto.} other {As # vendas continuam
no orçamento, sem produto.}}`; se `salesCount === 0`, remove direto.
- **D10. Exportação v14:** `FORMAT_VERSION` `13 → 14`. `ExportedTransaction` ganha
  `@Nullable UUID ventureProductId` e `@Nullable Integer quantity`. `dados.json` carrega os dois
  campos em cada lançamento (nulos para o `YOUTH` na exportação pessoal, como `ventureId`);
  `lancamentos.csv` ganha `produto_projeto` (nome do produto quando existir, vazio caso contrário) e
  `quantidade` (texto inteiro ou vazio).

## Global Constraints

- Nomes na interface: `"Registrar venda"`, `"Vendas por produto"`, `"Outras receitas do projeto"`,
  `"Venda: {qty} × {produto}"`, `"Venda: {qty} × (produto removido)"`, `"As N vendas continuam no
orçamento, sem produto."`, `"Se pagou na unidade N"`.
- Dinheiro `numeric(19,4)`, `BigDecimal` com `HALF_EVEN`, duas casas na resposta (ADR-0006); cálculo
  do total na tela em centavos com `BigInt`.
- Formulário comum de lançamento (`TransactionForm.tsx`) **não** ganha campos novos.
- Offline: `"Registrar venda"` envia um `INCOME` comum via `enqueueTransaction` (UUIDv7 +
  `Idempotency-Key` no cabeçalho), em uma única operação atômica.
- Acesso: botão `"Registrar venda"` aparece para `OWNER`/`ADULT` em qualquer status exceto `CLOSED`.
  `YOUTH` nunca vê nem envia `ventureId`, `ventureProductId` ou `quantity`.
- LGPD: exportação v14 e exclusão incluem os campos de venda.
- Toda consulta filtra por `workspace_id` (ADR-0008).
- Orçamento de bundle (`web/scripts/check-chunks.mjs`): rota `:id/vender` permanece lazy; carga
  inicial não cresce.
- PT-BR na interface e nos documentos; inglês no código e nos commits. Sem nome de loja, pessoa ou
  banco em código, teste ou documento.

## Review Focus

1. **Produto de outro projeto ou de outra família no `POST /transactions`:** recusado com 422
   (`transaction.venture-product-invalid`) e nada gravado (Task 2:
   `crossVentureAndForeignProductAreRefused`).
2. **Produto apagado depois de ter vendas:** `venture_product_id` vira `NULL`, `quantity` permanece,
   detalhe mostra `"Venda: 3 × (produto removido)"` e o Real × planejado move a receita para
   `"Outras receitas do projeto"` (Task 1: `deletingProductSetsNullAndKeepsQuantity`; Task 3:
   `deletedProductMovesRevenueToOtherIncome`; Task 6: `showsRemovedProductWhenIdIsNull`).
3. **Venda offline sincronizada (e reenvio com mesmo UUIDv7):** entra uma única vez sem duplicar;
   reenvio com mesma chave e produto/quantidade diferente → 409 (Task 2:
   `resendIsIdempotentAndConflictChecksSaleFields`; Task 8: `offlineSaleSyncsOnce`).
4. **Editar uma venda no formulário comum:** mantém `ventureId`, `ventureProductId` e `quantity`
   intactos sem adicionar campos ao formulário (Task 2: `editPreservesSaleFields`; Task 6:
   `editFormKeepsSaleFieldsUnchanged`).
5. **Trocar tipo da venda para `EXPENSE` ou `TRANSFER` (ou `clearVenture = true`):** recusado com
   422 (`transaction.sale-kind-invalid`), e combinações parciais no `POST` (`quantity` sem produto,
   produto sem `ventureId`, `quantity` fora de `1..100000`, `EXPENSE`/`TRANSFER` com venda) → 422
   (Task 2: `switchingSaleToExpenseOrTransferIsRefused`; Task 6:
   `showsClearErrorWhenSwitchingSaleKind`).

---

### Task 1: V46, `venture_product_id` e `quantity` em `transactions`

**Files:**

- Create: `api/src/main/resources/db/migration/V46__transaction_venture_product.sql`
- Modify: `api/src/test/java/br/com/liberdadefamilia/ventures/VenturesSchemaIT.java`
- Modify: `docs/data-model.md` (seção §5: acrescentar bloco "V46: vendas por produto (Plano 12.3)")

**Interfaces:**

- Produces (em `V46__transaction_venture_product.sql`):
  - Se a V44 ainda não tiver `UNIQUE (workspace_id, venture_id, id)` em `venture_products`, adicionar:
    `ALTER TABLE venture_products ADD CONSTRAINT venture_products_ws_venture_id_key UNIQUE (workspace_id, venture_id, id);`
  - Em `transactions`:
    - `ADD COLUMN venture_product_id uuid NULL`
    - `ADD COLUMN quantity integer NULL`
    - `ADD CONSTRAINT transactions_quantity_income CHECK (quantity IS NULL OR (kind = 'INCOME' AND quantity BETWEEN 1 AND 100000))`
    - `ADD CONSTRAINT transactions_venture_product_kind CHECK (venture_product_id IS NULL OR (venture_id IS NOT NULL AND kind = 'INCOME'))`
    - `ADD CONSTRAINT transactions_venture_product_fkey FOREIGN KEY (workspace_id, venture_id, venture_product_id) REFERENCES venture_products (workspace_id, venture_id, id) ON DELETE SET NULL (venture_product_id)`
  - Índice parcial: `CREATE INDEX transactions_by_venture_product ON transactions (workspace_id, venture_product_id) WHERE venture_product_id IS NOT NULL;`
  - Função e trigger `BEFORE DELETE ON ventures` (D1):
    ```sql
    CREATE FUNCTION clear_transaction_venture_product() RETURNS trigger LANGUAGE plpgsql AS $$
    BEGIN
        UPDATE transactions
           SET venture_product_id = NULL
         WHERE workspace_id = OLD.workspace_id
           AND venture_id = OLD.id
           AND venture_product_id IS NOT NULL;
        RETURN OLD;
    END;
    $$;
    CREATE TRIGGER ventures_clear_transaction_product
        BEFORE DELETE ON ventures
        FOR EACH ROW EXECUTE FUNCTION clear_transaction_venture_product();
    ```

- [ ] **Step 1: Escrever os testes** em `VenturesSchemaIT`:

| Teste                                          | Afirma                                                                                                                                                         |
| ---------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `saleRequiresIncomeAndValidQuantity`           | `quantity = 0`, `quantity = 100001`, `quantity = 2` em `EXPENSE`, `venture_product_id` em `EXPENSE` e `venture_product_id` sem `venture_id` → violação cada um |
| `saleProductMustBelongToSameVentureAndFamily`  | produto do projeto B com `venture_id` do projeto A → violação de FK; produto de outra família → violação                                                       |
| `deletingProductSetsNullAndKeepsQuantity`      | apagar `venture_products` com venda `quantity = 3` → `venture_id` permanece, `venture_product_id = null`, `quantity = 3`                                       |
| `deletingVentureClearsBothIdsAndKeepsQuantity` | apagar `ventures` diretamente com venda `quantity = 3` → `venture_id = null`, `venture_product_id = null`, `quantity = 3`, sem erro `23514` (D1)               |

- [ ] **Step 2: Rodar e ver falhar.** Run (em `api/`): `./gradlew test --tests '*VenturesSchemaIT'`. Expected: FAIL.
- [ ] **Step 3: Escrever a V46** conforme o bloco Produces (verificando primeiro a V44 quanto ao `UNIQUE (workspace_id, venture_id, id)`).
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Atualizar `docs/data-model.md`** com o bloco V46.
- [ ] **Step 6: Commit** `feat(ledger): add venture_product_id and quantity to transactions (v46)`.

### Task 2: Regras de venda em `ledger` (`POST`, `PATCH`, `GET`, idempotência)

**Files:**

- Modify: `api/src/main/java/br/com/liberdadefamilia/ledger/internal/CreateTransactionRequest.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ledger/internal/TransactionView.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ledger/internal/TransactionRepository.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ledger/internal/TransactionService.java`
- Modify: `api/openapi.json`, `web/src/shared/api/schema.ts` (regerados)
- Test: `api/src/test/java/br/com/liberdadefamilia/ledger/TransactionSaleIT.java` (novo, seguindo `TransactionVentureIT`)

**Interfaces:**

- Consumes: colunas e constraints da V46 (Task 1).
- Produces:
  - `CreateTransactionRequest` ganha `@Nullable @Schema(nullable = true, requiredMode = NOT_REQUIRED) UUID ventureProductId` e `@Nullable @Schema(nullable = true, requiredMode = NOT_REQUIRED) Integer quantity`.
  - `TransactionView` ganha `@Nullable @Schema(nullable = true) UUID ventureProductId` e `@Nullable @Schema(nullable = true) Integer quantity`; `withoutVenture()` e `withTags()` atualizados.
  - `TransactionService`:
    - `checkNewSale(member, kind, ventureId, ventureProductId, quantity)` (D3): exige ambos nulos ou ambos presentes, `ventureId != null`, `kind == INCOME`, `quantity` em `1..100_000`, não-`YOUTH`. Código de erro `422 transaction.venture-product-invalid` (`"Esse produto não existe mais neste projeto. Escolha outro produto e envie de novo."` para produto ausente/de outro projeto, e `"Informe o produto e a quantidade (de 1 a 100.000) em uma receita do projeto."` para combinação inválida).
    - `editedVenture(...)`: recusa `kind != INCOME` ou `clearVenture = true` ou troca de `ventureId` quando a linha atual tem `ventureProductId != null || quantity != null` com `422 transaction.sale-kind-invalid` (`"Esta venda está ligada a um produto. Para mudar o tipo, apague e lance de novo."`).
    - `translated(...)`: mapeia `transactions_venture_product_fkey` e `transactions_venture_product_kind` para `422 transaction.venture-product-invalid`.
    - `sameContent(...)`: inclui `Objects.equals(stored.ventureId(), request.ventureId())`, `Objects.equals(stored.ventureProductId(), request.ventureProductId())` e `Objects.equals(stored.quantity(), request.quantity())`.
  - `TransactionRepository`: `COLUMNS` e `insertIfAbsent` incluem `venture_product_id` e `quantity`; `update` **não** altera `venture_product_id` nem `quantity`.

- [ ] **Step 1: Escrever os testes** em `TransactionSaleIT`:

| Teste                                           | Afirma                                                                                                                                                                        |
| ----------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `createSaleIncomeWithProductAndQuantity`        | `POST` `INCOME` com `ventureId`, `ventureProductId`, `quantity: 3` → `201`, retorna ambos no `POST` e no `GET`; `YOUTH` não vê `ventureId`, `ventureProductId` nem `quantity` |
| `crossVentureAndForeignProductAreRefused`       | produto do projeto B no projeto A, e produto de outra família → `422 transaction.venture-product-invalid`, zero linhas gravadas                                               |
| `invalidSaleCombinationsAreRefused`             | só `ventureProductId`, só `quantity`, `quantity: 0`, `quantity: 100001`, produto sem `ventureId`, `EXPENSE`/`TRANSFER` com venda, `YOUTH` enviando venda → `422` cada um      |
| `resendIsIdempotentAndConflictChecksSaleFields` | reenvio exato com mesmo UUIDv7 → `200`, 1 linha; reenvio com mesmo id e `quantity: 4` (ou outro produto) → `409`                                                              |
| `editPreservesSaleFields`                       | `PATCH` mudando valor e descrição (sem campos de venda) → `200`, mantém `ventureId`, `ventureProductId` e `quantity`                                                          |
| `switchingSaleToExpenseOrTransferIsRefused`     | `PATCH` com `kind = EXPENSE`, `kind = TRANSFER`, `clearVenture = true` ou outro `ventureId` → `422 transaction.sale-kind-invalid`, linha intacta                              |
| `deletedProductKeepsQuantityInApi`              | apagar o produto no banco → `GET /transactions/{id}` devolve `ventureId`, `ventureProductId: null`, `quantity: 3`                                                             |

- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*TransactionSaleIT'`. Expected: FAIL.
- [ ] **Step 3: Implementar** conforme bloco Produces.
- [ ] **Step 4: Rodar e ver passar.** Run: `./gradlew test --tests '*ledger*'`. Expected: PASS.
- [ ] **Step 5: Regerar contrato.** `UPDATE_OPENAPI=true ./gradlew test --rerun --tests '*OpenApiDriftIT'`, depois `corepack pnpm --dir web gen:api`.
- [ ] **Step 6: Commit** `feat(ledger): validate and persist product sales on transactions`.

### Task 3: Consultas de vendas em `LedgerFigures` e Real × planejado com vendas por produto

**Files:**

- Create: `api/src/main/java/br/com/liberdadefamilia/ledger/VentureProductSale.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/ledger/VentureFlow.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ledger/LedgerFigures.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ledger/internal/JdbcLedgerFigures.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/internal/ProductView.java` (`salesCount`)
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/internal/VentureService.java` (preencher `salesCount` em `view(...)`)
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/internal/ActualVsPlannedView.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ventures/internal/ActualVsPlannedController.java`
- Modify: `api/openapi.json`, `web/src/shared/api/schema.ts` (regerados)
- Test: `api/src/test/java/br/com/liberdadefamilia/ventures/ActualVsPlannedIT.java`,
  `api/src/test/java/br/com/liberdadefamilia/ventures/VenturesIT.java`

**Interfaces:**

- Consumes: colunas da V46 (Task 1), `ActualVsPlanned.computeSeason(..., @Nullable Integer paidBackUnit)` (Plan 12.2 Task 3).
- Produces:
  - `record VentureProductSale(YearMonth month, UUID productId, int units, BigDecimal revenue)`
  - `record VentureFlow(LocalDate occurredOn, TransactionKind kind, BigDecimal amount, @Nullable Integer quantity)`
  - `LedgerFigures`:
    - `ventureProductSales(UUID workspaceId, UUID ventureId, @Nullable LocalDate until) → List<VentureProductSale>` (agrupado por mês e `venture_product_id` onde `kind = 'INCOME'`, `status = 'CONFIRMED'`, `deleted_at IS NULL`, `venture_product_id IS NOT NULL`, `until` opcional).
    - `ventureSaleCounts(UUID workspaceId, UUID ventureId) → Map<UUID, Integer>` (contagem de linhas não excluídas por `venture_product_id`).
    - `ventureFlowsUntil(UUID workspaceId, UUID ventureId, LocalDate until) → List<VentureFlow>` (ordenado por `occurred_on, created_at, id`).
  - `ProductView` ganha `int salesCount`.
  - `ActualVsPlannedView`:
    - `record ProductSaleView(UUID productId, String productName, int unitsSold, @Nullable @Schema(nullable = true, requiredMode = NOT_REQUIRED) Integer plannedUnits, Money revenue)`
    - `MonthView` ganha `List<ProductSaleView> productSales` e `Money otherIncome`.
    - `ActualVsPlannedView` ganha `List<ProductSaleView> productSales` (totais do período/temporada) e `Money otherIncome`.
    - Em `MONTHLY`: `MonthView.productSales` lista cada produto do projeto no mês (com `plannedUnits = product.plannedUnitsMonth` nos meses `inPlan`, ou `null` antes de `startedOn`); o topo soma os meses. Em `SEASON`: `MonthView.productSales` carrega `plannedUnits = null`; o topo carrega o total da temporada com `plannedUnits = product.plannedUnits`, e `real.units` vem do cálculo cronológico (D5).

- [ ] **Step 1: Escrever os testes:**
  - `ActualVsPlannedIT.seasonProductSalesOtherIncomeAndRealPaybackUnits`: projeto `SEASON` (`initial = 260`, produto `Chocotone 250 g` a `33.00`, planejado `100`): despesa `260.00` em `2026-10-15`; venda de `5` un. (`165.00`) em `2026-11-05`; venda de `4` un. (`132.00`) em `2026-11-10`; receita comum sem produto (`50.00`) em `2026-11-12` → `productSales[0]` = `unitsSold: 9`, `plannedUnits: 100`, `revenue: "297.00"`; `otherIncome: "50.00"`; `real.state: "PAID_BACK"`, `real.units: 9` (acumulado: `-260 → -95 → +37`).
  - `ActualVsPlannedIT.deletedProductMovesRevenueToOtherIncome`: venda de `3` un. (`99.00`), depois apagar produto → `totals.income` continua `"99.00"`, `productSales` fica vazio, `otherIncome` vira `"99.00"`.
  - `ActualVsPlannedIT.monthlyProductSalesByMonth`: projeto `MONTHLY` com vendas em dois meses → `months[i].productSales` traz `unitsSold`, `plannedUnits`, `revenue` e `months[i].otherIncome = income - Σ revenue`.
  - `VenturesIT.productViewExposesSalesCount`: produto com 2 vendas → `salesCount == 2`; após apagar uma venda (soft delete) → `salesCount == 1`.
- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*ActualVsPlannedIT' --tests '*VenturesIT'`. Expected: FAIL.
- [ ] **Step 3: Implementar** `VentureProductSale`, `VentureFlow`, métodos em `JdbcLedgerFigures`, `salesCount` em `VentureService`, helper de `paidBackUnit` (D5) e montagem de `productSales` / `otherIncome` em `ActualVsPlannedController` e `ActualVsPlannedView` (garantindo `Σ revenue + otherIncome == income`).
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Regerar contrato** (como na Task 2, Step 5).
- [ ] **Step 6: Commit** `feat(ventures): add product sales and real payback units to actual-vs-planned`.

### Task 4: Exportação v14

**Files:**

- Modify: `api/src/main/java/br/com/liberdadefamilia/ledger/ExportedTransaction.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ledger/internal/LedgerJdbcExport.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/privacy/internal/ExportService.java` (`FORMAT_VERSION` `13 → 14`)
- Test: `api/src/test/java/br/com/liberdadefamilia/privacy/VentureExportIT.java`

**Interfaces:**

- Consumes: colunas da V46 (Task 1).
- Produces:
  - `ExportedTransaction` ganha `@Nullable UUID ventureProductId`, `@Nullable Integer quantity` (zero para `YOUTH` na exportação pessoal, como `ventureId`).
  - `ExportService.FORMAT_VERSION = 14`; `lancamentos.csv` adiciona `produto_projeto` (nome do produto quando existir no mapa da família, senão `""`) e `quantidade` (inteiro ou `""`).

- [ ] **Step 1: Escrever os testes** em `VentureExportIT`: atualizar `formatVersion` para `14`; incluir uma venda com `ventureProductId` e `quantity = 3` e conferir no `dados.json` (`ventureProductId`, `quantity`), no `lancamentos.csv` (`produto_projeto`, `quantidade`) e no export pessoal de um `YOUTH` (nulos).
- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*VentureExportIT'`. Expected: FAIL.
- [ ] **Step 3: Implementar** conforme bloco Produces.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(privacy): export transaction sale product and quantity (format 14)`.

### Task 5: Web — tela offline "Registrar venda" (`/mais/projetos/:id/vender`)

**Files:**

- Modify: `web/src/shared/api/ventures.ts` (`useVenture` muda para `meta: { persist: true }`, D7)
- Create: `web/src/features/ventures/saleDefaults.ts` (+ `.test.ts`)
- Create: `web/src/features/ventures/RegisterSalePage.tsx` (+ `.test.tsx`)
- Modify: `web/src/features/ventures/VenturesRoutes.tsx` (rota lazy `{ path: ':id/vender', element: <RegisterSalePage /> }`)
- Modify: `web/src/features/ventures/VenturePage.tsx` (botão `"Registrar venda"` para `OWNER`/`ADULT` em qualquer status exceto `CLOSED`)
- Modify: `web/src/shared/help/catalog.ts` (`'/mais/projetos/:id/vender': { inherits: '/mais/projetos/:id' }`)
- Modify: `web/src/features/ventures/messages.pt-BR.ts`

**Interfaces:**

- Consumes: `useVenture`, `useAccounts`, `useCategories`, `enqueueTransaction`, `v7` (`uuid`), `centsToApi`, `parseCents`, `typedAmount`, `localDate`.
- Produces:
  - `saleDefaults.ts`:
    - `readLastSale(workspaceId, ventureId) → { accountId?: string; paymentMethod?: PaymentMethod | null; categoryId?: string } | null`
    - `writeLastSale(workspaceId, ventureId, choice)`
    - `resolveSaleDefaults({ stored, accounts, incomeCategories }) → { accountId, paymentMethod, categoryId }` (D6: última escolha ativa; senão 1ª conta ativa + categoria `"Vendas"` case-insensitive ou 1ª categoria `INCOME` ativa).
  - `RegisterSalePage`: campos produto, quantidade (inteiro `1..100000`, padrão `1`), preço da unidade (editável, pré-preenchido com `product.unitPrice`), total calculado (`BigInt(qty) * priceCents`, somente leitura), data (padrão hoje no fuso da família), conta, forma de pagamento e categoria de receita. Despacha `enqueueTransaction` com `kind: 'INCOME'`, `id: v7()`, `ventureId`, `ventureProductId`, `quantity`, `amount: { amount: centsToApi(total), currency: venture.currency }`, salva `writeLastSale`, mostra toast `"Venda registrada."` e volta para `/mais/projetos/:id`. Se o papel não for `OWNER`/`ADULT`, ou se o projeto estiver `CLOSED` ou sem produtos, mostra mensagem neutra com link de volta (e `"Adicionar produtos"` para editar quando aberto).
- Copy PT-BR: `"Registrar venda"`, `"Produto"`, `"Quantidade"`, `"Preço da unidade (R$)"`, `"Total"`, `"Data"`, `"Conta"`, `"Forma de pagamento"`, `"Categoria"`, `"Salvar venda"`, `"Venda registrada."`, `"Sem produtos ainda. Acrescente um produto para registrar vendas."`, `"Projeto encerrado: não é possível registrar novas vendas."`.

- [ ] **Step 1: Escrever os testes:**
  - `saleDefaults.test.ts`: `picksVendasCategoryOnFirstSale`, `fallsBackToFirstIncomeCategoryWithoutVendas`, `reusesLastSaleWhenStillActive`, `ignoresArchivedStoredAccount`.
  - `RegisterSalePage.test.tsx`: `prefillsPriceAndComputesTotalWithBigInt` (3 × `33,00` = `R$ 99,00`; editar preço para `30,00` → `R$ 90,00`), `enqueuesOfflineIncomeTransactionWithSaleFields` (confirma item na outbox Dexie com `kind: 'INCOME'`, `id` UUIDv7, `ventureId`, `ventureProductId`, `quantity`, `amount: "90.00"` e grava `last-sale`), `blocksClosedProjectAndEmptyProducts`, `hidesButtonForClosedAndViewerInVenturePage`.
  - `web/src/app/helpCoverage.test.ts` e `web/src/shared/help/catalog.test.ts` continuam verdes.
- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- src/features/ventures src/app/helpCoverage.test.ts src/shared/help/catalog.test.ts`. Expected: FAIL.
- [ ] **Step 3: Implementar** conforme bloco Produces.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(ventures): add offline-ready register sale screen`.

### Task 6: Detalhe do lançamento, edição preservando venda e confirmação ao remover produto

**Files:**

- Modify: `web/src/features/transactions/TransactionDetailSheet.tsx`
- Create: `web/src/features/transactions/TransactionDetailSheet.test.tsx`
- Modify: `web/src/features/transactions/EditTransaction.tsx` (+ `.test.tsx`)
- Modify: `web/src/features/ventures/VentureForm.tsx` (+ `.test.tsx`)
- Modify: `web/src/shared/i18n/messages.pt-BR.ts` (onde ficam as chaves `transactions.detail.*`)
- Modify: `web/src/features/ventures/messages.pt-BR.ts`
- Modify: `web/src/mocks/handlers.ts`, `web/src/mocks/data.ts`

**Interfaces:**

- Consumes: `TransactionView.ventureProductId`/`quantity` (Task 2), `ProductView.salesCount` (Task 3), `useVenture` (Task 5).
- Produces:
  - `TransactionDetailSheet`: exibe linha `"Venda"` com `"Venda: {qty} × {produto}"` ou `"Venda: {qty} × (produto removido)"` (D8). **Não** modifica `TransactionForm.tsx`.
  - `EditTransaction`: se `PATCH` devolver `422` com `code === 'transaction.sale-kind-invalid'`, exibe `error.detail` no toast (em vez do genérico `expense.saveFailed`).
  - `VentureForm`: ao clicar em remover um produto com `salesCount > 0`, abre `ConfirmDialog` com `"As {count} vendas continuam no orçamento, sem produto."` (singular `"A 1 venda continua no orçamento, sem produto."`, D9). `DraftProduct` guarda `salesCount: number`.

- [ ] **Step 1: Escrever os testes:**
  - `TransactionDetailSheet.test.tsx`: `showsSaleProductAndQuantity` (`"Venda: 3 × Chocotone 250 g"`); `showsRemovedProductWhenIdIsNull` (`ventureProductId: null`, `quantity: 3` → `"Venda: 3 × (produto removido)"`); `hidesSaleRowForYouth`.
  - `EditTransaction.test.tsx`: `editFormKeepsSaleFieldsUnchanged` (envia `PATCH` sem `ventureProductId`/`quantity` e não renderiza nenhum campo de produto/quantidade); `showsClearErrorWhenSwitchingSaleKind` (MSW responde `422 transaction.sale-kind-invalid` → toast mostra o `detail`).
  - `VentureForm.test.tsx`: `confirmsBeforeRemovingProductWithSales` (produto com `salesCount: 3` → abre diálogo `"As 3 vendas continuam no orçamento, sem produto."`; cancelar mantém o produto; confirmar remove); produto com `salesCount: 0` remove direto sem diálogo.
- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- src/features/transactions src/features/ventures`. Expected: FAIL.
- [ ] **Step 3: Implementar** conforme bloco Produces.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(transactions,ventures): show sale details and confirm removing sold products`.

### Task 7: Web — "Vendas por produto" e "Outras receitas do projeto" no Real × planejado

**Files:**

- Create: `web/src/features/ventures/ProductSalesTable.tsx` (+ `.test.tsx`)
- Modify: `web/src/features/ventures/ActualVsPlannedPage.tsx` (+ `.test.tsx`)
- Modify: `web/src/features/ventures/messages.pt-BR.ts`
- Modify: `web/src/mocks/handlers.ts`

**Interfaces:**

- Consumes: `ActualVsPlanned.productSales`, `ActualVsPlanned.otherIncome`, `ActualVsPlanned.months[*].productSales`/`otherIncome` (Task 3).
- Produces:
  - `ProductSalesTable({ periodKind, months, productSales, otherIncome })`:
    - Em `SEASON`: tabela única com `"Vendas por produto"` (`Produto`, `Vendidas`, `Planejadas`, `Receita`) e linha final `"Outras receitas do projeto"` (quando `otherIncome > 0` ou sempre que houver produtos/receitas).
    - Em `MONTHLY`: seção mês a mês (mais recente primeiro) com as mesmas colunas (`Planejadas` = `—` antes de `startedOn`), `"Outras receitas do projeto"` por mês e total do período.
- Copy PT-BR: `"Vendas por produto"`, `"Outras receitas do projeto"`, `"Produto"`, `"Vendidas"`, `"Planejadas"`, `"Receita"`.

- [ ] **Step 1: Escrever os testes** em `ProductSalesTable.test.tsx` e `ActualVsPlannedPage.test.tsx`: `rendersSeasonProductSalesAndOtherIncome`, `rendersMonthlyProductSalesByMonth`, `showsZeroStateWhenNoProductsOrOtherIncome`, `realPaybackShowsPaidBackOnUnit9`.
- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- src/features/ventures`. Expected: FAIL.
- [ ] **Step 3: Implementar** `ProductSalesTable`, montar em `ActualVsPlannedPage` abaixo de `MonthsTable`, atualizar mock de `actual-vs-planned`.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(ventures): display product sales in actual-vs-planned`.

### Task 8: E2E de "Registrar venda" offline e verificação final

**Files:**

- Modify: `web/e2e/ventures.spec.ts`

- [ ] **Step 1: Escrever** `offlineSaleSyncsOnce`: criar projeto a partir de `"Doces de Natal"`, salvar, clicar `"Começar a vender"`, aguardar `waitForOfflineReady(page)`, abrir `"Registrar venda"` online para cachear `useVenture`; ficar offline (`context.setOffline(true)`), registrar `3 × Chocotone 250 g` a `33,00` (conferir total `R$ 99,00`), salvar; conferir `"Aguardando sinal"` em `/lancamentos`; voltar online, aguardar fila esvaziar; abrir detalhe do lançamento e conferir `"Venda: 3 × Chocotone 250 g"`; abrir `Real vs. planejado` e conferir `3` vendidas / `R$ 99,00` em `"Vendas por produto"` (sem duplicata!).
- [ ] **Step 2: Conferir tudo.** Em `api/`: `./gradlew build`. Em `web/`: `corepack pnpm --dir web typecheck`, `lint`, `format:check`, `test`, `build` e `check:chunks` → passam (confirmando que `:id/vender` ficou em chunk lazy e o carregamento inicial segue dentro do orçamento). (O Playwright E2E roda no CI.)
- [ ] **Step 3: Commit** `test(e2e): cover offline register sale flow`.
