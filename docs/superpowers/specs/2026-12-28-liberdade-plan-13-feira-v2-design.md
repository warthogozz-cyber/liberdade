# Plano 13: Feira v2 (design)

> **Status:** Em revisão · **Data:** 2026-12-28

**Base:** [spec do Plano 10](2026-11-24-liberdade-plan-10-feira-design.md) (Feira),
[spec do Plano 12](2026-11-29-liberdade-plan-12-ficha-tecnica-design.md) (ficha técnica e sugestão
de preço da Feira), [modelo de dados](../../data-model.md), [arquitetura](../../architecture.md),
[ADR-0006](../../adr/0006-money-representation.md), [ADR-0007](../../adr/0007-offline-first.md),
[ADR-0008](../../adr/0008-multitenancy-and-authz.md),
[ADR-0015](../../adr/0015-revenue-model-and-billing.md),
[primeira-versao.md](../../runbooks/primeira-versao.md) (issue #84).

## 1. Intenção e porquê

A Feira (Plano 10) entregou o mapa de mercados próximos (OpenStreetMap + mercados da família), o
registro manual de preços a partir do QR da NFC-e, o catálogo de produtos da família, a lista única
de compras ao vivo e a comparação simples entre 2 ou 3 mercados.

No uso real do dia a dia, quatro atritos aparecem cedo:

1. **Sem nota fiscal não há preço.** Em feiras livres, hortifrutis e olhando a gôndola, não existe
   chave NFC-e — hoje a única forma de gravar um preço é passando por `POST /markets/receipts`.
2. **Raio fixo e unidades incompatíveis.** O servidor (`MarketSearchService`) já aceita `radiusKm`
   de `1` a `10`, mas `FeiraPage` fixa `DEFAULT_RADIUS_KM` (`3 km`). E o `ComparisonCalculator` trata
   `G` e `KG` (ou `ML` e `L`) como unidades diferentes, deixando o item fora do total comum mesmo
   sendo grandezas conversíveis.
3. **Sem noção de tendência.** A família vê apenas o último preço de cada produto em cada mercado,
   sem histórico ao longo do tempo nem referência neutra frente ao `IPCA_12M` oficial.
4. **Lista recorrente e compra dividida.** Famílias repetem cestas ("Compra do mês", "Hortifruti") e
   às vezes passam em dois mercados no mesmo dia; hoje precisam readicionar item por item e comparar
   somente a lista inteira em cada mercado.

A Feira v2 fecha essas lacunas com baixo risco arquitetural: reaproveita `price_records` (que já
aceita `receipt_id NULL`), mantém uma única lista ativa ao vivo, adiciona modelos reutilizáveis em
`V50__feira_v2_templates.sql` e lê o `IPCA_12M` por uma interface pública somente leitura do módulo
`indicators`, preservando o grafo acíclico do Spring Modulith.

**Sucesso:** a família registra um preço de feira livre em poucos toques, ajusta o raio de busca por
aparelho, compara itens em `G`/`KG` e `ML`/`L` sem distorção, acompanha a evolução dos próprios
preços frente ao `IPCA_12M` e reaplica um modelo de lista antes de dividir a compra entre dois
mercados com texto neutro.

## 2. Objetivos, não-objetivos e antiobjetivos

**Objetivos**

- **13.1 — Preço rápido, raio configurável e normalização de unidades:**
  - Registro rápido de preço avulso sem NFC-e (`POST /v1/workspaces/{ws}/markets/prices`),
    reutilizando `price_records` com `receipt_id = NULL`, acessível por `QuickPriceSheet` no cartão
    do mercado, em Produtos e na Lista de compras.
  - Seletor de raio (`1`, `2`, `3`, `5`, `10 km`; padrão `3 km`) em `FeiraPage`, salvo por pessoa no
    aparelho em `locationStore`.
  - Normalização exata (`BigDecimal`, sem arredondamento intermediário) de `G ↔ KG` e `ML ↔ L` no
    `ComparisonCalculator`, mantendo `UN`, `CX`, `PCT` e `DZ` em correspondência exata.
- **13.2 — Histórico de preços e inflação da cesta pessoal vs. `IPCA_12M`:**
  - Histórico cronológico por produto (`90d` ou `12m`), com variação percentual, mínimo, máximo e
    último preço normalizado por mercado.
  - Variação da cesta da própria família em `12m` (`BasketInflationCalculator`, domínio puro),
    mostrada ao lado do `IPCA_12M` do Banco Central via interface pública `InflationReference` de
    `indicators`, com `SourceStamp` e nota educativa.
  - Gráfico acessível (ECharts SVG sob demanda) com alternância para tabela HTML (WCAG 2.2 AA).
- **13.3 — Modelos de lista e comparação dividida entre dois mercados:**
  - Modelos reutilizáveis (`shopping_list_templates` e `shopping_list_template_items`), com criação
    manual ou a partir da lista atual ("Salvar lista atual como modelo"), edição, exclusão e
    aplicação idempotente na lista ativa.
  - Seção neutra "Dividir a lista entre dois mercados" em `CompareService`/`ComparisonCalculator` e
    `ComparePage`, quando exatamente 2 mercados são selecionados e há itens comuns.

**Não-objetivos**

- Múltiplas listas de compras ativas simultâneas (mantém-se a decisão de lista única ao vivo do
  Plano 10).
- Mapa comunitário de preços entre famílias (fase 5, RF-12).
- Leitura automática de HTML da SEFAZ (planos 10.2.x) ou mudanças na ordem de validação de notas
  (issue #84).
- Vínculo entre preço rápido e lançamento financeiro do orçamento (preço na Feira nunca vira gasto).
- Edição/exclusão retroativa de histórico de preços avulsos (fica para entrega futura, se a família
  pedir; ver §6).
- Ponderação por gasto real ou reprodução metodológica do IBGE no índice pessoal (usa média simples
  transparente entre produtos com histórico suficiente).
- Gravação offline na fila para preço rápido, modelos ou histórico (segue ADR-0007 e o padrão de
  `shared/api/markets.ts`: toda chamada da Feira exige rede).
- Alertas automáticos de aumento ou queda de preço.

**Antiobjetivos (falharia mesmo funcionando)**

- Usar palavras vedadas por `messagesNeutral.test.ts` (regex `/barato|economi|melhor|vencedor/i`) em
  qualquer texto de interface, inclusive na comparação dividida entre dois mercados.
- Pressão, urgência, contagem regressiva ou linguagem que empurre compra ou pareça recomendação
  financeira/de investimento (CVM).
- Registrar valor monetário, nome de produto, descrição ou coordenada em logs, métricas ou metadados
  de auditoria.
- Misturar dados globais do OpenStreetMap na exportação da família ou copiar dados do OSM para
  tabelas da família.
- Criar ciclo no Spring Modulith ou depender de `indicators/internal` diretamente a partir de
  `markets`.
- Criar tabela paralela de preços avulsos que duplique comparação, histórico, junção de produtos e
  exportação.
- Ultrapassar o orçamento do pacote inicial (`200 KB` gzip em `check:chunks`).
- Perder itens de modelos ao juntar dois produtos em `ProductMergeService` (cascata silenciosa).
- Deixar a tela de inflação ou histórico quebrar quando o módulo `indicators` estiver desligado ou
  quando `IPCA_12M` estiver ausente ou desatualizado.

## 3. Restrições

- **Plano Família e módulo:** toda rota nova da Feira usa `@RequiresModule(ModuleKey.MARKETS)` e
  `@RequiresPlan(value = PlanKey.FAMILY, openWhileBillingOff = true)`, como as rotas existentes em
  `MarketController`, `MarketPricesController`, `ProductsController`, `ShoppingListController` e
  `CompareController`. Com a cobrança desligada, permanecem abertas.
- **Dinheiro e precisão:** `numeric(19,4)` no banco e `BigDecimal` com `HALF_EVEN` somente no
  arredondamento final (2 casas na exibição monetária e totais; 4 casas em `unitPrice` na API,
  seguindo ADR-0006 e `MarketViews.java`). Conversões `G ↔ KG` e `ML ↔ L` usam deslocamento decimal
  exato (`movePointRight(3)` / `movePointLeft(3)`), sem divisão com arredondamento no meio da conta.
- **Fuso horário:** data padrão e trava de data futura usam `America/Sao_Paulo`, igual a
  `ReceiptSaveService`, `CompareService` e `IndicatorService`.
- **Privacidade de localização:** a busca continua recebendo coordenadas arredondadas a no máximo
  2 casas decimais (`POST /markets/search`). O raio selecionado (`radiusKm`) fica apenas em
  `locationStore` no aparelho (prefixo `liberdade.markets.<userId>`, apagado no sign-out).
- **Pacote e carregamento sob demanda:** `check:chunks` mantém `initialKb: 200` e `chunkKb: 260`
  (`web/scripts/chunk-budget.mjs`). `shared/api/markets.ts` continua fora do barrel `shared/api`, e
  telas novas + ECharts SVG carregam sob demanda.
- **Acessibilidade e idioma:** WCAG 2.2 AA (alvos ≥ 48 px, foco visível, alternativa tabular ao
  gráfico SVG). PT-BR calmo e neutro em gênero na interface e na documentação; inglês em SQL,
  endpoints, classes, enums e migrações.
- **Help coverage:** toda rota nova em `MarketsRoutes.tsx` entra em `web/src/shared/help/catalog.ts`
  e `web/src/shared/help/messages.pt-BR.ts` com dica de até 140 caracteres (até duas frases, sem
  linguagem de perda) e passa em `helpCoverage.test.ts` e `messages.test.ts`.
- **Migrações:** `V40`–`V43` pertencem ao Plano 10 e `V44`–`V46` ao Plano 12. Como o Flyway opera
  com `out-of-order = false` (padrão), a migração única da entrega 13.3 usa **`V50__feira_v2_templates.sql`
  somente depois que `V44`–`V46` estiverem na `main`**, ou o próximo número sequencial livre da
  `main` no momento do PR (nunca pulando versões já em produção). _(Decisão do desenho.)_

## 4. Abordagens consideradas

### 4.1 Onde guardar preços rápidos e como evoluir a lista

| Abordagem                          | Como funciona                                                                                                                                                                                                                                                                                           | Troca                                                                                                                                                                                                                                                                   | Escolha       |
| ---------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------- |
| **Estender `markets` (escolhida)** | Reaproveita `price_records` com `receipt_id = NULL` para preços avulsos; adiciona `shopping_list_templates` e `shopping_list_template_items` em `V50__feira_v2_templates.sql`; expõe `InflationReference` somente leitura em `indicators` e inclui `"indicators"` em `allowedDependencies` de `markets` | Uma fonte só para último preço, histórico, inflação, junção de produtos, sugestão do Plano 12 e exportação; mantém lista única ao vivo e grafo Modulith acíclico. Exige alterar `PriceRepository.insert` para aceitar `receiptId` nulo e estender `ProductMergeService` | **Escolhida** |
| Tabela separada de preços rápidos  | Nova tabela `quick_price_records` isolada de `price_records`                                                                                                                                                                                                                                            | Evitaria mexer em `PriceRepository`, mas duplicaria consulta de último preço, histórico, cálculo de inflação, comparação, junção de produtos e exportação CSV/JSON                                                                                                      | Descartada    |
| Várias listas ativas simultâneas   | Adiciona `list_id` a `shopping_list_items` e permite criar/arquivar múltiplas listas vivas                                                                                                                                                                                                              | Atenderia cenários independentes em paralelo, mas quebra a simplicidade da lista única, invalida o contrato atual de SSE (`{"entity":"shopping-list"}` sem id), complica `CompareController` e exige escolher "qual lista" em cada tela                                 | Descartada    |

### 4.2 Leitura de `IPCA_12M` pelo módulo `markets`

| Abordagem                                                     | Como funciona                                                                                                                                              | Troca                                                                                                                                                                                                            | Escolha       |
| ------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------- |
| **Interface pública `InflationReference` em `indicators`**    | Novo tipo público em `br.com.liberdadefamilia.indicators` implementado em `indicators.internal`; `markets` declara `"indicators"` em `allowedDependencies` | Zero ciclo (`indicators` depende só de `{"workspace", "shared"}`); respeita a fronteira Modulith; permite checar `Modules.isEnabled(ws, ModuleKey.INDICATORS)` diretamente em `markets`                          | **Escolhida** |
| Consulta SQL direta em `indicator_points` dentro de `markets` | `markets` lê a tabela pertencente a `indicators` via `JdbcClient`                                                                                          | Menos uma interface, mas viola o encapsulamento modular e acopla `markets` ao esquema de `V18__indicators.sql`                                                                                                   | Descartada    |
| Chamada HTTP do navegador para `/indicators`                  | A web faz duas chamadas separadas e combina os números no cliente                                                                                          | Falharia quando a web só precisasse da resposta pronta do servidor e quebraria a regra de cálculos/referências virem juntos e auditáveis; além disso `/indicators` retorna 403/404 se o módulo estiver desligado | Descartada    |

### 4.3 Fórmula da inflação pessoal da cesta

| Abordagem                                                            | Como funciona                                                                                                                                  | Troca                                                                                                                                                                                                                             | Escolha       |
| -------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------- |
| **Média simples das variações percentuais (peso igual por produto)** | Calcula `(último − primeiro) ÷ primeiro × 100` por produto elegível (≥ 2 observações com ≥ 30 dias entre si) e tira a média aritmética simples | Transparente, fácil de explicar em "Como calculamos" e impede que um item de preço alto (ex.: azeite) domine itens de preço menor e uso frequente (ex.: leite). Não pondera pelo volume consumido — explicitado na nota educativa | **Escolhida** |
| Razão das somas da cesta (`Σ último ÷ Σ primeiro − 1`)               | Soma uma unidade canônica de cada produto no início e no fim                                                                                   | Simples, mas um item de R$ 50,00 pesa dez vezes mais que um item de R$ 5,00                                                                                                                                                       | Descartada    |

## 5. Desenho decidido

### 5.1 Módulos, fronteira Spring Modulith e rotas

**Dependências Java (API):**

- `br.com.liberdadefamilia.markets` (`package-info.java`): passa de
  `{"workspace", "billing", "shared"}` para
  `{"workspace", "billing", "indicators", "shared"}`.
- `br.com.liberdadefamilia.indicators`: continua com `allowedDependencies = {"workspace", "shared"}`
  (zero ciclo). Passa a expor apenas:
  - interface pública `InflationReference` (em `br.com.liberdadefamilia.indicators`) com método
    `Optional<InflationSnapshot> latestIpca12m()`;
  - record público `InflationSnapshot(String code, String value, LocalDate referenceDate, String sourceName, String sourceRef, @Nullable String sourceUrl, @Nullable Instant updatedAt, boolean stale)`.
  - A implementação em `indicators.internal` lê `indicator_series` e `indicator_points` para
    `IndicatorCode.IPCA_12M` (`source = 'BCB_SGS'`, `source_ref = '13522'`,
    `unit = 'PERCENT_12M'`, `sourceName = "Banco Central do Brasil"`), formata `value` com
    `code.decimals()` (`2` casas, `HALF_UP`, igual ao `IndicatorService`) e calcula `stale` com
    `Staleness.isStale(series.lastSuccessAt(), now, America/Sao_Paulo)`.
- `audit` e `live`: já dependem de `markets`. Passam a escutar o novo evento público
  `PriceRecorded` (ver §5.3).
- `privacy`: já depende de `markets`. Estende `MarketsExport` e `JdbcMarketsExport` na entrega
  13.3 para exportar modelos (§5.6).

**Novas rotas web (dentro de `marketsRoutes` em `web/src/features/markets/MarketsRoutes.tsx`, todas
sob `/mais/feira` e carregadas sob demanda):**

- `/mais/feira/produtos/:id/historico` — histórico de preços do produto (13.2).
- `/mais/feira/inflacao` — variação da cesta pessoal vs. `IPCA_12M` (13.2).
- `/mais/feira/modelos` — gerenciamento e aplicação de modelos de lista (13.3).

`QuickPriceSheet` (13.1), o seletor de raio (13.1) e a seção de comparação dividida (13.3) entram
nas telas existentes (`MarketCardPage`, `ProductsPage`, `ShoppingListPage`, `FeiraPage` e
`ComparePage`), sem criar novas rotas.

### 5.2 Papéis e guardas

Todas as rotas abaixo exigem `@RequiresModule(ModuleKey.MARKETS)` e
`@RequiresPlan(value = PlanKey.FAMILY, openWhileBillingOff = true)`:

| Ação / endpoint                                              | Dono | Adulto | Jovem | Leitor |
| ------------------------------------------------------------ | ---- | ------ | ----- | ------ |
| `POST /v1/workspaces/{ws}/markets/prices`                    | Sim  | Sim    | Não   | Não    |
| `GET /v1/workspaces/{ws}/markets/products/{id}/history`      | Sim  | Sim    | Sim   | Sim    |
| `GET /v1/workspaces/{ws}/markets/inflation`                  | Sim  | Sim    | Sim   | Sim    |
| `GET /v1/workspaces/{ws}/markets/list/templates`             | Sim  | Sim    | Sim   | Sim    |
| `POST /v1/workspaces/{ws}/markets/list/templates`            | Sim  | Sim    | Não   | Não    |
| `PATCH /v1/workspaces/{ws}/markets/list/templates/{id}`      | Sim  | Sim    | Não   | Não    |
| `DELETE /v1/workspaces/{ws}/markets/list/templates/{id}`     | Sim  | Sim    | Não   | Não    |
| `POST /v1/workspaces/{ws}/markets/list/templates/{id}/apply` | Sim  | Sim    | Sim   | Não    |

Alinhamento com o Plano 10 (US-10 / §6.2): o papel `YOUTH` continua lendo mercados, preços,
histórico e inflação, e manipulando itens da lista ativa (inclusive aplicando um modelo pronto sem
duplicar itens), mas não registra preços nem cria, edita ou exclui modelos.

### 5.3 Entrega 13.1: preço rápido, raio de busca e normalização de unidades

#### Preço rápido (`POST /v1/workspaces/{ws}/markets/prices`)

Sem migração de banco: `price_records.receipt_id` já é `uuid NULL` em `V41__receipts.sql`, com FK
composta `(workspace_id, receipt_id)` que aceita nulo. `PriceRepository.insert` altera o parâmetro
`receiptId` para `@Nullable UUID` (passando `Types.OTHER` quando nulo no `JdbcClient`).

**Contrato de entrada (`RecordQuickPriceRequest`):**

| Campo            | Tipo                        | Regra                                                                                                             |
| ---------------- | --------------------------- | ----------------------------------------------------------------------------------------------------------------- |
| `marketRef`      | `string` (obrigatório)      | `osm-<tipo>-<id>` ou UUID de mercado da família; `404` se inexistente; `409` (`market.archived`) se arquivado     |
| `productId`      | `uuid \| null`              | Exclusivo com `newProductName` (exatamente um dos dois deve vir preenchido; senão `422` `price.product_required`) |
| `newProductName` | `string \| null`            | `1` a `80` caracteres após `strip()`, com `TextNorm.normalize(name)` não vazio                                    |
| `unit`           | `ProductUnit` (obrigatório) | `UN`, `KG`, `G`, `L`, `ML`, `CX`, `PCT` ou `DZ`                                                                   |
| `quantity`       | `string \| null`            | Opcional; casa `MarketViews.QUANTITY_PATTERN` (`^\d{1,15}(\.\d{1,4})?$`) e `> 0`                                  |
| `unitPrice`      | `string` (obrigatório)      | Casa `MarketViews.QUANTITY_PATTERN` e `> 0`                                                                       |
| `observedOn`     | `date \| null`              | Padrão: hoje em `America/Sao_Paulo`. Não pode ser posterior a hoje (`422` `price.date_invalid`)                   |

**Execução transacional (`QuickPriceService`):**

1. Valida formato dos campos, regra XOR de produto, `unitPrice > 0`, `quantity > 0` (se presente) e
   `observedOn <= hoje (America/Sao_Paulo)`.
2. Adquire `list.lockAdds(workspaceId)` (o mesmo `pg_advisory_xact_lock("shopping-list:" + ws)` usado
   em `ShoppingListService.add` e `ProductMergeService.merge`) para que a criação de produto não
   dispute corrida com uma junção.
3. Resolve `marketRef`:
   - `OsmRef`: garante linha em `markets` via `markets.ensureOsmRow(workspaceId, osm, member.membershipId())`;
   - `FamilyRef`: carrega via `markets.findByRef`.
   - Se a linha encontrada tiver `archived_at != null`, recusa com o código existente `409`
     (`market.archived`, generalizando a mensagem de `MarketRuleException.archived()`). Diferente de
     notas NFC-e já emitidas (que aceitam mercado arquivado como registro histórico), preço rápido
     captura preço atual na prateleira/feira. _(Decisão do desenho.)_
4. Resolve o produto:
   - Se `productId != null`: confirma existência na família (`404 ProductNotFoundException`).
   - Se `newProductName != null`: normaliza com `TextNorm.normalize(name)`; procura primeiro em
     `product_aliases` do mercado via `ProductMatcher.match(null, norm, known)` (mesma regra de
     `ReceiptSaveService.productOf`); se não houver alias nesse mercado, procura por
     `products.findByNormalizedName(workspaceId, norm)` para evitar duplicar produto criado pela
     lista sem nota; se ainda não existir, cria o produto com `unit` do pedido e grava o alias para
     `(workspaceId, marketId, norm)` (com descarte defensivo em corrida, como em
     `ReceiptSaveService`).
5. Grava em `price_records` com `receipt_id = NULL` e `created_by = member.membershipId()`.
6. Publica `PriceRecorded(UUID workspaceId, UUID priceId, UUID marketId, UUID productId, UUID actorUserId)`.
7. Retorna HTTP `201` com `QuickPriceView(id, marketRef, productId, productName, unit, quantity, unitPrice, observedOn, source)` onde `source = "QUICK"` e `unitPrice` vem com 4 casas decimais.

**Auditoria e SSE ao vivo:**

- `AuditListeners`: escuta `PriceRecorded` e grava `action = "price.recorded"`,
  `target_type = "MARKET"` (já aceito desde `V40`, sem precisar alterar `CHECK` de `audit_events` na
  13.1), `target_id = event.marketId()`, `metadata = Map.of("source", "QUICK")`. Nenhum valor,
  nenhum nome de produto e nenhuma coordenada entram em `metadata` ou em logs.
- `LiveRelay`: escuta `PriceRecorded` (`AFTER_COMMIT`) e envia a notificação existente
  `entity = "shopping-list"` com `new Everyone()` e `ModuleKey.MARKETS` (não expõe produto nem
  preço).
- Web (`web/src/shared/live/invalidation.ts`): adiciona `marketsPrices = ['markets', 'prices'] as const`
  ao mapa de `'shopping-list'` (mantendo `marketsList`, `marketsCompare` e `marketsProducts` sem
  importar `shared/api/markets.ts` no bundle inicial; o teste de `invalidation` confere a
  correspondência). As chaves de histórico e inflação (13.2) ficam sob `['markets', 'products', ...]`
  (ou prefixo incluído na mesma lista) para invalidarem automaticamente.

**Componente reutilizável `QuickPriceSheet` (web):**

- Aberto a partir de:
  1. `MarketCardPage` / `MarketPrices` (botão "Registrar preço rápido", com `marketRef` já fixo e
     visível apenas para `OWNER`/`ADULT` quando o mercado não está arquivado);
  2. `ProductsPage` (ação por produto para `OWNER`/`ADULT`, com `productId` e `unit` pré-preenchidos);
  3. `ShoppingListPage` (ação discreta por item para `OWNER`/`ADULT` — oculta para `YOUTH`/`VIEWER`
     —, com `productId` e `unit` pré-preenchidos).
- Quando `marketRef` não vier fixo, oferece seleção entre os mercados já conhecidos pela família
  (extraídos dos preços já carregados na tela), mais os mercados próximos se já houver posição salva
  em `locationStore` ou endereço da família (sem nunca acionar geolocalização sozinho), e um atalho
  para `/mais/feira`.
- Usa `ProductPicker` existente para escolher ou criar produto quando `productId` não vier fixo.
- Permite informar preço unitário, unidade (padrão: unidade do produto), quantidade opcional (ex.:
  `500` g) e data (padrão: hoje em `America/Sao_Paulo`, `max` = hoje). Confirmação calma: "Preço
  registrado. Ele não vira um gasto no orçamento."
- Invalida `marketsKeys.prices(ws, ref)`, `marketsKeys.products(ws, ...)`,
  `marketsKeys.list(ws)` e `marketsKeys.compare(ws, ...)`.

#### Seletor de raio de busca (`1–10 km`)

O backend (`MarketSearchService`) já define `MIN_RADIUS_KM = 1`, `MAX_RADIUS_KM = 10` e
`DEFAULT_RADIUS_KM = 3`, e `useMarketSearch(ws, center, radiusKm)` já aceita o parâmetro.

- `web/src/features/markets/locationStore.ts`: adiciona o campo opcional
  `radiusKm?: 1 | 2 | 3 | 5 | 10` em `StoredLocation` (validado em `readLocation`; qualquer valor
  ausente ou inválido cai em `3`). `writeLocation` e `patchLocation` preservam `radiusKm` ao trocar
  o modo ou gravar consentimento de mapa/Instagram.
- `web/src/features/markets/FeiraPage.tsx`: adiciona controle acessível de raio (`1 km`, `2 km`,
  `3 km`, `5 km`, `10 km`, padrão `3 km`), passa o valor escolhido para `useMarketSearch(ws, from, radiusKm)`
  e substitui o `DEFAULT_RADIUS_KM` fixo na chamada a `listMarkets(search.data, from, radiusKm)`.
- O valor fica apenas no aparelho (chave `liberdade.markets.<userId>`), sendo limpo ao sair da conta.

#### Normalização de unidades (`G ↔ KG`, `ML ↔ L`)

Novo helper puro no domínio (`markets/domain/UnitNormalizer.java` ou método em
`ComparisonCalculator`):

| Unidade registrada      | Dimensão | Unidade canônica | Fator de preço (`unitPrice`)   | Fator de quantidade (`item.quantity`) |
| ----------------------- | -------- | ---------------- | ------------------------------ | ------------------------------------- |
| `KG`                    | `MASS`   | `KG`             | `× 1`                          | `× 1`                                 |
| `G`                     | `MASS`   | `KG`             | `movePointRight(3)` (`× 1000`) | `movePointLeft(3)` (`÷ 1000`)         |
| `L`                     | `VOLUME` | `L`              | `× 1`                          | `× 1`                                 |
| `ML`                    | `VOLUME` | `L`              | `movePointRight(3)` (`× 1000`) | `movePointLeft(3)` (`÷ 1000`)         |
| `UN`, `CX`, `PCT`, `DZ` | Exata    | própria          | `× 1`                          | `× 1`                                 |

- `movePointRight(3)` e `movePointLeft(3)` são operações decimais **exatas** em `BigDecimal`: não há
  dízima periódica nem arredondamento no meio da conta.
- Em `ComparisonCalculator`:
  - Se todos os mercados escolhidos têm preços na **mesma unidade literal**, mantém exatamente o
    cálculo atual (`unitPrice × item.quantity`), preservando 100% de compatibilidade com preços
    existentes.
  - Se os mercados diferem, mas pertencem à **mesma dimensão conversível** (`G` e `KG`, ou `ML` e
    `L`):
    - Se a unidade do produto (`products.unit`, passada em `ItemPrices`) pertence à mesma dimensão,
      o item entra em `common`, usando `normalizedUnitPrice × quantityInCanonical` (ex.: produto em
      `G` com quantidade `500` → `0.5 kg × preço/kg`), arredondando o total de cada mercado uma única
      vez para 2 casas (`HALF_EVEN`).
    - Se `products.unit` está fora da dimensão (ex.: produto cadastrado como `UN` pela lista rápida,
      mas com um preço em `G` e outro em `KG`), não adivinhamos se `quantity = 2` significa `2 g` ou
      `2 kg`: o item permanece em `unitMismatch`, com aviso na tela orientando a ajustar a unidade em
      Produtos.
  - Mistura entre dimensões incompatíveis (ex.: `KG` vs. `UN`, `L` vs. `CX`, `KG` vs. `L`) continua
    em `unitMismatch`.
- `MarketViews.ComparePriceView` ganha campos opcionais `normalizedUnitPrice` (`@Nullable String`,
  4 casas) e `normalizedUnit` (`@Nullable ProductUnit`), preenchidos quando houve conversão (`G → KG`
  ou `ML → L`), sem remover `unitPrice` nem `unit`. A interface mostra ambos de forma calma (ex.:
  "R$ 0,04/g · equiv. R$ 40,00/kg").

### 5.4 Entrega 13.2: histórico de preços e inflação da cesta vs. `IPCA_12M`

#### Histórico de preços por produto

`GET /v1/workspaces/{ws}/markets/products/{id}/history?window=90d|12m` (padrão `12m`).

- Todos os papéis (`OWNER`, `ADULT`, `YOUTH`, `VIEWER`).
- `404` se o produto não existir no workspace; `422` (`history.window_invalid`) se `window` não for
  `90d` ou `12m`.
- Janela calculada em `America/Sao_Paulo`: `90d` = `[hoje − 90 dias, hoje]`; `12m` = `[hoje − 12 meses, hoje]`.
- Consulta todas as linhas de `price_records` daquele `(workspace_id, product_id)` na janela, em
  ordem cronológica (`observed_on ASC, created_at ASC, id ASC`), com `LEFT JOIN` para nome/ref do
  mercado.
- Origem de cada ponto: `source = "RECEIPT"` quando `receipt_id IS NOT NULL`, ou `"QUICK"` quando
  `receipt_id IS NULL` (sem coluna extra no banco).
- Normalização: define a dimensão canônica pela unidade atual do produto (`products.unit`). Pontos na
  mesma dimensão recebem `normalizedUnitPrice` (4 casas) e `normalizedUnit` (`KG`, `L`, ou a própria
  unidade exata). Pontos de outra dimensão mantêm `unit` e `unitPrice` originais, com
  `normalizedUnitPrice = null`, e ligam `hasIncompatibleUnits = true`.
- **Resposta (`ProductHistoryView`):**
  - `productId`, `productName`, `productUnit`, `canonicalUnit`, `window`, `hasIncompatibleUnits`.
  - `summary` (`null` quando não há pontos compatíveis): `firstDate`, `lastDate`, `firstPrice`,
    `lastPrice`, `minPrice`, `maxPrice`, `variationPercent` (`null` quando há menos de 2 dias
    distintos compatíveis; calculado sobre a média diária por `observed_on` — mesmo helper de
    `BasketInflationCalculator` — como `((lastDayMean − firstDayMean) ÷ firstDayMean) × 100`,
    arredondado em 2 casas `HALF_EVEN`, para que `12m` bata exatamente com `/markets/inflation`).
    _(Decisão do desenho.)_
  - `points[]`: `observedOn`, `marketRef`, `marketName`, `unit`, `unitPrice`, `normalizedUnit`,
    `normalizedUnitPrice`, `quantity`, `source`.

#### Inflação da cesta pessoal vs. `IPCA_12M`

`GET /v1/workspaces/{ws}/markets/inflation?window=12m` (aceita apenas `12m`; padrão `12m`).

- Todos os papéis (`OWNER`, `ADULT`, `YOUTH`, `VIEWER`).
- Lógica pura em `markets/domain/BasketInflationCalculator.java` (zero Spring/JDBC/rede):
  1. Recebe a janela (`[hoje − 12 meses, hoje]` em `America/Sao_Paulo`) e todas as observações dos
     produtos da família nessa janela, já com a unidade cadastrada de cada produto.
  2. Para cada produto, mantém as observações compatíveis com a dimensão canônica do produto (usa
     `UnitNormalizer` exato para `G ↔ KG` e `ML ↔ L`). Produtos com observações descartadas por
     unidade incompatível incrementam `incompatibleProductCount`.
  3. Agrupa observações compatíveis por dia (`observed_on`) usando o mesmo helper diário do
     histórico: se houver mais de um registro no mesmo dia (ex.: dois mercados), calcula a média
     aritmética dos preços normalizados daquele dia com `MathContext.DECIMAL128` (sem estourar em
     dízimas como `÷ 3`). _(Decisão do desenho.)_
  4. Um produto é **elegível** se possuir pelo menos **2 dias distintos** na janela e a distância
     entre o primeiro dia (`firstDate`) e o último dia (`lastDate`) for **≥ 30 dias**
     (`ChronoUnit.DAYS.between(firstDate, lastDate) >= 30`).
  5. Variação do produto: `variationPct = (lastPrice − firstPrice) ÷ firstPrice × 100` (precisão
     alta no cálculo interno, escala 8, `HALF_EVEN`).
  6. Se houver **menos de 3 produtos elegíveis**, o agregado retorna `status = "INSUFFICIENT_DATA"` e
     `personalVariationPercent = null` (mantendo `comparableCount`, `requiredCount = 3` e a
     referência do `IPCA_12M`, se disponível).
  7. Com **≥ 3 produtos elegíveis**, retorna `status = "OK"`, `methodology = "EQUAL_WEIGHT_MEAN"` e
     `personalVariationPercent` = média aritmética simples das variações percentuais dos produtos
     elegíveis, arredondada em 2 casas (`HALF_EVEN`).
- **Integração com `indicators` (tratamento gracioso):**
  - `markets` consulta `Modules.isEnabled(workspaceId, ModuleKey.INDICATORS)`.
  - Se o módulo `indicators` estiver **desligado**: `ipca12m = null` e `ipcaStatus = "MODULE_OFF"`
    (a tela explica que o `IPCA_12M` pode ser habilitado ligando Indicadores em Módulos, sem bloquear
    a variação pessoal da família).
  - Se estiver **ligado**, chama `inflationReference.latestIpca12m()`:
    - vazio (sem pontos coletados ainda): `ipca12m = null`, `ipcaStatus = "UNAVAILABLE"`;
    - presente com `stale = true`: devolve `ipca12m` completo com `stale = true` e
      `ipcaStatus = "STALE"` (o `SourceStamp` mostra o aviso de desatualização);
    - presente e atual: `ipcaStatus = "OK"`.
- **Resposta (`BasketInflationView`):**
  - `window`, `periodStart`, `periodEnd`, `status` (`OK` | `INSUFFICIENT_DATA`), `methodology`,
    `personalVariationPercent`, `comparableCount`, `requiredCount` (`3`),
    `excludedShortSpanCount`, `incompatibleProductCount`.
  - `ipcaStatus` (`OK` | `STALE` | `UNAVAILABLE` | `MODULE_OFF`) e `ipca12m` (`InflationSnapshot`
    ou `null`).
  - `products[]` (ordenados por `productName`): `productId`, `productName`, `canonicalUnit`,
    `firstDate`, `firstPrice`, `lastDate`, `lastPrice`, `spanDays`, `variationPercent`.
- **Nota educativa / CVM:** exibida sempre na tela de inflação, em linguagem calma:
  > "Esta comparação é apenas educativa. Ela mostra a média simples da variação dos produtos que a
  > família registrou com pelo menos 30 dias de intervalo, sem pesar quanto foi comprado de cada um.
  > O IPCA 12 meses é medido pelo IBGE para uma cesta fixa de consumo e divulgado pelo Banco
  > Central; não é recomendação financeira nem de investimento."

#### Gráfico acessível (web)

- Tanto `/mais/feira/produtos/:id/historico` quanto `/mais/feira/inflacao` oferecem alternância
  explícita entre **Gráfico** e **Tabela** (ex.: `aria-pressed` ou `tablist`), e a tabela HTML
  semântica fica disponível para leitores de tela e teclado mesmo quando o gráfico está ativo
  (seguindo o padrão de `web/src/features/dashboard/EChart.tsx`, com `aria-hidden="true"` no contêiner
  SVG do ECharts).
- Para não criar importação cruzada entre `features/markets` e `features/dashboard`, `EChart` pode
  ser extraído para `web/src/shared/ui/EChart.tsx` (fora do barrel `shared/ui/index.ts`, mantendo
  exatamente o allowlist atual: `PieChart`, `LineChart`, `BarChart`, `GridComponent`,
  `DatasetComponent` e `SVGRenderer`, sem adicionar `TooltipComponent` nem `LegendComponent` para
  preservar o tamanho do chunk e os mocks do painel). _(Decisão do desenho.)_
- Na tela de histórico: série cronológica dos preços normalizados com **legenda em HTML acessível**
  fora do SVG (símbolos e rótulos por mercado, sem depender apenas de cor); valores pontuais ficam
  na tabela HTML acessível abaixo/alternável (sem depender de tooltip de hover em celular).
- Na tela de inflação: barras horizontais neutras comparando a variação pessoal da cesta e o
  `IPCA_12M` (quando disponível), acompanhadas de `SourceStamp` com fonte ("Banco Central do
  Brasil"), data de referência, URL da série e estado `stale`.

### 5.5 Entrega 13.3: modelos de lista de compras e comparação dividida em dois mercados

#### Migração `V50__feira_v2_templates.sql`

```sql
-- Reusable shopping list templates ("Feira v2", plan 13.3).
-- V40-V43 belong to plan 10; V44+ are reserved for plan 12.

CREATE TABLE shopping_list_templates (
    id           uuid        PRIMARY KEY DEFAULT uuidv7(),
    workspace_id uuid        NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    name         text        NOT NULL CHECK (char_length(btrim(name)) BETWEEN 1 AND 60),
    created_by   uuid        NULL,
    created_at   timestamptz NOT NULL DEFAULT now(),
    updated_at   timestamptz NOT NULL DEFAULT now(),
    UNIQUE (workspace_id, id),
    FOREIGN KEY (workspace_id, created_by)
        REFERENCES memberships (workspace_id, id) ON DELETE SET NULL (created_by)
);

CREATE UNIQUE INDEX shopping_list_templates_name_once
    ON shopping_list_templates (workspace_id, lower(btrim(name)));

CREATE TABLE shopping_list_template_items (
    id           uuid          PRIMARY KEY DEFAULT uuidv7(),
    workspace_id uuid          NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    template_id  uuid          NOT NULL,
    product_id   uuid          NOT NULL,
    quantity     numeric(19,4) NOT NULL DEFAULT 1 CHECK (quantity > 0),
    position     int           NOT NULL,
    UNIQUE (workspace_id, template_id, product_id),
    FOREIGN KEY (workspace_id, template_id)
        REFERENCES shopping_list_templates (workspace_id, id) ON DELETE CASCADE,
    FOREIGN KEY (workspace_id, product_id)
        REFERENCES products (workspace_id, id) ON DELETE CASCADE
);

-- Supports the 12m workspace-wide basket inflation query cleanly.
CREATE INDEX price_records_by_workspace_date
    ON price_records (workspace_id, observed_on DESC);
```

- Unicidade sem diferenciar maiúsculas/minúsculas e espaços nas pontas por família via
  `shopping_list_templates_name_once`.
- Limites aplicados no serviço sob `list.lockAdds(workspaceId)`:
  - máximo de **20 modelos** por família (`422` `template.limit_reached`);
  - máximo de **100 itens** por modelo (`422` `template.too_many_items`).
- **Junção de produtos (`ProductMergeService`):** na mesma transação que atualiza
  `shopping_list_items`, atualiza `shopping_list_template_items` em todos os modelos do workspace:
  - se um modelo contém ambos (`keepId` e `removeId`), soma `quantity` (recusando com `422`
    `list.quantity_too_large` se atingir `QUANTITY_LIMIT`) na linha de `keepId` e apaga a linha de
    `removeId`;
  - se contém apenas `removeId`, troca `product_id` para `keepId`.
  - Isso evita que `DELETE FROM products` apague o item de modelos por `ON DELETE CASCADE`.

#### Endpoints de modelos

| Método e rota                                                | Papéis                              | Comportamento                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                   |
| ------------------------------------------------------------ | ----------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `GET /v1/workspaces/{ws}/markets/list/templates`             | `OWNER`, `ADULT`, `YOUTH`, `VIEWER` | Lista modelos da família (`lower(name), id`), cada um com seus itens (`position, id`), nome e unidade atuais do produto                                                                                                                                                                                                                                                                                                                                                                                         |
| `POST /v1/workspaces/{ws}/markets/list/templates`            | `OWNER`, `ADULT`                    | HTTP `201`. Aceita `{name, items?, fromCurrentList?}`. Com `fromCurrentList = true`, copia a lista ativa inteira (exige lista não vazia e `<= 100` itens; se `items` também vier, `422`). Sem `fromCurrentList`, aceita `0`–`100` itens únicos de produtos existentes no workspace. Duplicidade de nome: `409` `template.name_taken`                                                                                                                                                                            |
| `PATCH /v1/workspaces/{ws}/markets/list/templates/{id}`      | `OWNER`, `ADULT`                    | Atualiza `name` e/ou substitui `items` atomicamente (`0`–`100` itens únicos, `quantity > 0`, produtos da família). `404` se inexistente; `409` se nome colidir                                                                                                                                                                                                                                                                                                                                                  |
| `DELETE /v1/workspaces/{ws}/markets/list/templates/{id}`     | `OWNER`, `ADULT`                    | HTTP `204`. Remove modelo e itens em cascata. `404` se inexistente                                                                                                                                                                                                                                                                                                                                                                                                                                              |
| `POST /v1/workspaces/{ws}/markets/list/templates/{id}/apply` | `OWNER`, `ADULT`, `YOUTH`           | Mescla na lista ativa apenas os itens que **ainda não estão** na lista (`INSERT ... ON CONFLICT (workspace_id, product_id) DO NOTHING`), preservando quantidade e estado marcado de itens já presentes. Posiciona os novos ao final (`max(position) + 1`). Se os novos itens ultrapassarem `ShoppingListService.MAX_ITEMS` (`300`), falha atomicamente com `422` `list.full`. Publica `ShoppingListChanged(workspaceId)` se `addedCount > 0`. Retorna `ApplyTemplateView(templateId, addedCount, skippedCount)` |

**Telas:**

- Em `ShoppingListPage`: botões "Modelos" (link para `/mais/feira/modelos`) e, para `OWNER`/`ADULT`
  quando há itens na lista, "Salvar lista atual como modelo" (abre sheet pedindo apenas o nome).
- Em `/mais/feira/modelos`: lista de modelos com quantidade de itens, botão "Aplicar na lista"
  (`OWNER`/`ADULT`/`YOUTH`) exibindo aviso calmo ("N itens adicionados. M já estavam na lista."), e
  para `OWNER`/`ADULT` ações de criar, editar nome/itens/quantidades e excluir (com confirmação).

#### Comparação neutra "Dividir a lista entre dois mercados"

Estende `ComparisonCalculator` e `CompareService` (e o retorno `CompareView`, adicionando
`splitTwoMarkets` como `@Nullable SplitComparisonView`):

- Preenchido **apenas** quando `chosen.size() == 2` e `comparison.commonCount() > 0`. Com 3
  mercados ou 0 itens comuns, retorna `null`.
- Usa exatamente os itens em `comparison.common()` (já normalizados em `KG`/`L` quando aplicável,
  conforme §5.3), comparando o custo exato da linha sem arredondamento intermediário:
  - `costA < costB`: item entra em `first`;
  - `costB < costA`: item entra em `second`;
  - `costA == costB`: item entra em `tied` ("mesmo preço nos dois mercados", evitando desempate
    arbitrário).
- Arredondamento:
  - `first.subtotal`, `second.subtotal` e `tied.subtotal`: soma exata de cada subconjunto
    arredondada para 2 casas (`HALF_EVEN`).
  - `combinedTotal`: soma exata de todos os custos escolhidos (um por item comum), arredondada uma
    única vez para 2 casas (`HALF_EVEN`).
  - `differenceVsFirst = totalFirst − combinedTotal` e
    `differenceVsSecond = totalSecond − combinedTotal`, garantindo consistência aritmética com os
    totais exibidos na mesma tela.
- Estrutura `SplitComparisonView`:
  - `first`: `{ref, name, itemCount, subtotal, productIds[]}`;
  - `second`: `{ref, name, itemCount, subtotal, productIds[]}`;
  - `tied`: `{itemCount, subtotal, productIds[]}`;
  - `combinedTotal`, `differenceVsFirst`, `differenceVsSecond`.
- **Exibição neutra em `ComparePage`** (estritamente conforme `messagesNeutral.test.ts` — sem
  nenhuma ocorrência de `barato`, `economi`, `melhor` ou `vencedor`):
  - Título: "Dividir a lista entre dois mercados"
  - Subtítulo: "Considerando o menor preço registrado em cada item comum."
  - Linhas:
    - "{mercadoA} ({n} itens): {subtotal}"
    - "{mercadoB} ({m} itens): {subtotal}"
    - Quando houver empate: "Mesmo preço nos dois ({t} itens): {subtotal}"
    - "Total combinado: {combinedTotal}"
    - "Diferença em relação a comprar tudo em {mercadoA}: {differenceVsFirst}"
    - "Diferença em relação a comprar tudo em {mercadoB}: {differenceVsSecond}"
    - Quando ambas as diferenças forem `0,00`: "Não há diferença entre dividir e comprar tudo em um só mercado."
  - Nota de fonte: "Com base nos últimos preços registrados pela família; valores e estoque podem
    variar na loja."
  - A lista de itens de cada subconjunto pode ser expandida (accordion/details nativo acessível) para
    não poluir a tela no celular.

### 5.6 Privacidade, auditoria, exportação, ajuda e pacote

- **LGPD e dados pessoais:**
  - Preços rápidos e modelos pertencem à família (base legal: execução do contrato do serviço ligado
    pela família) e nunca contêm CPF, nota fiscal, endereço em texto nem coordenadas precisas.
  - Exclusão da família apaga `shopping_list_templates` e `shopping_list_template_items` em cascata
    (`ON DELETE CASCADE`). Saída de membro anula `shopping_list_templates.created_by` via FK composta
    `ON DELETE SET NULL (created_by)`.
  - `radiusKm` fica somente no `localStorage` sob `liberdade.markets.<userId>` e é limpo ao sair.
- **Logs e auditoria:**
  - `price.recorded` grava apenas `target_type = "MARKET"`, `target_id = marketId` e
    `metadata = {"source": "QUICK"}` — sem valor, sem nome de produto, sem coordenadas.
  - Operações de modelos não gravam conteúdo de lista em log ou auditoria (mesma política cotidiana
    de `ShoppingListService`).
- **Exportação (`privacy`):**
  - Na entrega 13.3, `MarketsExport` ganha `listTemplates(UUID workspaceId)` e `ExportService`
    adiciona:
    - arquivo `feira-modelos.csv` (colunas: `modelo_id`, `nome`, `criado_em`, `atualizado_em`,
      `produto_id`, `quantidade`, `posicao`; uma linha por item, ou uma linha com colunas de item
      vazias se o modelo não tiver itens; quantidades com 4 casas e vírgula via `fourDecimals`,
      mesmo padrão de `feira-lista.csv` e `feira-precos.csv`);
    - chave `"shoppingListTemplates"` no JSON exportado;
    - incremento de `FORMAT_VERSION` em **`+1` sobre a versão vigente da `main`** no momento da
      implementação (hoje a `main` está em `11`; o Plano 12 pode avançá-la antes se for mesclado
      primeiro).
  - Preços rápidos já saem automaticamente em `feira-precos.csv` com `nota_id` vazio (`""`).
  - Dados de `osm_markets` e `indicator_points` (públicos) nunca entram na exportação.
- **Ajuda contextual (`helpCoverage.test.ts`):**
  - Novas chaves em `TipId` / `screenTips` / `routeHelp` (`web/src/shared/help/catalog.ts`) e
    `web/src/shared/help/messages.pt-BR.ts` (≤ 140 caracteres, até duas frases, sem perda):
    - `/mais/feira/produtos/:id/historico` → `{ tip: 'product-history' }`
    - `/mais/feira/inflacao` → `{ tip: 'basket-inflation' }`
    - `/mais/feira/modelos` → `{ tip: 'list-templates' }`
- **Pacote inicial (`check:chunks`):**
  - Todo código novo mora em `features/markets/` ou em importação dinâmica; `shared/api/markets.ts`
    permanece fora do barrel `shared/api`; ECharts SVG é carregado apenas nos chunks de histórico e
    inflação. Orçamento permanece `≤ 200 KB` gzip inicial e `≤ 260 KB` gzip por chunk lazy.
- **Política de privacidade:** não requer nova versão se o texto vigente já cobre preços registrados
  manualmente na Feira e listas de compras (a confirmar na revisão do PR 13.1 — nenhum dado novo de
  terceiros nem nova coleta externa é introduzida).

### 5.7 Alinhamento com o Plano 12 e a issue #84

- **Plano 12.1 (`FamilyProductView.lastPrice`):** o Plano 12 (§5.6) estende a resposta de busca de
  produtos da Feira com `LastPriceView(unitPrice, unit, observedOn, marketName)` (sem `quantity` na
  entrega 12.1; o preço rápido continua gravando `quantity` em `price_records` para o histórico e
  exportação CSV). Como a entrega 13.1 grava preços rápidos diretamente em `price_records` (com
  `receipt_id = NULL`, preservando `unit`, `quantity` e `unit_price` exatos no valor digitado pela
  família), `FamilyProductView.lastPrice` — ao ler a linha mais recente pela ordenação
  `observed_on DESC, created_at DESC, id DESC` de `PriceRepository` — enxerga automaticamente tanto
  preços de NFC-e quanto preços de feira livre ou gôndola. A normalização `G ↔ KG` e `ML ↔ L` é
  aplicada somente em leitura/comparação, sem alterar o registro gravado. _(Decisão do desenho.)_
- **Plano 12 (migrações):** as entregas do Plano 12 usam `V44`–`V46`. Como o Flyway está com
  `out-of-order = false`, a migração única do Plano 13 (`V50__feira_v2_templates.sql`) só deve ir
  para a `main` após `V44`–`V46`, ou usar o próximo número sequencial livre na `main` ao abrir o
  PR 13.3. _(Decisão do desenho.)_
- **Issue #84 (`primeira-versao.md`):** a #84 reúne pontos menores da leitura de notas (10.2), como
  a ordem de validação de nota repetida com link inválido. O Plano 13 não altera
  `ReceiptLookupService`, as validações de `ReceiptSaveService`, o leitor de QR nem leitores de
  UF; o único ponto em comum é a assinatura de `PriceRepository.insert` (`receiptId` anulável), sem
  sobreposição nem conflito.

## 6. O que fica com quem constrói

- Nomes internos exatos de services, controllers, DTOs, componentes React e chaves de mensagem
  (`markets.*`), seguindo os padrões de `markets/internal/` e `features/markets/`.
- Confirmação do `FORMAT_VERSION` exato da exportação no momento de abrir o PR 13.3 (`+1` sobre o
  valor vigente em `ExportService.java` na `main`).
- Extração de `EChart.tsx` para `web/src/shared/ui/EChart.tsx` (fora do barrel), mantendo o
  allowlist atual de 6 módulos ECharts e legenda HTML fora do SVG.
- **Decisões tomadas na revisão do desenho (`*(Decisão do desenho)*`):**
  - **Flyway sequencial:** não habilitar `out-of-order`; usar `V50` apenas após `V44`–`V46` ou o
    próximo número sequencial livre na `main` ao abrir o PR 13.3.
  - **Mercado arquivado no preço rápido:** recusar com o código existente `409 market.archived`
    (diferente de notas NFC-e já emitidas, que aceitam mercado arquivado como histórico).
  - **Variação unificada por média diária:** `ProductHistoryView.summary.variationPercent` e
    `BasketInflationCalculator` usam o mesmo helper diário (`MathContext.DECIMAL128`, resultado em 2
    casas `HALF_EVEN`) para que os números de `12m` coincidam.
  - **`EChart` enxuto:** sem `TooltipComponent`/`LegendComponent` adicionais; legenda HTML acessível
    fora do SVG e valores pontuais na tabela acessível.
- **Decisões/perguntas abertas para confirmar ao construir:**
  1. **Piso de data para `observedOn` no preço rápido:** validar apenas `<= hoje (America/Sao_Paulo)`
     ou adicionar piso (ex.: `2000-01-01` ou 5 anos atrás) para evitar erro de digitação no ano?
  2. **Edição/exclusão de preço rápido errado:** este spec não cria `DELETE/PATCH /markets/prices/{id}`
     para manter o escopo enxuto; se a família pedir correção sem gravar novo preço no mesmo dia,
     tratar em PR curto futuro.
  3. **Empate na comparação dividida em 2 mercados:** o desenho propõe grupo neutro `tied` ("Mesmo
     preço nos dois"). Confirmar na revisão visual se prefere exibir em linha separada ou dentro da
     nota abaixo da lista.
  4. **Unidade do produto em `UN` com preços em `G` e `KG`:** o desenho mantém em `unitMismatch`
     para não assumir escala 1000× na `quantity` da lista. Confirmar a redação do aviso orientando a
     ajustar a unidade em Produtos.
  5. **Limite de data na política de privacidade:** confirmar se a política vigente cobre preços
     informados sem nota fiscal (nenhum terceiro recebe dados novos).
  6. **Índice `price_records_by_workspace_date`:** incluído em `V50` na 13.3; se a entrega 13.2
     precisar dele antes em ambientes maiores, verificar o plano de execução antes de decidir criar
     migração separada ou aguardar a 13.3.

## 7. Testes

- **13.1:**
  - `QuickPriceIT`: cria preço em mercado `OSM` (criando linha em `markets`) e mercado `FAMILY`;
    `receipt_id` fica `NULL`; produto existente vs. `newProductName` (cria produto + alias e reusa
    alias/nome normalizado); recusa `productId` e `newProductName` juntos ou ausentes (`422`),
    `unitPrice <= 0` (`422`), `quantity <= 0` (`422`), `observedOn` futuro em `America/Sao_Paulo`
    (`422`), mercado arquivado (`409` `market.archived`); publica `PriceRecorded` e grava `audit_events` com
    `action = 'price.recorded'`, `target_type = 'MARKET'` e sem preço/nome/coordenadas no `metadata`;
    SSE emite `shopping-list`.
  - `ComparisonCalculatorTest`: `G ↔ KG` e `ML ↔ L` com `BigDecimal` exato (sem arredondamento no
    meio, inclusive valores fracionados tipo `0.0375`/g); `item.quantity` convertido conforme
    `products.unit` (`G`/`KG`/`ML`/`L`); `products.unit = UN` com preços em `G` e `KG` cai em
    `unitMismatch`; `UN/CX/PCT/DZ` continuam exigindo correspondência exata.
  - Web: `locationStore.test.ts` (persistência e validação de `radiusKm` em `1,2,3,5,10`, fallback
    para `3`, preservação ao mudar modo/consentimento); `FeiraPage.test.tsx` (envia `radiusKm`
    escolhido para busca e filtra corretamente); `QuickPriceSheet.test.tsx` (sucesso, erro, campos
    pré-preenchidos, oculto para `YOUTH`/`VIEWER`); `live` invalidation test (prefixo
    `marketsPrices`).
- **13.2:**
  - `BasketInflationCalculatorTest` (domínio puro): `< 3` produtos elegíveis → `INSUFFICIENT_DATA`;
    intervalo `< 30` dias excluído; múltiplas observações no mesmo dia viram média diária com
    `MathContext.DECIMAL128` (incluindo caso com 3 observações gerando dízima);
    normalização `G ↔ KG` e `ML ↔ L`; unidades incompatíveis contabilizadas; média simples
    verificada com caso exato (`HALF_EVEN`).
  - `InflationReferenceIT` / `MarketsInflationIT`: módulo `indicators` desligado (`MODULE_OFF`);
    `IPCA_12M` ausente (`UNAVAILABLE`); `IPCA_12M` antigo (`STALE`); `IPCA_12M` presente (`OK`).
  - `ProductHistoryIT`: `90d` e `12m`, ordem cronológica, `source = RECEIPT` vs. `QUICK`, `404` para
    produto de outra família, `422` para janela inválida, `hasIncompatibleUnits`, consistência exata
    de `summary.variationPercent` (`12m`) com `/markets/inflation` quando há múltiplos preços no dia.
  - `ApplicationModulesTest`: confirma zero ciclo no Spring Modulith com
    `markets → indicators` e nenhum acesso a `indicators.internal`.
  - Web: testes das telas de histórico e inflação com alternância Gráfico ↔ Tabela, legenda HTML
    acessível fora do SVG, `SourceStamp`, nota educativa/CVM e estados vazios/desligado/stale.
- **13.3:**
  - `ShoppingListTemplatesIT`: CRUD completo, limite de 20 modelos e 100 itens, nome único
    case-insensitive com `btrim` (`409`), `fromCurrentList = true` (inclusive erro em lista vazia e
    lista > 100), `apply` idempotente (não duplica nem sobrescreve quantidade/checked de itens já
    presentes), `apply` respeitando teto de `300` itens na lista ativa (`422` atômico),
    `ShoppingListChanged` emitido apenas quando `addedCount > 0`.
  - `ProductMergeIT`: juntar dois produtos presentes em um modelo soma quantidades (ou recusa acima
    de `QUANTITY_LIMIT`) e move produto quando apenas `removeId` estava no modelo, sem perder itens.
  - `ComparisonCalculatorTest`: divisão em 2 mercados (`first`, `second`, `tied`, `combinedTotal`,
    `differenceVsFirst`, `differenceVsSecond`), consistência entre totais arredondados e diferenças,
    `null` com 3 mercados ou 0 itens comuns.
  - Exportação e LGPD: `ExportTemplatesIT` confirma `feira-modelos.csv` (inclusive modelo vazio),
    `shoppingListTemplates` no JSON, `FORMAT_VERSION` incrementado, `nota_id` vazio para preço rápido
    em `feira-precos.csv`, exclusão em cascata ao remover a família e `created_by` nulo ao remover
    membro.
- **Transversais (em todas as entregas):**
  - `RoleMatrixIT`: cobre todas as novas rotas para `OWNER`, `ADULT`, `YOUTH`, `VIEWER` e outra
    família (`404`/`403`).
  - `messagesNeutral.test.ts`: garante ausência de `/barato|economi|melhor|vencedor/i` em todas as
    mensagens novas.
  - `helpCoverage.test.ts` e `web/src/shared/help/messages.test.ts`: cobertura das 3 rotas novas e
    dicas `≤ 140` caracteres.
  - `check:chunks`: inicial `≤ 200 KB` gzip e chunks sob demanda `≤ 260 KB` gzip.
  - E2E (Playwright): fluxo de preço rápido, histórico/inflação com tabela acessível, criação e
    aplicação de modelo e comparação dividida em 2 mercados (incluindo checagem `axe`).

## 8. Entrega

Três PRs independentes, cada um utilizável sozinho:

1. **13.1 (PR 1):** `POST /markets/prices`, `PriceRecorded`, auditoria + SSE/invalidação,
   `QuickPriceSheet` nas 3 telas, seletor de raio (`1–10 km`) em `locationStore`/`FeiraPage` e
   normalização `G ↔ KG` / `ML ↔ L` no `ComparisonCalculator`.
   - _Critério de saída:_ pessoa `OWNER`/`ADULT` registra preço sem nota em feira livre, vê na
     hora em outro aparelho, ajusta raio e vê comparação normalizada entre `G` e `KG`.
2. **13.2 (PR 2):** interface `InflationReference` em `indicators`, `allowedDependencies` em
   `markets`, `BasketInflationCalculator`, endpoints `/products/{id}/history` e `/inflation`, telas
   lazy com gráfico ECharts SVG + legenda HTML + tabela acessível, `SourceStamp`, nota educativa e dicas de ajuda.
   - _Critério de saída:_ histórico de um produto alterna gráfico/tabela; tela de inflação compara
     cesta pessoal ao `IPCA_12M` e degrada com calma quando `indicators` está desligado ou há `< 3`
     produtos comparáveis.
3. **13.3 (PR 3):** migração `V50__feira_v2_templates.sql` (ou próximo número sequencial na `main`),
   CRUD + `apply` de modelos, ajuste em `ProductMergeService`, comparação dividida em 2 mercados no
   `ComparisonCalculator`/`ComparePage`, exportação `feira-modelos.csv` + bump de `FORMAT_VERSION`
   (`+1` sobre `main`) e dicas de ajuda.
   - _Critério de saída:_ família salva a lista atual como modelo, `YOUTH` aplica o modelo sem
     duplicar itens, `ComparePage` exibe a divisão neutra em 2 mercados e `ExportService` entrega
     `feira-modelos.csv` completo.
