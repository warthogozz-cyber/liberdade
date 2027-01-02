# Plano 15: Construtor (design)

> **Status:** Aprovado para fatiamento · **Data:** 2027-01-02 · **Issue:** [#4](https://github.com/warthogozz-cyber/liberdade/issues/4) (RF-03)

**Base:** [PRD](../../prd.md) (RF-03, RF-04 Construtor, US-10, US-11 / S2, US-14, US-34, §7, §9, §10),
[roadmap](../../roadmap.md) (Fase 2 — Construtor com fórmulas reativas),
[arquitetura](../../architecture.md),
[modelo de dados](../../data-model.md),
[spec do Plano 7](2026-11-23-liberdade-plan-7-planning-design.md) (limite de plano Grátis em Metas e SSE),
[spec do Plano 9](2026-11-24-liberdade-plan-9-extra-income-tracks-design.md) (padrão `ventures` para `NoYouth` e exportação),
[spec de ajuda e dicas](2026-11-27-liberdade-help-and-tips-design.md) (`/mais/como-funciona`, `shared/help`, `helpCoverage`),
[spec do Plano 14](2026-12-28-liberdade-plan-14-aprender-design.md) (`IndicatorRates`, `InflationReference`, `ReserveSnapshotProvider`, `EChart`),
[ADR-0006](../../adr/0006-money-representation.md),
[ADR-0007](../../adr/0007-offline-create-queue.md),
[ADR-0008](../../adr/0008-workspace-isolation.md),
[ADR-0015](../../adr/0015-revenue-model-and-billing.md),
[ADR-0016](../../adr/0016-live-sync-sse-in-process.md).

## 1. Intenção e porquê

No dia a dia de uma família, muitas contas importantes não cabem em um lançamento nem em um
orçamento mensal por categoria: dividir despesas da casa por pessoa ou por renda, montar o orçamento
de uma viagem com margem extra, planejar uma reforma com imprevistos, estimar uma festa por
convidado ou comparar propostas de compra à vista e financiada.

Hoje essas contas acabam em planilhas soltas fora do app — frágeis no celular, cheias de coordenadas
opacas (`=B4*C7/D2`), sem conexão com os indicadores ou totais da família e fáceis de quebrar quando
outra pessoa tenta ajustar um número.

O **Construtor** (`ModuleKey.BUILDER`, wire `"builder"`, rota `/mais/construtor`) traz **quadros e
tabelas reativas com nomes legíveis** ("planilha sem parecer planilha") e **5 modelos prontos
Brasil-first**, movidos por um motor de fórmulas próprio e determinístico (`BigDecimal` no servidor
como fonte da verdade + avaliador TypeScript espelhado em aritmética decimal exata no navegador para
reatividade instantânea e uso offline).

**Sucesso:** um adulto liga o módulo Construtor em `/mais/modulos`, escolhe um modelo pronto (ou
cria um quadro do zero), altera variáveis e linhas no celular (375 px) ou no desktop com recálculo
instantâneo e exato ao centavo, compartilha ao vivo com a família (permitindo ao Leitor testar
cenários "e se?" em memória sem alterar o quadro salvo), conecta opcionalmente taxas oficiais ou
totais reais somente-leitura da família no plano Família e visualiza um gráfico acessível acompanhado
de tabela HTML equivalente.

## 2. Objetivos, não-objetivos e antiobjetivos

**Objetivos**

1. Criar o módulo opcional `builder` (`ModuleKey.BUILDER`, wire `"builder"`, rota `/mais/construtor/*`),
   **desligado por padrão** em famílias novas (S2), seguindo o padrão de proteção do módulo `ventures`
   (oculto e bloqueado para `YOUTH` na v1).
2. Entregar uma UX de **quadros e tabelas reativas com nomes legíveis** contendo variáveis de entrada
   nomeadas, tabelas de itens com colunas tipadas (`R$`, `%`, número, texto e coluna-fórmula),
   blocos de resumo e gráfico opcional (`shared/ui/EChart.tsx` + tabela acessível equivalente), com
   layout **mobile-first (375 px)** em cartões e **visão tabular no desktop**.
3. Implementar um **motor de fórmulas próprio e determinístico** (sem HyperFormula): parser AST +
   grafo DAG com detecção de ciclos + limites anti-DoS + `BigDecimal` (`MathContext.DECIMAL128`,
   `HALF_EVEN`) no backend e avaliador TypeScript espelhado com aritmética decimal exata (`BigInt`)
   no frontend, validados por uma **suíte compartilhada de paridade Java ↔ TS**, com funções PT-BR
   (e aliases EN): `SOMA`, `MEDIA`, `MIN`, `MAX`, `CONTAR`, `SE`, `ARRED`, `ABS`, `SEERRO` e
   operadores `+ - * / ^ = != < <= > >= E OU NAO`.
4. Entregar **5 modelos prontos Brasil-first**: (1) Rateio de despesas da casa, (2) Viagem em
   família, (3) Reforma ou obra (com margem de imprevistos `%`), (4) Festa ou evento (custo por
   convidado), (5) Comparador de compras / financiamento.
5. Suportar **modo "e se?" em memória** para o papel `VIEWER` (simula alterações localmente com o
   motor TS sem nunca gravar no servidor) e **variáveis conectadas somente-leitura** na entrega `15.3`
   (já previstas no modelo desde `15.1`): indicadores oficiais (`SELIC_TARGET`, `CDI`, `IPCA_12M` via
   `indicators`, com `SourceStamp` e `Disclaimer` CVM) e agregados somente-leitura de `ledger` e
   `planning` (totais do mês, saldo ativo, reserva e custo mensal essencial via interfaces mínimas
   Spring Modulith), com snapshot persistido para uso **100% offline**.
6. Aplicar o modelo freemium (ADR-0015): até **2 quadros ativos no plano `FREE`** (com fórmulas e
   os 5 modelos prontos liberados) e **quadros ativos ilimitados + variáveis conectadas no plano
   `FAMILY`**, permanecendo **tudo aberto enquanto a cobrança estiver desligada** (mesmo padrão de
   Metas em `planning`).
7. Integrar persistência (`V70__builder.sql`, `created_by ON DELETE SET NULL`, cascata em
   `FamilyPurgeJob`), auditoria de exclusão (`BOARD`), SSE ao vivo (`entity = 'builder'`, `NoYouth`),
   exportação LGPD (`FORMAT_VERSION` `16 → 17` com `construtor-quadros.csv` e chave `builderBoards` em
   `dados.json`), Política de Privacidade com `KEEPS_ACCEPTANCE`, ajuda/tour (`helpCoverage`) e
   orçamento de bundle lazy-only (`<= 200 KB` inicial / `<= 260 KB` lazy gzip).

**Não-objetivos**

- Grade estilo Excel `A1:Z99`, macros, scripts, formatação condicional complexa, mesclagem de células
  ou importação/exportação de `.xlsx`.
- Adotar HyperFormula ou qualquer biblioteca externa de planilha/avaliação de expressões.
- Transformar quadros ou linhas do Construtor em lançamentos financeiros, orçamentos ou metas
  automaticamente (a conexão de dados é estritamente **somente-leitura** na direção
  `indicators/ledger/planning → builder`).
- Acesso de `YOUTH` ao Construtor na v1 (fica fora na v1 por blindagem total de dados adultos; pode
  ser revisitado em v2 com escopo próprio se houver demanda).
- Edição colaborativa simultânea por CRDT/OT caractere a caractere (usa controle otimista `version`
  - sincronização ao vivo via SSE, igual aos demais módulos).
- Compartilhamento público de quadros por link fora da família ou biblioteca comunitária de modelos.
- Novas conquistas de gamificação na v1 do Construtor.

**Antiobjetivos (falha mesmo que funcione)**

- Usar `eval`, `new Function`, `ScriptEngine` ou qualquer execução dinâmica de código; ou usar
  `number` IEEE-754 (`double`/`float`) em aritmética financeira/percentual.
- Permitir ataque de negação de serviço via fórmula profunda, grafo cíclico, expoente gigante
  (`9^9^9`) ou quadro desproporcional.
- Expor qualquer dado do Construtor ao papel `YOUTH` (rota, menu, ajuda, API, SSE ou exportação).
- Acessar tabelas internas de `indicators`, `ledger` ou `planning` via SQL direto a partir de
  `builder`, ou criar ciclo no grafo do Spring Modulith / violar `web/eslint/boundaries.js`.
- Omitir `SourceStamp` ou `Disclaimer` CVM quando um quadro exibir ou conectar indicador oficial, ou
  usar linguagem de recomendação comercial/financeira nos modelos e mensagens.
- Quebrar o orçamento de bundle (`check:chunks` `<= 200 KB` inicial / `<= 260 KB` lazy gzip) ou
  reexportar `EChart.tsx` / `shared/api/builder.ts` em barrels do pacote inicial.
- Usar palavras vedadas por `LOSS` (`web/src/shared/help/testing/copyRules.ts`) em dicas, tour ou
  textos de ajuda.

## 3. Restrições

- **Papéis e proteção ao Jovem (US-10):** padrão `ventures` (blindagem total na v1). `OWNER` e
  `ADULT` têm controle completo; `VIEWER` tem leitura + simulações "e se?" locais em memória; `YOUTH`
  recebe `403` em toda a API, redirecionamento via `<NoYouthRoute>` nas rotas web, omissão em
  `MorePage` e `HowItWorksPage` (`hiddenForYouth: true`) e exclusão no SSE (`new NoYouth()`).
- **Módulo e plano (US-11 / S2 / ADR-0015):** `ModuleKey.BUILDER` começa desligado em famílias novas;
  ligar/desligar é restrito a `OWNER` e `ADULT`. Desligar oculta entradas e bloqueia rotas/endpoints
  sem apagar `builder_boards`. No plano `FREE` com cobrança ligada (`plans.legalSetEnabled()`), o
  limite é de **2 quadros ativos** (`archived_at IS NULL`) e variáveis conectadas ficam indisponíveis
  para criação/atualização (retornando `403` `builder.limit-reached` ou `plan.required`); com a
  cobrança desligada, tudo permanece aberto. Em downgrade de `FAMILY` para `FREE`, nada é apagado:
  quadros existentes continuam editáveis e bindings preservam o último snapshot em modo leitura.
- **Precisão numérica e determinismo (ADR-0006):** `BigDecimal` com `MathContext.DECIMAL128` e
  `RoundingMode.HALF_EVEN` no backend; aritmética decimal exata em `BigInt` (34 dígitos, `HALF_EVEN`)
  no frontend. Arredondamento final explícito conforme tipo (`MONEY`: 2 casas; `PERCENT`: 2 casas;
  `NUMBER`: até 4 casas sem zeros supérfluos). Serialização monetária/decimal em texto plano JSON
  (sem notação científica).
- **Conformidade CVM:** qualquer quadro que conecte indicadores oficiais (`SELIC_TARGET`, `CDI`,
  `IPCA_12M`) ou o modelo 5 (`comparador-compras-financiamento`) exibe `<Disclaimer>` educativo fixo
  e `<SourceStamp>` (quando há indicador oficial). Zero recomendação de banco, produto ou aplicação.
- **Cobertura e qualidade:** JaCoCo mínimo `0.80` no bundle e `0.90` em
  `br.com.liberdadefamilia.builder.domain*` (`api/build.gradle.kts`). `ApplicationModulesTest` passa
  sem ciclos. Suíte de paridade Java ↔ TS roda em `api` (JUnit) e `web` (Vitest) sobre a mesma
  fixture compartilhada.
- **Bundle inicial e carregamento sob demanda:** `web/scripts/check-chunks.mjs` mantém `<= 200 KB`
  inicial e `<= 260 KB` por chunk lazy (gzip). Apenas `web/src/features/builder/register.ts` (5
  linhas) entra em `routes.tsx`. Todo o restante de `src/features/builder/**`, `src/shared/api/builder.ts`
  e `src/shared/ui/EChart.tsx` permanece em `lazyOnlyFiles`.
- **Acessibilidade e idioma:** WCAG 2.2 AA nos temas claro e escuro (`axe-core`), alvos de toque
  `>= 44 px` (padrão do app `min-h-12` = `48 px`), foco visível, todo `<EChart>` com
  `aria-hidden="true"` acompanhado de `<table>` HTML equivalente com `<caption>` e `<th scope="col">`.
  PT-BR calmo e neutro em gênero na interface e documentação; inglês em código, SQL, endpoints,
  classes, enums e migrações.
- **LGPD e privacidade:** quadros pertencem à família, com `created_by` em `ON DELETE SET NULL` e
  `workspace_id` em `ON DELETE CASCADE` (cascata automática em `FamilyPurgeJob`). Nunca gravar
  títulos, fórmulas, nomes de variáveis ou valores numéricos em logs, métricas ou `metadata` de
  auditoria. Política de Privacidade atualizada nos dois trilhos com `LegalDocuments.KEEPS_ACCEPTANCE`.
- **Offline (ADR-0007):** abrir quadros em cache, editar/simular com o avaliador TS (inclusive com o
  último snapshot salvo de variáveis conectadas) funciona 100% offline. Salvar alterações no servidor
  exige conexão e mostra aviso calmo quando offline, sem descartar o que está sendo editado na tela.

## 4. Abordagens consideradas

### 4.1 Motor de fórmulas: motor próprio vs. HyperFormula

| Abordagem                                                              | Como funciona                                                                                                                                                              | Prós                                                                                                                                                                                                                                                                        | Contras                                                                                                                                                                                                                              | Decisão       |
| ---------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------- |
| **Motor próprio determinístico (AST + DAG + `BigDecimal` / `BigInt`)** | Lexer + parser recursive descent + DAG topológico em `builder/domain` (Java `BigDecimal DECIMAL128`) e espelho TS (`BigInt` 34 dígitos) testados por fixture compartilhada | Zero IEEE-754 float para dinheiro; zero `eval`; backend como fonte da verdade em Java sem processo Node; bundle minúsculo (~8 KB gzip lazy vs. >150 KB do HyperFormula); nomes legíveis nativos (`despesas.valor`) em vez de `A1:B9`; controle total sobre limites anti-DoS | Exige escrever parser, DAG e suíte de paridade (escopo pequeno e bem delimitado: 9 funções + operadores padrão)                                                                                                                      | **Escolhida** |
| **HyperFormula (GPLv3)**                                               | Biblioteca JS/TS de planilha estilo Excel rodando no navegador                                                                                                             | Muitas funções de planilha prontas                                                                                                                                                                                                                                          | Usa `number` IEEE-754 (viola ADR-0006 para dinheiro); exige coordenadas `A1:Z99` em vez de variáveis nomeadas; pesa muito no orçamento de chunks (`<= 260 KB` lazy); não roda nativamente na JVM para o backend ser fonte da verdade | Descartada    |
| **Cálculo só no servidor (sem motor TS)**                              | Cada alteração chama `POST /evaluate` na API                                                                                                                               | Uma única implementação em Java                                                                                                                                                                                                                                             | Quebra reatividade instantânea ao digitar, não funciona offline e não permite o modo "e se?" instantâneo para `VIEWER` sem rede                                                                                                      | Descartada    |

### 4.2 Armazenamento da definição do quadro: `jsonb` tipado vs. tabelas normalizadas por célula

| Abordagem                                                                                                                  | Como funciona                                                                                                                                                                                                                           | Prós                                                                                                                                                                                                                                                                   | Contras                                                                                                                                                                  | Decisão       |
| -------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------- |
| **Tabela `builder_boards` com `definition jsonb` versionado (`schema_version = 1`)**                                       | Uma linha por quadro com metadados relacionais (`workspace_id`, `title`, `template_slug`, `archived_at`, `version`, `created_by`) e estrutura interna (`variables`, `tables`, `summaries`, `chart`) validada em Java antes de persistir | Leitura e gravação atômica de todo o DAG em 1 query (essencial para consistência de fórmulas e controle otimista `version`); sem 6 JOINs complexos para montar um quadro; evolução limpa de `binding` da `15.1` para `15.3` sem migração extra; exportação JSON direta | Exige validação rigorosa de tamanho (`<= 256 KB`) e limites de estrutura no serviço Java (coberta por testes unitários e de integração)                                  | **Escolhida** |
| **Tabelas separadas (`board_variables`, `board_tables`, `board_columns`, `board_rows`, `board_cells`, `board_summaries`)** | Normalização relacional completa até o nível de célula                                                                                                                                                                                  | Permite queries SQL por célula isolada (caso de uso que não existe no produto)                                                                                                                                                                                         | 6 tabelas e 6+ queries por abertura/salvamento; dificulta duplicação, snapshots e detecção de ciclos atômica; nenhuma outra feature consulta células individuais via SQL | Descartada    |

## 5. Desenho decidido

### 5.1 Módulo, plano e papéis (US-10, US-11 / S2, ADR-0015)

- **Chave:** `ModuleKey.BUILDER` em [`ModuleKey.java`](../../../api/src/main/java/br/com/liberdadefamilia/workspace/ModuleKey.java), wire `"builder"`. Atualizar `@Schema(allowableValues = ...)` em [`ModuleController.java`](../../../api/src/main/java/br/com/liberdadefamilia/workspace/internal/ModuleController.java) para incluir `"builder"`.
- **Padrão:** desligado em famílias novas (ausência de linha em `workspace_modules`).
- **Ativação:** `OWNER` e `ADULT` ligam/desligam em `/mais/modulos`. Desligar oculta o menu, bloqueia `/mais/construtor/*` via `<ModuleRoute module="builder">` e faz endpoints responderem `403` (`module.disabled`) via `@RequiresModule(ModuleKey.BUILDER)`, preservando `builder_boards`.
- **Planos (ADR-0015):**
  - Verificação no serviço via `Plans` (`plans.legalSetEnabled() && plans.current(workspaceId).key() == PlanKey.FREE`), igual a [`GoalService.java`](../../../api/src/main/java/br/com/liberdadefamilia/planning/internal/GoalService.java):
    - **Plano `FREE` (cobrança ligada):** até **2 quadros ativos** (`archived_at IS NULL`; arquivados não contam). Criar, duplicar ou desarquivar o 3º quadro ativo retorna `403` `builder.limit-reached`. Variáveis conectadas (`binding != null`) não podem ser adicionadas nem atualizadas (`403` `plan.required`).
    - **Plano `FAMILY` (ou cobrança desligada):** quadros ativos sem limite de plano (teto técnico anti-abuso de `50` quadros totais por família) + variáveis conectadas somente-leitura liberadas.
    - **Downgrade (`FAMILY` → `FREE`):** nunca apaga quadros nem dados; quadros existentes continuam legíveis e editáveis; bindings existentes ficam em modo leitura mantendo o último snapshot (podem ser convertidos em entrada manual a qualquer momento).
- **Matriz de permissões (padrão `ventures`):**

| Ação / endpoint                                                      | `OWNER` | `ADULT` |  `YOUTH`  |                          `VIEWER`                          |
| -------------------------------------------------------------------- | :-----: | :-----: | :-------: | :--------------------------------------------------------: |
| Listar quadros e abrir quadro (`GET`)                                |    ✓    |    ✓    | — (`403`) |                             ✓                              |
| Listar os 5 modelos prontos (`GET /templates`)                       |    ✓    |    ✓    | — (`403`) |                             ✓                              |
| Testar alterações "e se?" em memória (UI local, sem salvar)          |    ✓    |    ✓    |     —     |                             ✓                              |
| Criar, editar, duplicar, arquivar, desarquivar e excluir quadros     |    ✓    |    ✓    | — (`403`) |                         — (`403`)                          |
| Avaliar rascunho no servidor (`POST /evaluate`)                      |    ✓    |    ✓    | — (`403`) |                             ✓                              |
| Listar catálogo de fontes conectáveis e atualizar snapshots (`15.3`) |    ✓    |    ✓    | — (`403`) | Somente leitura de catálogo (`refresh` só `OWNER`/`ADULT`) |
| Ligar/desligar módulo `builder`                                      |    ✓    |    ✓    | — (`403`) |                         — (`403`)                          |

### 5.2 Arquitetura, Spring Modulith e fronteiras no frontend

**Backend (novo módulo `br.com.liberdadefamilia.builder`)**

- Na entrega **15.1**, `builder` declara apenas as dependências estritamente necessárias:
  ```java
  @ApplicationModule(allowedDependencies = {"workspace", "billing", "shared"})
  package br.com.liberdadefamilia.builder;
  ```
- Na entrega **15.3** (variáveis conectadas somente-leitura), `builder` amplia `allowedDependencies` para:
  ```java
  @ApplicationModule(allowedDependencies = {"workspace", "billing", "indicators", "ledger", "planning", "shared"})
  package br.com.liberdadefamilia.builder;
  ```

```mermaid
flowchart LR
    privacy["privacy"] --> builder["builder"]
    live["live"] --> builder
    audit["audit"] --> builder
    builder --> workspace["workspace"]
    builder --> billing["billing"]
    builder --> shared["shared"]
    builder -. "15.3" .-> indicators["indicators"]
    builder -. "15.3" .-> ledger["ledger"]
    builder -. "15.3" .-> planning["planning"]
```

- **Zero ciclos:** nenhum módulo em `allowedDependencies` (`workspace`, `billing`, `indicators`,
  `ledger`, `planning`, `shared`) depende de `builder`, `privacy`, `live` ou `audit`.
- **Dependências cruzadas a atualizar na `15.1`:**
  - `privacy/package-info.java`: adicionar `"builder"` em `allowedDependencies`.
  - `live/package-info.java`: adicionar `"builder"` em `allowedDependencies`.
  - `audit/package-info.java`: adicionar `"builder"` em `allowedDependencies`.
- **Contratos públicos mínimos consumidos na `15.3`:**
  - **`indicators` (reuso direto, sem alteração):** [`IndicatorRates`](../../../api/src/main/java/br/com/liberdadefamilia/indicators/IndicatorRates.java) (`latest("SELIC_TARGET")`, `latest("CDI")`) e [`InflationReference`](../../../api/src/main/java/br/com/liberdadefamilia/indicators/InflationReference.java) (`latestIpca12m()`).
  - **`planning` (reuso direto, sem alteração):** [`ReserveSnapshotProvider`](../../../api/src/main/java/br/com/liberdadefamilia/planning/ReserveSnapshotProvider.java) (`snapshot(member)` → saldo da reserva, custo mensal essencial, `costSource`, `targetMonths`, moeda).
  - **`ledger` (extensão mínima de [`LedgerFigures`](../../../api/src/main/java/br/com/liberdadefamilia/ledger/LedgerFigures.java)):** `LedgerFigures` já expõe `activeBalanceOn(ws, day)` e `confirmedExpenseByMonth(ws, from, to, false)`. Na `15.3`, adicionar apenas `BigDecimal confirmedIncomeTotal(UUID workspaceId, LocalDate from, LocalDate to)` em `LedgerFigures` e implementá-lo em `JdbcLedgerFigures` (mesmo padrão de `confirmedExpenseByCategory`, filtrando `kind = 'INCOME'`, `status = 'CONFIRMED'`, `deleted_at IS NULL`, sem nunca acessar tabelas do `ledger` dentro de `builder`).
- **Eventos públicos publicados por `builder` (raiz `br.com.liberdadefamilia.builder`):**
  - `BuilderBoardChanged(UUID workspaceId, UUID boardId)` — publicado em criação, edição, duplicação, arquivamento, desarquivamento e atualização de snapshots; consumido por `live` (`NoYouth`).
  - `BuilderBoardDeleted(UUID workspaceId, UUID boardId, UUID actorUserId)` — publicado na exclusão definitiva; consumido por `live` (`NoYouth`) e `audit` (`action = "builder.board_deleted"`, `target_type = "BOARD"`, `metadata = Map.of()`).
- **Interface de exportação pública (`br.com.liberdadefamilia.builder`):**
  - `BuilderExport` com `List<ExportedBoard> boards(UUID workspaceId)` e
    `List<ExportedBoard> boardsCreatedBy(UUID workspaceId, UUID membershipId)` (ignora se `builder`
    está ligado, seguindo `VenturesExport` e `LearnExport`).
- **Organização interna de `builder`:**
  - `builder/domain` (100% puro, zero Spring/JDBC, JaCoCo ≥ 90%): `FormulaLexer`, `FormulaParser`,
    `FormulaAst`, `FormulaNode`, `FormulaEngine`, `BoardEvaluator`, `DependencyGraph`, `BoardLimits`,
    `BoardDefinition`, `BoardTemplates` (os 5 modelos prontos), `DecimalMath` (potência segura e
    arredondamento `DECIMAL128` / `HALF_EVEN`), `FormulaValue`, `FormulaError`.
  - `builder/internal`: `BuilderController`, `BuilderBoardRepository`, `BuilderBoardService`,
    `BuilderBindingResolver` (stub vazio/rejeitado na `15.1`, completo na `15.3`), `BuilderJdbcExport`,
    `BuilderOpenApiConfig`, `BuilderViews`, exceções (`BuilderNotFoundException`,
    `BuilderRejectedException`, `BuilderLimitReachedException`, `BuilderConflictException`).

**Frontend (`web/src/features/builder`)**

- Adicionar `'builder'` em `OPTIONAL` em [`web/eslint/boundaries.js`](../../../web/eslint/boundaries.js) e atualizar `web/eslint/boundaries.test.js`. `features/builder` só importa `@/shared` e a si mesmo.
- Cliente HTTP lazy em `web/src/shared/api/builder.ts` (fora do barrel `shared/api/index.ts`, igual a `shared/api/learn.ts`).
- Registro mínimo em `web/src/features/builder/register.ts` (5 linhas: `registerModule({ key: 'builder', available: true })`), importado em [`web/src/app/routes.tsx`](../../../web/src/app/routes.tsx).
- `OPTIONAL_MODULES` em [`web/src/features/modules/moduleCatalog.ts`](../../../web/src/features/modules/moduleCatalog.ts) adiciona `'builder'` após `'learn'`.
- `MorePage.tsx` mostra `/mais/construtor` apenas quando `builderOn && !youth`.
- `routes.tsx` monta `/mais/construtor/*` dentro de `<ModuleRoute module="builder">` + `<NoYouthRoute>` (idêntico a `/mais/projetos/*`).
- `EChart`: reutiliza diretamente [`web/src/shared/ui/EChart.tsx`](../../../web/src/shared/ui/EChart.tsx) (já extraído fora do barrel e em `lazyOnlyFiles`) na entrega `15.3`.
- `web/scripts/check-chunks.mjs`: inclui `builderFiles` (todas as telas, motor TS `engine/**`, modelos, componentes, mensagens) e `'src/shared/api/builder.ts'` em `lazyOnlyFiles`.

### 5.3 Motor de fórmulas determinístico (Java + TS espelhado)

#### 5.3.1 Modelo estrutural do quadro (`BoardDefinition`)

Todo quadro salvo possui estrutura tipada e versionada (`schemaVersion = 1`):

```json
{
  "schemaVersion": 1,
  "variables": [
    {
      "slug": "pessoas",
      "label": "Pessoas na casa",
      "type": "NUMBER",
      "mode": "MANUAL",
      "value": "2",
      "formula": null,
      "binding": null
    }
  ],
  "tables": [
    {
      "slug": "despesas",
      "title": "Despesas da casa",
      "columns": [
        {
          "slug": "item",
          "label": "Item",
          "type": "TEXT",
          "formula": null,
          "format": null
        },
        {
          "slug": "valor",
          "label": "Valor",
          "type": "MONEY",
          "formula": null,
          "format": null
        },
        {
          "slug": "por_pessoa",
          "label": "Por pessoa",
          "type": "FORMULA",
          "formula": "SE(pessoas > 0; ARRED(valor / pessoas; 2); 0)",
          "format": "MONEY"
        }
      ],
      "rows": [
        { "id": "r1", "cells": { "item": "Aluguel", "valor": "2200.00" } }
      ]
    }
  ],
  "summaries": [
    {
      "slug": "total_casa",
      "label": "Total da casa",
      "formula": "SOMA(despesas.valor)",
      "format": "MONEY"
    }
  ],
  "chart": {
    "type": "BAR",
    "title": "Despesas por item",
    "tableSlug": "despesas",
    "labelColumnSlug": "item",
    "valueColumnSlug": "valor"
  }
}
```

- **Slugs de identificadores (`slug`):** `^[a-z][a-z0-9_]{0,49}$` (minúsculas, números e `_`, começando por letra, até 50 caracteres). Proíbe palavras reservadas da gramática (`e`, `ou`, `nao`, `and`, `or`, `not`, `verdadeiro`, `falso`, `true`, `false`) e nomes das funções nativas PT-BR/EN (`soma`, `sum`, `media`, `average`, `avg`, `min`, `max`, `contar`, `count`, `se`, `if`, `arred`, `round`, `abs`, `seerro`, `iferror`) para evitar sombreamento ambíguo.
- **Unicidade:**
  - `variables.slug` e `summaries.slug` compartilham o namespace global do quadro (não podem colidir entre si nem com `tables.slug`).
  - `columns.slug` são únicos dentro de cada tabela.
  - `rows.id` são únicos dentro de cada tabela (`^[a-zA-Z0-9_-]{1,36}$`).
- **Tipos de entrada:** `MONEY` (decimal escala 2 na exibição, aceita até 4 casas na entrada), `PERCENT` (valor em pontos percentuais, ex.: `"15.00"` representa `15%`, escala 2 na exibição), `NUMBER` (decimal livre, até 4 casas na exibição), `TEXT` (até 120 caracteres), `FORMULA` (somente em colunas, com `format` ∈ `{MONEY, PERCENT, NUMBER, TEXT}`).
- **Variável conectada (`binding`, prevista desde `15.1` e ativada na `15.3`):**
  ```json
  {
    "source": "INDICATOR_SELIC_TARGET",
    "fallbackValue": "11.25",
    "snapshot": {
      "value": "11.25",
      "referenceDate": "2026-12-23",
      "sourceName": "Banco Central do Brasil",
      "sourceUrl": "https://www.bcb.gov.br/",
      "updatedAt": "2026-12-26T22:30:00Z",
      "stale": false,
      "unavailable": false
    }
  }
  ```
  - Em `mode = "MANUAL"`, `binding` é `null` e `value` é usado diretamente.
  - Em `mode = "FORMULA"`, `binding` é `null` e `formula` é avaliada no DAG.
  - Em `mode = "CONNECTED"` (ativado na `15.3`, rejeitado com `422 builder.binding-not-supported` na `15.1` apenas até `15.3` entrar, ou aceito como estrutura de contrato já no schema): o valor efetivo é `binding.snapshot.value` (ou `binding.fallbackValue` se `snapshot == null`, ou erro `DISCONNECTED_BINDING` se ambos nulos).

#### 5.3.2 Gramática formal, operadores e funções

- **Separador de argumentos canônico:** `;` (ponto e vírgula), padrão PT-BR de planilhas. Elimina qualquer ambiguidade com vírgula decimal.
- **Literais:**
  - Números decimais: `[0-9]+([.,][0-9]+)?` (o lexer normaliza `,` para `.` no token numérico; separador de milhar nunca é permitido dentro de fórmula).
  - Textos: `"..."` com escape `\"` e `\\` (máx. 120 chars).
  - Booleanos: `VERDADEIRO` / `TRUE`, `FALSO` / `FALSE` (case-insensitive).
  - Identificadores: `slug` (variável, resumo ou coluna da própria linha) ou `tabela.coluna` (referência a coluna de tabela, válida como argumento das funções agregadoras `SOMA`, `MEDIA`, `MIN`, `MAX`, `CONTAR`).
- **Precedência de operadores (da menor para a maior):**
  1. `OU` / `OR` (associativo à esquerda, short-circuit)
  2. `E` / `AND` (associativo à esquerda, short-circuit)
  3. Negação lógica unária: `NAO` / `NOT` (associativo à direita — abaixo de comparação para que `NAO pessoas > 0` seja `NAO (pessoas > 0)` e `NAO a E b` seja `(NAO a) E b`)
  4. Comparação: `=`, `!=`, `<>`, `<`, `<=`, `>`, `>=` (não associativo; números comparam por valor decimal `compareTo`, textos por igualdade exata em `=`/`!=`, booleanos em `=`/`!=`; tipos incompatíveis retornam `TYPE_ERROR`)
  5. Aditivos: `+`, `-` (esquerda)
  6. Multiplicativos: `*`, `/` (esquerda; divisão por zero retorna `DIV_ZERO`)
  7. Unários aritméticos: `+`, `-` (associativo à direita — abaixo de `^`, logo `-2 ^ 2 = -(2 ^ 2) = -4`)
  8. Potência: `^` (associativo à direita; o lado direito aceita `unary` — `power := primary ('^' unary)?` — para que tanto `-2 ^ 2 = -4` quanto `2 ^ -3 = 0.125` e `(1 + 0.015) ^ -24` funcionem com e sem parênteses no expoente)
  9. Primários: literal, referência, chamada `FUNC(arg1; arg2; ...)`, agrupamento `(expr)`
- **Células vazias / ausentes (`EmptyValue`):**
  - Célula vazia ou omitida em coluna `MONEY`, `PERCENT` ou `NUMBER` produz `EmptyValue` (exibida como vazia na tabela e **ignorada** por `SOMA`, `MEDIA`, `MIN`, `MAX` e `CONTAR`).
  - Quando referenciada diretamente em operadores aritméticos/comparação (`+`, `-`, `*`, `/`, `^`, `<`, `<=`, `>`, `>=`, `=`, `!=`) ou funções escalares numéricas (`ARRED`, `ABS`), `EmptyValue` equivale a `0` — garantindo que fórmulas como `material + mao_de_obra` no modelo `reforma-ou-obra` funcionem mesmo quando uma das colunas da linha ficar em branco.
  - Célula vazia ou omitida em coluna `TEXT` equivale a `""`.
- **Catálogo de funções (case-insensitive):**

| PT-BR    | Alias EN         | Aridade | Comportamento exato                                                                                                                                                                                                                           |
| -------- | ---------------- | ------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `SOMA`   | `SUM`            | `1..N`  | Aceita números e/ou `tabela.coluna`. Ignora células vazias/texto em colunas; lista vazia → `0`. Propaga erro de célula na coluna                                                                                                              |
| `MEDIA`  | `AVERAGE`, `AVG` | `1..N`  | Média aritmética (`soma / contagem`) em `DECIMAL128`. Se contagem `== 0` → `DIV_ZERO`                                                                                                                                                         |
| `MIN`    | `MIN`            | `1..N`  | Menor número entre argumentos/colunas; lista vazia → `0`                                                                                                                                                                                      |
| `MAX`    | `MAX`            | `1..N`  | Maior número entre argumentos/colunas; lista vazia → `0`                                                                                                                                                                                      |
| `CONTAR` | `COUNT`          | `1..N`  | Quantidade de valores numéricos não vazios (`BigDecimal` inteiro)                                                                                                                                                                             |
| `SE`     | `IF`             | `3`     | `SE(condicao; se_verdadeiro; se_falso)`. Avalia **apenas** o ramo escolhido (lazy/short-circuit). `condicao` deve ser booleana (`TYPE_ERROR` caso contrário)                                                                                  |
| `ARRED`  | `ROUND`          | `2`     | `ARRED(valor; casas)`. `casas` deve ser inteiro em `[0, 6]` (`DOMAIN_ERROR` fora da faixa). Arredonda com `RoundingMode.HALF_EVEN`                                                                                                            |
| `ABS`    | `ABS`            | `1`     | Valor absoluto `valor.abs()`                                                                                                                                                                                                                  |
| `SEERRO` | `IFERROR`        | `2`     | `SEERRO(expr; alternativa)`. Se `expr` produzir erro recuperável (`DIV_ZERO`, `DOMAIN_ERROR`, `TYPE_ERROR`, `OVERFLOW`, `UNKNOWN_REF`, `DISCONNECTED_BINDING`), avalia e retorna `alternativa`. **Nunca** engole `CYCLE` nem `LIMIT_EXCEEDED` |
| `E`      | `AND`            | `2..N`  | Também utilizável em forma funcional `E(a; b; ...)`, com short-circuit                                                                                                                                                                        |
| `OU`     | `OR`             | `2..N`  | Também utilizável em forma funcional `OU(a; b; ...)`, com short-circuit                                                                                                                                                                       |
| `NAO`    | `NOT`            | `1`     | Também utilizável em forma funcional `NAO(a)`                                                                                                                                                                                                 |

- **Semântica determinística de potência (`^`):**
  - Se o expoente for inteiro (`stripTrailingZeros().scale() <= 0`):
    - Se `|exp| > 600` → `OVERFLOW`.
    - Se `base == 0` e `exp <= 0` → `DOMAIN_ERROR` (`0^0` e `0^(-n)` são erro de domínio explícito).
    - Exponenciação binária determinística em `DECIMAL128` (34 dígitos, `HALF_EVEN`); para `exp < 0`, calcula `1 / base^|exp|` em `DECIMAL128`.
  - Se o expoente for fracionário:
    - Se `base < 0` ou (`base == 0` e `exp <= 0`) → `DOMAIN_ERROR`.
    - Se `base == 0` e `exp > 0` → `0`.
    - Se `|exp| > 100` → `OVERFLOW`.
    - Calcula `exp(exp * ln(base))` usando algoritmo determinístico fixo em 38 dígitos (`HALF_EVEN`) idêntico em Java (`DecimalMath.java`) e TypeScript (`decimal.ts`): constante fixa `LN2` com 40 dígitos, redução exata `x = m * 2^k` com `m ∈ [0.75, 1.5]` via multiplicação/divisão por `2`, série `atanh` (`2 * sum(t^(2i+1)/(2i+1))` até `|termo| < 10^-38`), redução `y = k * LN2 + r` com `|r| <= LN2 / 2` e série de Taylor `sum(r^i / i!)` até `|termo| < 10^-38`, arredondando ao final para `DECIMAL128` (34 dígitos, `HALF_EVEN`).
  - Se o resultado exceder magnitude `10^24` em qualquer operação (`+`, `-`, `*`, `/`, `^`) → `OVERFLOW` (proteção contra strings gigantes e DoS de memória).

#### 5.3.3 Grafo DAG, detecção de ciclos e limites anti-DoS

- **Nós do DAG:**
  - `var:<slug>` — cada variável do quadro (depende de variáveis/resumos/colunas `tabela.coluna` referenciados se `mode = FORMULA`).
  - `col:<tableSlug>.<colSlug>` — cada coluna-fórmula de tabela (depende de colunas da mesma tabela, variáveis/resumos referenciados e quaisquer `tabela.coluna` usados em funções agregadoras, inclusive na mesma tabela desde que em outra coluna; autorreferência gera `CYCLE`).
  - `sum:<slug>` — cada bloco de resumo (depende de variáveis, outros resumos e colunas `tabela.coluna` referenciados).
- **Ordenação topológica (Kahn):**
  - Constrói o grafo de dependências a partir da AST já parseada.
  - Se o número de nós visitados for menor que o total, todos os nós restantes pertencem a (ou dependem de) um ciclo: marca-os com erro `CYCLE` e inclui `cycleNodes` no resultado, avaliando normalmente os nós independentes fora do ciclo!
- **Tabela de limites anti-DoS (idêntica em Java e TS):**

| Limite                                    | Constante                  |             Valor | Erro                          |
| ----------------------------------------- | -------------------------- | ----------------: | ----------------------------- |
| Tamanho máximo do JSON `definition`       | `MAX_DEFINITION_BYTES`     | `262144` (256 KB) | `422 builder.invalid`         |
| Comprimento máximo de uma fórmula         | `MAX_FORMULA_LENGTH`       |       `500` chars | `LIMIT_EXCEEDED`              |
| Profundidade máxima da AST                | `MAX_AST_DEPTH`            |       `20` níveis | `LIMIT_EXCEEDED`              |
| Nós máximos por AST                       | `MAX_AST_NODES`            |         `128` nós | `LIMIT_EXCEEDED`              |
| Variáveis por quadro                      | `MAX_VARIABLES`            |              `50` | `422 builder.invalid`         |
| Tabelas por quadro                        | `MAX_TABLES`               |               `5` | `422 builder.invalid`         |
| Colunas por tabela                        | `MAX_COLUMNS_PER_TABLE`    |              `12` | `422 builder.invalid`         |
| Linhas por tabela                         | `MAX_ROWS_PER_TABLE`       |             `100` | `422 builder.invalid`         |
| Resumos por quadro                        | `MAX_SUMMARIES`            |              `12` | `422 builder.invalid`         |
| Operações por avaliação completa          | `MAX_EVAL_OPS`             |           `50000` | `LIMIT_EXCEEDED`              |
| Orçamento de tempo no backend             | `MAX_EVAL_MS`              |          `200 ms` | `LIMIT_EXCEEDED`              |
| Quadros totais por família (teto técnico) | `MAX_BOARDS_PER_WORKSPACE` |              `50` | `422 builder.too-many-boards` |

- **Suíte compartilhada de paridade Java ↔ TS:**
  - Arquivo canônico em `docs/fixtures/builder-parity.json` (versionado no repositório, lido tanto pelo teste JUnit `BuilderParityTest.java` quanto pelo teste Vitest `parity.test.ts`).
  - Contém `>= 40` casos cobrindo: todas as 9 funções + operadores lógicos/relacionais + aliases EN, `HALF_EVEN` (2,5 → 2 e 3,5 → 4), divisão de centavos, potência inteira positiva/negativa (`(1 + 0.015)^(-24)`), potência fracionária (`(1 + 0.12)^(1/12) - 1`), short-circuit de `SE`/`E`/`OU`, `SEERRO` capturando `DIV_ZERO` e **não** capturando `CYCLE`, ciclos diretos e indiretos (`A → B → A`), agregação `tabela.coluna` com células vazias, erro em célula propagado para resumo, todos os códigos de erro (`SYNTAX_ERROR`, `UNKNOWN_REF`, `CYCLE`, `DIV_ZERO`, `TYPE_ERROR`, `DOMAIN_ERROR`, `OVERFLOW`, `LIMIT_EXCEEDED`) e os 5 modelos prontos avaliados integralmente.
  - Critério de paridade: para todo caso da fixture, `raw` (texto decimal plain de precisão `DECIMAL128`, sem notação científica), `formatted` (arredondado para a escala do tipo: `MONEY`/`PERCENT` com 2 casas `HALF_EVEN`, `NUMBER` até 4 casas sem zeros supérfluos, `TEXT` bruto, `BOOL` `"true"`/`"false"`), `error.code` e `cycleNodes` devem ser **exatamente iguais** entre Java e TypeScript.

### 5.4 Os 5 modelos prontos Brasil-first

Catálogo estático em `BoardTemplates.java` (fonte única da verdade entregue via `GET /v1/workspaces/{ws}/builder/templates` e mantida em cache pelo React Query persistido para prévia offline, sem duplicação de definições no frontend — mesmo padrão de `ventures/templates`). Todos os valores iniciais são claramente marcados como exemplos editáveis.

| #   | `slug`                             | Nome PT-BR                                | Variáveis                                                                   | Tabela(s) e colunas-fórmula                                                                                                                                                                                      | Blocos de resumo                                                                                                  | Gráfico padrão                                 |
| --- | ---------------------------------- | ----------------------------------------- | --------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------- | ---------------------------------------------- |
| 1   | `rateio-despesas-casa`             | **Rateio de despesas da casa**            | `pessoas` (`2`), `renda_pessoa_1` (`4500.00`), `renda_pessoa_2` (`3000.00`) | `despesas`: `item` (`TEXT`), `valor` (`MONEY`), `parte_igual` (`SE(pessoas > 0; ARRED(valor / pessoas; 2); 0)`), `parte_p1` (`SE(renda_total > 0; ARRED(valor * (renda_pessoa_1 / renda_total); 2); 0)`)         | `total_casa`, `por_pessoa_igual`, `renda_total`, `peso_p1_pct`                                                    | `BAR` (`despesas`: `item` × `valor`)           |
| 2   | `viagem-em-familia`                | **Viagem em família**                     | `viajantes` (`4`), `diarias` (`5`), `reserva_extra_pct` (`10.00`)           | `custos`: `categoria` (`TEXT`), `quantidade` (`NUMBER`), `valor_unitario` (`MONEY`), `subtotal` (`ARRED(quantidade * valor_unitario; 2)`)                                                                        | `subtotal_viagem`, `margem_extra`, `total_viagem`, `custo_por_pessoa`, `custo_por_dia`                            | `BAR` (`custos`: `categoria` × `subtotal`)     |
| 3   | `reforma-ou-obra`                  | **Reforma ou obra**                       | `margem_imprevistos_pct` (`15.00`), `orcamento_maximo` (`20000.00`)         | `etapas`: `descricao` (`TEXT`), `material` (`MONEY`), `mao_de_obra` (`MONEY`), `subtotal` (`material + mao_de_obra`)                                                                                             | `total_materiais`, `total_mao_de_obra`, `subtotal_obra`, `imprevistos`, `total_com_margem`, `diferenca_orcamento` | `BAR` (`etapas`: `descricao` × `subtotal`)     |
| 4   | `festa-ou-evento`                  | **Festa ou evento**                       | `convidados` (`40`), `taxa_servico_pct` (`10.00`)                           | `itens`: `item` (`TEXT`), `quantidade` (`NUMBER`), `valor_unitario` (`MONEY`), `subtotal` (`ARRED(quantidade * valor_unitario; 2)`)                                                                              | `subtotal_evento`, `taxa_servico`, `total_evento`, `custo_por_convidado`                                          | `BAR` (`itens`: `item` × `subtotal`)           |
| 5   | `comparador-compras-financiamento` | **Comparador de compras / financiamento** | `entrada` (`5000.00`), `taxa_mensal_pct` (`1.50`), `parcelas` (`24`)        | `opcoes`: `opcao` (`TEXT`), `preco_base` (`MONEY`), `desconto_avista_pct` (`PERCENT`), `valor_avista`, `valor_financiado`, `parcela_estimada` (Price com `^ (-parcelas)`), `total_financiado`, `diferenca_juros` | `menor_avista`, `menor_total_prazo`, `maior_diferenca`                                                            | `BAR` (`opcoes`: `opcao` × `total_financiado`) |

- **Conformidade CVM no modelo 5:** nenhum nome de banco, loja ou produto; opções de exemplo neutras ("Opção A", "Opção B"); nota educativa fixa explicando que a simulação usa taxa constante e não inclui IOF, seguros ou tarifas (CET real).

### 5.5 Modelo de dados (`V70__builder.sql`)

A última migração na `main` é `V60__learn.sql`. O Plano 15 cria uma única migração sequencial `V70__builder.sql` (sem precisar de nova migração na `15.3`, porque `definition jsonb` já comporta `binding` desde a `15.1`):

```sql
-- Construtor (Plano 15, RF-03): módulo opcional e quadros reativos da família.

CREATE TABLE builder_boards (
    id             uuid        PRIMARY KEY DEFAULT uuidv7(),
    workspace_id   uuid        NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    title          text        NOT NULL CHECK (char_length(btrim(title)) BETWEEN 1 AND 80),
    description    text        NULL     CHECK (description IS NULL OR char_length(btrim(description)) <= 240),
    template_slug  text        NULL     CHECK (template_slug IS NULL OR template_slug ~ '^[a-z0-9-]{1,64}$'),
    schema_version int         NOT NULL DEFAULT 1 CHECK (schema_version = 1),
    definition     jsonb       NOT NULL,
    archived_at    timestamptz NULL,
    version        int         NOT NULL DEFAULT 1 CHECK (version >= 1),
    created_by     uuid        NULL,
    created_at     timestamptz NOT NULL DEFAULT now(),
    updated_at     timestamptz NOT NULL DEFAULT now(),
    UNIQUE (workspace_id, id),
    FOREIGN KEY (workspace_id, created_by)
        REFERENCES memberships (workspace_id, id) ON DELETE SET NULL (created_by)
);

-- Lista de quadros ativos e arquivados da família, mais recentes primeiro.
CREATE INDEX builder_boards_by_workspace
    ON builder_boards (workspace_id, archived_at, updated_at DESC, id);

-- Permite ligar e desligar o módulo builder.
ALTER TABLE workspace_modules DROP CONSTRAINT workspace_modules_module_key_check;
ALTER TABLE workspace_modules ADD CONSTRAINT workspace_modules_module_key_check
    CHECK (module_key IN ('planning', 'indicators', 'gamification', 'ventures', 'markets', 'learn', 'builder'));

-- Permite auditar a exclusão definitiva de quadros (espelhando VENTURE).
ALTER TABLE audit_events DROP CONSTRAINT audit_events_target_type_check;
ALTER TABLE audit_events ADD CONSTRAINT audit_events_target_type_check
    CHECK (target_type IN ('USER', 'MEMBERSHIP', 'INVITATION', 'WORKSPACE', 'MODULE', 'CONSENT', 'ORDER', 'PLAN',
                           'RECURRING_RULE', 'GOAL', 'ACCOUNT', 'VENTURE', 'MARKET', 'RECEIPT', 'PRODUCT', 'BOARD'));
```

- **Saída de membro:** `ON DELETE SET NULL (created_by)` preserva os quadros coletivos da família quando quem criou sai da família ou exclui a própria conta (mesmo padrão de `V43__created_by_fk.sql`).
- **Exclusão da família (`FamilyPurgeJob`):** `workspace_id REFERENCES workspaces (id) ON DELETE CASCADE` garante remoção total automática quando `FamilyPurgeJob` apaga o workspace após o prazo de 30 dias.
- **Auditoria:** apenas `BuilderBoardDeleted` gera registro em `audit_events` (`action = "builder.board_deleted"`, `target_type = "BOARD"`, `target_id = boardId`, `metadata = Map.of()` — zero título, fórmula ou valor). Edições do dia a dia não entram em `audit_events`, evitando poluir os 100 itens recentes de `/mais/privacidade/atividade`.

### 5.6 Contratos de API (`/v1/workspaces/{ws}/builder/*`)

Todos os endpoints exigem `@RequiresModule(ModuleKey.BUILDER)` e bloqueiam `YOUTH` (`403`).

| Método e rota                                                            | Papéis                     | Plano                                            | Comportamento                                                                                                                                                                                                                                                 |
| ------------------------------------------------------------------------ | -------------------------- | ------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `GET /v1/workspaces/{ws}/builder/boards`                                 | `OWNER`, `ADULT`, `VIEWER` | Grátis                                           | Lista quadros da família (ativos primeiro, depois arquivados) + `activeCount`, `freeLimit` (`2`), `limitReached`, `connectedVariablesAvailable`. Não traz `rows` completas na listagem, apenas metadados e valores dos resumos principais (ou contagem)       |
| `GET /v1/workspaces/{ws}/builder/templates`                              | `OWNER`, `ADULT`, `VIEWER` | Grátis                                           | Lista os 5 modelos prontos com descrição, resumo de estrutura e definição completa avaliada                                                                                                                                                                   |
| `POST /v1/workspaces/{ws}/builder/boards`                                | `OWNER`, `ADULT`           | Grátis até 2 ativos; Família ilimitado           | HTTP `201`. Cria quadro vazio, com `definition` fornecida ou a partir de `templateSlug` (`fromTemplate`). Checa trava sob `pg_advisory_xact_lock("builder:" + ws)`. Retorna `BoardDetailView` com `definition` + `evaluated`                                  |
| `GET /v1/workspaces/{ws}/builder/boards/{id}`                            | `OWNER`, `ADULT`, `VIEWER` | Grátis                                           | Retorna `BoardDetailView` (metadados + `definition` + `evaluated` calculado no servidor em `BigDecimal`)                                                                                                                                                      |
| `PUT /v1/workspaces/{ws}/builder/boards/{id}`                            | `OWNER`, `ADULT`           | Grátis (bindings exigem Família)                 | Atualiza `title`, `description` e `definition` com controle otimista (`version` obrigatório; divergência → `409 builder.version-conflict`). Valida estrutura, limites anti-DoS e bindings. Retorna `BoardDetailView` recalculado                              |
| `POST /v1/workspaces/{ws}/builder/boards/{id}/duplicate`                 | `OWNER`, `ADULT`           | Checa limite de 2 ativos no `FREE`               | HTTP `201`. Clona o quadro com título `"<título> (cópia)"` (truncado em 80 chars). Se plano `FREE` e o original tinha bindings, converte os bindings da cópia para valores manuais usando o último snapshot (ou exige `FAMILY` se solicitado manter bindings) |
| `POST /v1/workspaces/{ws}/builder/boards/{id}/archive`                   | `OWNER`, `ADULT`           | Grátis                                           | Define `archived_at = now()` (idempotente). Libera vaga na cota de 2 quadros ativos do `FREE`                                                                                                                                                                 |
| `POST /v1/workspaces/{ws}/builder/boards/{id}/unarchive`                 | `OWNER`, `ADULT`           | Checa limite de 2 ativos no `FREE`               | Limpa `archived_at` (idempotente; checa `limitReached` sob lock)                                                                                                                                                                                              |
| `DELETE /v1/workspaces/{ws}/builder/boards/{id}`                         | `OWNER`, `ADULT`           | Grátis                                           | HTTP `204`. Exclusão definitiva; publica `BuilderBoardDeleted` (`audit` + `live`)                                                                                                                                                                             |
| `POST /v1/workspaces/{ws}/builder/evaluate`                              | `OWNER`, `ADULT`, `VIEWER` | Grátis                                           | Avalia uma `BoardDefinition` efêmera no servidor em `BigDecimal` sem gravar no banco (útil para validação, conferência de precisão e testes de contrato)                                                                                                      |
| `GET /v1/workspaces/{ws}/builder/bindings/sources` (`15.3`)              | `OWNER`, `ADULT`, `VIEWER` | Grátis (leitura do catálogo); uso requer Família | Lista as 8 fontes conectáveis com estado atual (`AVAILABLE`, `MODULE_OFF`, `PLAN_REQUIRED`, `NO_DATA`), valor prévio e metadados (`SourceStamp` para indicadores)                                                                                             |
| `POST /v1/workspaces/{ws}/builder/boards/{id}/refresh-bindings` (`15.3`) | `OWNER`, `ADULT`           | Família (ou cobrança OFF)                        | Reconsulta `indicators`/`ledger`/`planning` pelas interfaces Modulith, atualiza `binding.snapshot` no quadro (incrementando `version`), reavalia o DAG e devolve `BoardDetailView` atualizado                                                                 |

- **Formato de `evaluated` (idêntico no backend Java e no motor TS):**
  - `raw`: texto decimal plano com precisão `DECIMAL128` (`stripTrailingZeros().toPlainString()`, sem notação científica; `null` em caso de erro ou `EmptyValue`).
  - `formatted`: texto decimal plano na escala do tipo (`MONEY` e `PERCENT`: 2 casas `HALF_EVEN`; `NUMBER`: até 4 casas sem zeros supérfluos; `TEXT`: texto bruto; `BOOL`: `"true"`/`"false"`; `null` em caso de erro ou `EmptyValue`). A formatação localizada (`R$ 1.100,00`, `15,00%`, sinal `U+2212`) é feita na camada de exibição por `formatDisplayValue`.
  ```json
  {
    "variables": {
      "pessoas": {
        "raw": "2",
        "formatted": "2",
        "type": "NUMBER",
        "error": null
      }
    },
    "tables": {
      "despesas": {
        "rows": {
          "r1": {
            "item": {
              "raw": "Aluguel",
              "formatted": "Aluguel",
              "type": "TEXT",
              "error": null
            },
            "valor": {
              "raw": "2200.00",
              "formatted": "2200.00",
              "type": "MONEY",
              "error": null
            },
            "por_pessoa": {
              "raw": "1100.00",
              "formatted": "1100.00",
              "type": "MONEY",
              "error": null
            }
          }
        }
      }
    },
    "summaries": {
      "total_casa": {
        "raw": "2200.00",
        "formatted": "2200.00",
        "type": "MONEY",
        "error": null
      }
    },
    "hasErrors": false,
    "cycleNodes": [],
    "hasOfficialIndicators": false
  }
  ```

### 5.7 Variáveis conectadas somente-leitura (`15.3`)

Oito fontes oficiais e familiares, todas **somente-leitura** e isoladas de `YOUTH`:

| `BindingSource`                 | Origem Modulith                                                   | Pré-requisito de módulo | Tipo no quadro | Exibe `SourceStamp` + `Disclaimer` CVM? |
| ------------------------------- | ----------------------------------------------------------------- | ----------------------- | -------------- | :-------------------------------------: |
| `INDICATOR_SELIC_TARGET`        | `IndicatorRates.latest("SELIC_TARGET")`                           | `ModuleKey.INDICATORS`  | `PERCENT`      |                   Sim                   |
| `INDICATOR_CDI`                 | `IndicatorRates.latest("CDI")`                                    | `ModuleKey.INDICATORS`  | `PERCENT`      |                   Sim                   |
| `INDICATOR_IPCA_12M`            | `InflationReference.latestIpca12m()`                              | `ModuleKey.INDICATORS`  | `PERCENT`      |                   Sim                   |
| `LEDGER_MONTH_INCOME`           | `LedgerFigures.confirmedIncomeTotal(ws, firstDay, lastDay)`       | Núcleo (sempre ON)      | `MONEY`        |                   Não                   |
| `LEDGER_MONTH_EXPENSE`          | `LedgerFigures.confirmedExpenseByMonth(ws, month, month, false)`  | Núcleo (sempre ON)      | `MONEY`        |                   Não                   |
| `LEDGER_ACTIVE_BALANCE`         | `LedgerFigures.activeBalanceOn(ws, today)`                        | Núcleo (sempre ON)      | `MONEY`        |                   Não                   |
| `PLANNING_RESERVE_BALANCE`      | `ReserveSnapshotProvider.snapshot(member)` → `balance`            | `ModuleKey.PLANNING`    | `MONEY`        |                   Não                   |
| `PLANNING_RESERVE_MONTHLY_COST` | `ReserveSnapshotProvider.snapshot(member)` → `averageMonthlyCost` | `ModuleKey.PLANNING`    | `MONEY`        |                   Não                   |

- **Mês de referência:** mês corrente no fuso da família (`member.timezone()`, padrão `America/Sao_Paulo`).
- **Offline:** quando o navegador está sem sinal, o quadro usa `binding.snapshot.value` armazenado no último carregamento/salvamento e exibe um selo discreto `"Último valor salvo em dd/mm/aaaa"`. O botão "Atualizar valores conectados" fica desabilitado com aviso calmo offline.
- **CVM:** sempre que o quadro contiver ao menos uma variável com `source` em `{INDICATOR_SELIC_TARGET, INDICATOR_CDI, INDICATOR_IPCA_12M}` (ou derivar do modelo `comparador-compras-financiamento`), a tela exibe `<Disclaimer>` fixo no topo ("Conteúdo educativo. Não é recomendação de investimento.") e `<SourceStamp>` em cada variável conectada a indicador oficial (com badge `desatualizado` quando `stale === true`).

### 5.8 Rotas, UX mobile-first/desktop, modo "e se?" e ajuda

Todas as rotas ficam sob `/mais/construtor/*` (`BuilderRoutes.tsx`, exportando `builderRoutePaths = ['modelos', ':id']`), envoltas em `<ModuleRoute module="builder">` e `<NoYouthRoute>`.

| Rota                       | Tela                                                                                                                                                                                                                                                                          | Ajuda em `routeHelp`           | Acesso                                                                       |
| -------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------ | ---------------------------------------------------------------------------- |
| `/mais/construtor`         | Hub: lista de quadros ativos e arquivados, badge de cota no plano `FREE` (ex.: `1 de 2 quadros ativos` sem urgência), atalho para "Modelos prontos" e "Novo quadro"                                                                                                           | `{ tour: 'builder' }`          | `OWNER`, `ADULT`, `VIEWER`                                                   |
| `/mais/construtor/modelos` | Galeria dos 5 modelos prontos com prévia de variáveis/resumos e botão "Usar modelo" (`OWNER`/`ADULT`) ou "Abrir prévia" (`VIEWER`)                                                                                                                                            | `{ tip: 'builder-templates' }` | `OWNER`, `ADULT`, `VIEWER`                                                   |
| `/mais/construtor/:id`     | Quadro reativo: blocos de resumo no topo, variáveis nomeadas, tabelas de itens (cartões em `< md` / tabela alinhada em `>= md`), editor de fórmula com inserção de nomes por toque (chips de variáveis/colunas e funções PT-BR), gráfico `EChart` opcional + tabela acessível | `{ tip: 'builder-board' }`     | `OWNER`, `ADULT` (edita/salva); `VIEWER` (leitura + modo "e se?" em memória) |

- **Modo "e se?" para `VIEWER`:**
  - `VIEWER` abre qualquer quadro da família e pode alterar valores de variáveis e células numéricas livremente para testar cenários — o recálculo acontece na hora no navegador via motor TS.
  - Um aviso calmo no topo informa `"Modo simulação — suas alterações ficam só neste aparelho e não mudam o quadro da família."` com botão `"Voltar aos valores da família"` (zero palavras de `LOSS`).
  - Botões de salvar, renomear, editar estrutura, duplicar, arquivar, excluir e atualizar bindings não aparecem para `VIEWER`.
- **Editor amigável ("planilha sem parecer planilha"):**
  - Ao editar uma fórmula, um painel compacto oferece chips clicáveis com os nomes das variáveis/colunas disponíveis e funções PT-BR (`SOMA`, `MEDIA`, `SE`, `ARRED`, etc.), evitando erro de digitação no celular.
  - Cada erro de fórmula mostra mensagem clara em PT-BR diretamente no bloco/célula afetado (ex.: `"Divisão por zero"`, `"Referência não encontrada: taxa"`, `"Dependência circular entre A e B"`), sem travar o restante do quadro.
- **Catálogo de ajuda (`web/src/shared/help/catalog.ts` e `messages.pt-BR.ts`):**
  - Respeita `helpCoverage.test.ts` (zero tela com `<PageTip>` e `<PageTour>` ao mesmo tempo; `innerPaths['/mais/construtor'] = builderRoutePaths`).
  - Todas as dicas e passos de tour ≤ 140 caracteres, ≤ 2 frases, **zero `LOSS`** (evitando inclusive substrings como `resta` em `"restaurar"`!).
  - **Tour `builder` (3 passos):**
    1. `builder-boards` (`tips.tour.builder.boards`): `"Crie quadros com nomes claros para somar, ratear ou comparar contas da família."`
    2. `builder-templates` (`tips.tour.builder.templates`): `"Comece de um modelo pronto e ajuste os valores para a realidade da sua casa."`
    3. `builder-formulas` (`tips.tour.builder.formulas`): `"Use variáveis nomeadas e fórmulas simples; os totais se atualizam na hora."`
  - **Dicas de subtelas:**
    - `builder-templates` (`tips.builderTemplates`): `"Escolha um modelo com exemplos editáveis para abrir seu quadro já estruturado."`
    - `builder-board` (`tips.builderBoard`): `"Altere valores ou fórmulas pelo nome. Nada aqui vira lançamento no controle."`
  - **`moduleHelp`:** `{ module: 'builder', tour: 'builder', path: '/mais/construtor', titleId: 'help.module.builder.title', hiddenForYouth: true }`.

### 5.9 Tempo real, LGPD, exportação e política de privacidade

- **SSE ao vivo ([`LiveRelay.java`](../../../api/src/main/java/br/com/liberdadefamilia/live/internal/LiveRelay.java)):**
  - `on(BuilderBoardChanged)` e `on(BuilderBoardDeleted)` (`AFTER_COMMIT`):
    `send(event.workspaceId(), "builder", event.boardId(), new NoYouth(), ModuleKey.BUILDER)`.
  - `web/src/shared/live/invalidation.ts`: adiciona `const builder = ['builder'] as const` (escrito literalmente fora de `shared/api/builder.ts` para não entrar no chunk inicial), mapeia `builder: [builder]` e inclui `builder` em `modules`.
- **Exportação LGPD ([`ExportService.java`](../../../api/src/main/java/br/com/liberdadefamilia/privacy/internal/ExportService.java)):**
  - `FORMAT_VERSION` sobe de **`16` → `17`**.
  - **Exportação da família (`writeFamily`, Dono):**
    - `dados.json`: nova chave `builderBoards` contendo todos os quadros (ativos e arquivados), com `id`, `title`, `description`, `templateSlug`, `schemaVersion`, `definition`, `archivedAt`, `createdAt`, `updatedAt`. O mapa `modules` já inclui `"builder"` automaticamente.
    - Novo CSV `construtor-quadros.csv` via `CsvWriter` (UTF-8 com BOM, `;`, `\r\n`, neutralização de fórmulas CSV em campos de texto): cabeçalho `id;titulo;modelo;variaveis;tabelas;resumos;arquivado_em;criado_em;atualizado_em`.
  - **Exportação pessoal (`writeMine`):**
    - `dados.json`: nova chave `builderBoards` com os quadros criados pela participação envolvidos em `PersonalBoard(workspaceId, familyName, @JsonUnwrapped ExportedBoard)` (igual a `PersonalVenture`), filtrando `if (!youth)` em `loadMine` para que mesmo um membro rebaixado para `YOUTH` nunca receba quadros do Construtor.
- **Exclusão e retenção:**
  - Saída/remoção do membro: `ON DELETE SET NULL (created_by)` preserva os quadros coletivos da família sem manter vínculo pessoal.
  - Exclusão da família (`FamilyPurgeJob`): `ON DELETE CASCADE` em `builder_boards.workspace_id` remove todos os quadros da família após a carência de 30 dias.
- **Política de privacidade ([`LegalDocuments.java`](../../../api/src/main/java/br/com/liberdadefamilia/privacy/internal/LegalDocuments.java)):**
  - `WITHOUT_BILLING` `PRIVACY`: `"privacy-2026-11.7"` → **`"privacy-2026-11.8"`**.
  - `WITH_BILLING` `PRIVACY`: `"privacy-2026-12.7"` → **`"privacy-2026-12.8"`**.
  - `KEEPS_ACCEPTANCE`: adiciona `"privacy-2026-11.8" -> "privacy-2026-11.7"` e
    `"privacy-2026-12.8" -> "privacy-2026-12.7"` (aviso passivo, sem bloquear famílias existentes com
    `DocumentsGate`).
  - Textos em `web/src/features/legal/texts/privacy-2026-11.8.ts`, `privacy-2026-12.8.ts`,
    `legalConfig.ts` e `messages.pt-BR.ts` descrevendo de forma clara o armazenamento de quadros do
    Construtor, sua presença na exportação da família, a remoção na exclusão da família, o caráter
    efêmero em memória das simulações do Leitor e o acesso somente-leitura das variáveis conectadas.

## 6. O que fica com quem constrói e pontos de atenção

- **Nomes exatos de componentes de UI e utilitários internos** em `web/src/features/builder/`, respeitando o design system e as fronteiras `boundaries.js`.
- **Paleta acessível dos gráficos (`15.3`):** reusar cores de contraste ≥ 3:1 sobre `#ffffff` e `#12303a` (ex.: `#009689`, `#3080ff`, `#f54900`, `#7c3aed`) sem importar `features/dashboard/charts.ts` (proibido por `boundaries.js`).
- **Controle otimista (`version`) na UI (`15.2`):** se outro membro salvar o quadro enquanto a pessoa edita, `PUT` responde `409 builder.version-conflict`; a tela exibe aviso calmo `"Este quadro mudou em outro aparelho"` com opção de recarregar a versão atual sem sobrescrever em silêncio.
- **Formatação segura de decimais grandes (`15.2`):** formatar valores monetários/numéricos a partir de string decimal (`U+2212` para negativos, agrupamento PT-BR com `.` e `,`), sem converter para `Number` IEEE-754.
- **Neutralização de fórmula CSV na exportação (`15.1`):** `CsvWriter` já neutraliza células iniciadas por `=`, `+`, `-`, `@`, `\t`, `\r`; incluir teste explícito em `BuilderExportIT` com quadro cujo título começa com `=SOMA(1;2)` garantindo que o CSV sai neutralizado.
- **Conferência de `LOSS`:** nunca usar palavras contendo `resta` (como `"restaurar"`), `falta` ou `perd` em dicas, tour ou mensagens verificadas por `copyRules.ts`.

## 7. Testes

**Backend (`api`):**

- **Unitários (`builder/domain`, JaCoCo ≥ 90%):**
  - `FormulaLexerTest`, `FormulaParserTest`: precedência de operadores, literais PT-BR (`,`) e EN (`.`), argumentos separados por `;`, aliases PT-BR/EN, erros sintáticos e limites `MAX_FORMULA_LENGTH`, `MAX_AST_DEPTH`, `MAX_AST_NODES`.
  - `DecimalMathTest`: `HALF_EVEN`, potências inteiras positivas/negativas, potências fracionárias `(1 + 0.12)^(1/12) - 1`, `0^0` → `DOMAIN_ERROR`, `|exp| > 600` → `OVERFLOW`, overflow `> 10^24`.
  - `BoardEvaluatorTest`: DAG, detecção de ciclos diretos e indiretos (sem `StackOverflowError`), short-circuit de `SE`/`E`/`OU`, `SEERRO` capturando `DIV_ZERO` e não capturando `CYCLE`/`LIMIT_EXCEEDED`, `MAX_EVAL_OPS` e `MAX_EVAL_MS`, todos os 5 modelos prontos avaliando sem erros.
  - `BuilderParityTest`: executa todos os casos de `docs/fixtures/builder-parity.json` e compara saída exata.
- **Integração e segurança:**
  - `ApplicationModulesTest`: zero ciclos ou violações no Spring Modulith (`15.1` e `15.3`).
  - `BuilderSchemaIT`: `V70__builder.sql`, `CHECK` em `workspace_modules` (`'builder'`), `audit_events` (`'BOARD'`), `created_by ON DELETE SET NULL`, cascata em `FamilyPurgeJob`.
  - `BuilderBoardsIT`: CRUD completo, criação a partir dos 5 modelos, duplicação, arquivar/desarquivar, controle otimista `409`, limite de **2 quadros ativos no `FREE`** com cobrança ligada vs. aberto com cobrança desligada vs. ilimitado no `FAMILY`, downgrade preservando dados, módulo `builder` desligado bloqueando endpoints sem apagar quadros.
  - `RoleMatrixIT` / `BuilderAuthzIT`: `YOUTH` recebe `403` em todos os endpoints; `VIEWER` lê e usa `/evaluate`, mas recebe `403` em criar/editar/duplicar/arquivar/excluir/refresh.
  - `BuilderLiveIT`: `BuilderBoardChanged` e `BuilderBoardDeleted` chegam a `OWNER`/`ADULT`/`VIEWER` quando `builder` está ligado e **nunca** chegam a `YOUTH`.
  - `BuilderAuditIT`: `DELETE` grava `builder.board_deleted` (`BOARD`) com `metadata` vazio; `PUT` não grava auditoria.
  - `BuilderExportIT`: `FORMAT_VERSION == 17`, `builderBoards` em `dados.json` e `construtor-quadros.csv` em `writeFamily` (inclusive com módulo desligado e com neutralização de fórmula CSV), `boardsCreatedBy` em `writeMine` (ausente para `YOUTH`).
  - `BuilderBindingsIT` (`15.3`): resolução das 8 fontes (`indicators`, `ledger`, `planning`), gate `FAMILY` (aberto com cobrança desligada, `403` no `FREE` com cobrança ligada), degradação graciosa com `indicators`/`planning` desligados preservando último snapshot, bloqueio total para `YOUTH`.
  - `OpenApiContractIT` e `OpenApiDriftIT`: `api/openapi.json` e `web/src/shared/api/schema.ts` sincronizados.

**Frontend (`web`) e E2E:**

- `web/src/features/builder/engine/parity.test.ts`: executa a **mesma** `docs/fixtures/builder-parity.json` no motor TS (`BigInt`), garantindo paridade texto-a-texto com Java.
- `eslint` / `boundaries.test.js`: `'builder'` em `OPTIONAL`.
- `helpCoverage.test.ts`, `shared/help/messages.test.ts`, `features/help/messages.test.ts`: rotas `/mais/construtor/*` cobertas, tour + dicas ≤ 140 chars, zero `LOSS`, `hiddenForYouth: true`.
- Testes de componente: lista/limite `FREE`, criação a partir de modelo, edição mobile/desktop, modo "e se?" do `VIEWER` sem chamadas de escrita, conflito `409`, aviso calmo offline, `SourceStamp` + `Disclaimer` com indicadores conectados (`15.3`), `<EChart aria-hidden="true">` + `<table>` equivalente (`15.3`).
- `check:chunks`: inicial `<= 200 KB` gzip, lazy `<= 260 KB` gzip, zero arquivo de `builder`/`EChart` no bundle inicial.
- **E2E (Playwright) + `axe-core` WCAG 2.2 AA (`15.3`):** `web/e2e/builder.spec.ts` (desktop e mobile 375 px) cobrindo ligar módulo, tour, criar quadro de modelo, editar fórmula/linha e salvar, modo "e se?" do `VIEWER`, bloqueio total do `YOUTH`, variável conectada com `SourceStamp`/`Disclaimer` e gráfico + tabela; `web/e2e/a11y.spec.ts` nos temas claro e escuro.

## 8. Entrega

Três PRs verticais e independentes, cada um passando verde no CI:

1. **15.1 — Backend `builder` e motor de fórmulas Java:** `V70__builder.sql`, `ModuleKey.BUILDER`,
   motor determinístico Java (`AST` + `DAG` + `BigDecimal DECIMAL128` + limites anti-DoS), fixture
   de paridade `docs/fixtures/builder-parity.json`, 5 modelos prontos Brasil-first, CRUD + limite
   freemium (`2` ativos no `FREE`), auditoria `BOARD`, SSE `NoYouth`, exportação LGPD `v17`
   (`construtor-quadros.csv` + `builderBoards`), cascata em `FamilyPurgeJob`, Política de Privacidade
   `.8` (`KEEPS_ACCEPTANCE`) e OpenAPI (`api/openapi.json` + `gen:api`).
2. **15.2 — Motor TS espelhado e UI reativa do Construtor:** avaliador TS (`BigInt` 34 dígitos)
   passando na mesma fixture de paridade com Java, cliente lazy `shared/api/builder.ts`, registro
   do módulo (`boundaries.js`, `moduleCatalog`, `routes.tsx` com `<NoYouthRoute>`, `MorePage`),
   telas mobile-first (375 px) e desktop (`/mais/construtor`, `/modelos`, `/:id`), editor amigável
   de fórmulas por nome, modo "e se?" em memória para `VIEWER`, suporte offline com último cache,
   catálogo de ajuda/tour (`helpCoverage`) e `check-chunks.mjs` lazy-only.
3. **15.3 — Variáveis conectadas, gráfico acessível e E2E:** `confirmedIncomeTotal` em
   `LedgerFigures`, resolução das 8 fontes somente-leitura (`indicators`, `ledger`, `planning`) com
   gate `FAMILY` (aberto com cobrança desligada), persistência de snapshot para uso offline, UI de
   conexão com `SourceStamp` e `Disclaimer` CVM, gráfico opcional via `shared/ui/EChart.tsx` +
   tabela HTML acessível equivalente, E2E Playwright (desktop e mobile) e `axe-core` WCAG 2.2 AA nos
   temas claro e escuro.
