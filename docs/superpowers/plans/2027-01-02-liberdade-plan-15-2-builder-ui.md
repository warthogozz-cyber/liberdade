# Liberdade · Plano 15.2: Construtor — avaliador TS espelhado, UI reativa e modo "e se?" — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** a segunda entrega do Plano 15 (motor TypeScript espelhado com paridade Java ↔ TS + experiência reativa mobile-first/desktop do Construtor em `/mais/construtor/*`).

- Implementa o avaliador TypeScript espelhado em `web/src/features/builder/engine/` usando aritmética decimal exata baseada em `BigInt` (34 dígitos, `HALF_EVEN`, **zero IEEE-754 float para dinheiro**, **zero `eval`**, **zero nova dependência npm**), provando paridade 100% texto-a-texto com o backend Java na mesma fixture `docs/fixtures/builder-parity.json`.
- Registra o módulo opcional `builder` no frontend (`OPTIONAL` em `boundaries.js`, `moduleCatalog`, `routes.tsx` com `<ModuleRoute module="builder">` + `<NoYouthRoute>`, `MorePage` oculto para `YOUTH`, `live/invalidation.ts`, `check-chunks.mjs` lazy-only).
- Entrega as 3 telas sob `/mais/construtor/*`:
  1. Hub `/mais/construtor` (lista de quadros ativos e arquivados, cota calma do plano `FREE`, ações de criar/duplicar/arquivar/excluir);
  2. Galeria `/mais/construtor/modelos` (os 5 modelos prontos Brasil-first com prévia e criação em um toque);
  3. Quadro reativo `/mais/construtor/:id` (blocos de resumo, variáveis nomeadas, tabelas em cartões no mobile 375 px e tabela alinhada no desktop, editor de fórmulas com chips de nomes/funções PT-BR, controle de conflito `409`, aviso calmo offline preservando edições, e **modo "e se?" em memória** para `VIEWER`).
- Integra o catálogo de ajuda (`tour` `builder` de 3 passos, 2 dicas de subtela ≤ 140 chars, `moduleHelp` com `hiddenForYouth: true` e `helpCoverage.test.ts` 100% verde).

**Architecture:**

- **Motor TS puro e isolado:** `web/src/features/builder/engine/` (`decimal.ts`, `lexer.ts`, `parser.ts`, `dag.ts`, `evaluator.ts`, `format.ts`) sem dependência de React ou DOM, carregado apenas dentro dos chunks lazy de `builder`.
- **Cliente HTTP lazy:** `web/src/shared/api/builder.ts` fora do barrel `shared/api/index.ts`, com chaves `builderKeys` espelhadas literalmente em `shared/live/invalidation.ts` (`'builder': [['builder']]`).
- **Fronteira isolada:** `'builder'` em `OPTIONAL` (`web/eslint/boundaries.js`) só importa `@/shared` e a si mesmo. Apenas `web/src/features/builder/register.ts` (5 linhas) entra no grafo inicial de `routes.tsx`.
- **Roteador interno:** `BuilderRoutes.tsx` exporta `builderRoutePaths = ['modelos', ':id']`, garantindo sincronização permanente com `helpCoverage.test.ts`.

**Tech Stack:** o mesmo do repositório (React 19, TypeScript, react-router, react-query, react-intl, Tailwind CSS, Vitest, Testing Library, MSW, ESLint boundaries, `check-chunks.mjs`). **Zero dependências novas.**

**Spec:** [Spec do Plano 15](../specs/2027-01-02-liberdade-plan-15-construtor-design.md). Este plano cobre a entrega **15.2** (§5.2 frontend, §5.3 TS + paridade, §5.4 modelos UI, §5.8 e testes frontend de §7). Variáveis conectadas, gráficos `EChart` e E2E ficam na `15.3`. O spec é a autoridade.

## Pré-requisito de execução

Executar com o Plano **15.1** na `main` (`api/openapi.json`, `web/src/shared/api/schema.ts` já com `ModuleKey` contendo `'builder'` e endpoints `/v1/workspaces/{ws}/builder/*`, e `docs/fixtures/builder-parity.json` presente no repositório).

## Decisões deste plano (D1 a D8)

- **D1. Aritmética decimal exata via `BigInt` (zero `number` IEEE-754):** `engine/decimal.ts` representa números como `{ coeff: bigint, scale: number }` (normalizados para 34 dígitos de precisão com arredondamento `HALF_EVEN`, espelhando `MathContext.DECIMAL128`), com os mesmos limites de `BoardLimits` (`MAX_INT_EXPONENT = 600`, `MAX_FRAC_EXPONENT = 100`, `MAX_MAGNITUDE = 10^24`, `MAX_AST_DEPTH = 20`, `MAX_AST_NODES = 128`, `MAX_EVAL_OPS = 50000`).
- **D2. Paridade garantida por teste no CI:** `web/src/features/builder/engine/parity.test.ts` lê `../../../../docs/fixtures/builder-parity.json` diretamente via `readFileSync` (ou `?raw`) e valida todos os ≥ 40 casos contra `evaluateBoard`, garantindo que Java (`BuilderParityTest`) e TS produzam exatamente os mesmos resultados e códigos de erro.
- **D3. Zero `LOSS` em textos e botões (atenção a `"restaurar"`!):** o regex de `web/src/shared/help/testing/copyRules.ts` (`/perd|perca|resta|expir|quebr|corra|última chance|não deixe|falta/i`) casa substrings como **`resta`** em `"restaurar"` e `"restante"`. Portanto, o botão de saída do modo "e se?" usa **`"Voltar aos valores da família"`** e nenhuma dica, passo de tour, mensagem de ajuda ou texto verificado usa palavras casadas por `LOSS`.
- **D4. Blindagem `NoYouth` igual a `ventures`:** `MorePage.tsx` oculta `/mais/construtor` quando `youth === true`; `routes.tsx` envolve `/mais/construtor/*` com `<ModuleRoute module="builder">` + `<NoYouthRoute>`; `moduleHelp` define `hiddenForYouth: true`.
- **D5. Modo "e se?" do `VIEWER` estritamente em memória:** quando `workspace.role === 'VIEWER'`, o estado editado existe apenas em `useState` local do componente (`BoardPage`) recalculado via `evaluateBoard` no navegador; nunca persiste em `localStorage`/`IndexedDB` nem chama endpoints de escrita (`POST`/`PUT`/`DELETE`). Um banner calmo exibe `"Modo simulação — suas alterações ficam só neste aparelho e não mudam o quadro da família."` com o botão `"Voltar aos valores da família"`.
- **D6. Mobile-first (375 px) + visão tabular no desktop:** cada tabela do quadro renderiza em cartões empilhados por linha em telas `< md` (zero scroll horizontal forçado, inputs com `min-h-12` e `inputMode="decimal"`), alternando para `<table>` semântica alinhada (`tabular-nums`) em `>= md`.
- **D7. Offline sem descarte de edição:** abrir quadros já em cache pelo React Query persistido e simular/editar localmente com o avaliador TS funciona 100% offline. Ao clicar em "Salvar" sem rede (`!useOnline()`), não envia `PUT` nem descarta o rascunho; mostra aviso calmo `"Sem conexão. Suas alterações continuam na tela e podem ser salvas quando o sinal voltar."`.
- **D8. Conflito otimista (`409`):** se `PUT /boards/{id}` responder `409 builder.version-conflict`, o editor exibe banner calmo `"Este quadro mudou em outro aparelho."` com botão `"Recarregar versão atual"`, preservando controle explícito da pessoa.

## Global Constraints

- **Conformidade CVM:** zero recomendação comercial; no modelo 5 (`comparador-compras-financiamento`) ou quando `evaluated.hasOfficialIndicators === true`, exibir `<Disclaimer>` educativo fixo no topo da tela.
- **Zero `eval` / `Function` / IEEE-754 float para dinheiro:** validado por revisão e por teste dedicado no motor TS (`decimal.test.ts` incluindo `0.1 + 0.2 === "0.30"` e valores até `10^24`).
- **Ajuda e copy:** todas as dicas e passos de tour ≤ 140 chars, ≤ 2 frases, zero `LOSS`; nenhuma tela renderiza `<PageTip>` e `<PageTour>` ao mesmo tempo.
- **Bundle:** `check:chunks` `<= 200 KB` inicial e `<= 260 KB` por chunk lazy (gzip); nenhum arquivo de `src/features/builder/` (exceto `register.ts`) nem `src/shared/api/builder.ts` entra no bundle inicial.
- **Acessibilidade:** alvos `>= 48 px` (`min-h-12`), foco visível, `aria-live="polite"` para avisos de erro/status, labels explícitos em todos os campos.
- **Idioma:** PT-BR calmo e neutro em gênero na interface; identificadores de código em inglês.

## Review Focus

1. **Paridade 100% entre motor TS e Java na fixture compartilhada `docs/fixtures/builder-parity.json`** (teste na Task 2: `matchesAllSharedParityCasesWithJava`).
2. **`0.1 + 0.2`, `HALF_EVEN` (`2.5 → 2`, `3.5 → 4`) e valores grandes (`10^24`) sem IEEE-754 float nem `Infinity`** (teste na Task 1: `decimalArithmeticAvoidsFloatDriftAndHandlesHalfEven`).
3. **Modo "e se?" do `VIEWER` recalcula instantaneamente sem disparar nenhuma chamada de escrita** (teste na Task 7: `viewerWhatIfSimulatesInMemoryWithoutWriteRequestsAndResets`).
4. **`YOUTH` nunca vê `/mais/construtor` em `MorePage` ou `HowItWorksPage` e é redirecionado por `NoYouthRoute`** (testes nas Tasks 4 e 5: `hidesBuilderFromYouthInMoreAndHelp`).
5. **Chunks de `builder` e `shared/api/builder.ts` permanecem 100% fora do pacote inicial** (verificação na Task 8: `check:chunks` verde, inicial `<= 200 KB` e lazy `<= 260 KB`).

---

### Task 1: Motor TS (`engine/decimal.ts`, `lexer.ts`, `parser.ts`)

**Files:**

- Create: `web/src/features/builder/engine/limits.ts`
- Create: `web/src/features/builder/engine/decimal.ts`
- Create: `web/src/features/builder/engine/types.ts`
- Create: `web/src/features/builder/engine/lexer.ts`
- Create: `web/src/features/builder/engine/parser.ts`
- Test: `web/src/features/builder/engine/decimal.test.ts`
- Test: `web/src/features/builder/engine/parser.test.ts`

**Interfaces:**

- Produces:
  - `Decimal` (classe/tipo imutável sobre `{ coeff: bigint; scale: number }`, precisão 34 dígitos, `HALF_EVEN`): `Decimal.parse(text)`, `add`, `sub`, `mul`, `div`, `pow` (mesmo algoritmo determinístico de `DecimalMath.java` com constante `LN2` de 40 dígitos e redução `m ∈ [0.75, 1.5]` em 38 dígitos arredondados para 34), `round(places)`, `abs`, `cmp`, `toPlainString()`, `format(kind)`.
  - `tokenize(source: string)` e `parseFormula(source: string)`: mesma gramática, precedência (`OU` < `E` < `NAO` < comparação < `+ -` < `* /` < unário aritmético `+ -` < `^` com RHS `unary`), `EmptyValue`, normalização de vírgula decimal PT-BR, separador `;` e limites (`MAX_FORMULA_LENGTH = 500`, `MAX_AST_DEPTH = 20`, `MAX_AST_NODES = 128`) do parser Java.

- [ ] **Step 1: Escrever os testes unitários:**
  - `decimal.test.ts`: `decimalArithmeticAvoidsFloatDriftAndHandlesHalfEven` (`0.1 + 0.2 = 0.3`, `2.5 → 2`, `3.5 → 4`, `1.005 → 1.00`, `1.015 → 1.02`, potência negativa `(1 + 0.015)^(-24)`, potência fracionária `(1 + 0.12)^(1/12) - 1`, `0^0` → `DOMAIN_ERROR`, overflow `> 10^24`).
  - `parser.test.ts`: precedência (`NAO x > 0`, `-2 ^ 2 = -(2^2)`, `2 ^ -3 = 2 ^ (-3)`), `^` associativo à direita, operadores lógicos infixos e funcionais, `;` com decimais `,` PT-BR, rejeição de profundidade > 20 e nós > 128 com `LIMIT_EXCEEDED`.
- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- src/features/builder/engine/`. Expected: FAIL.
- [ ] **Step 3: Implementar** `limits.ts`, `decimal.ts`, `types.ts`, `lexer.ts` e `parser.ts` (D1).
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(builder): add exact bigint decimal engine, lexer and parser in ts`.

### Task 2: DAG, avaliador TS (`dag.ts`, `evaluator.ts`, `format.ts`) e suíte de paridade Java ↔ TS

**Files:**

- Create: `web/src/features/builder/engine/dag.ts`
- Create: `web/src/features/builder/engine/evaluator.ts`
- Create: `web/src/features/builder/engine/format.ts`
- Test: `web/src/features/builder/engine/parity.test.ts`
- Test: `web/src/features/builder/engine/format.test.ts`

**Interfaces:**

- Consumes: `Decimal`, `parseFormula`, `BoardLimits` (Task 1), `docs/fixtures/builder-parity.json` (Plano 15.1).
- Produces:
  - `evaluateBoard(definition: BoardDefinition): EvaluationResult` (mesmo contrato de saída do `BoardEvaluator.java`: `variables`, `tables`, `summaries`, `hasErrors`, `cycleNodes`, `hasOfficialIndicators`).
  - `formatDisplayValue(raw: string, format: ValueFormat, currency?: string): string` (string-based, `U+2212` para negativos, `R$ 1.234,56`, `15,00%`, zero conversão para `Number`).
  - `parsePtBrNumberInput(text: string): string | null`.

- [ ] **Step 1: Escrever `parity.test.ts` e `format.test.ts`:**
  - `parity.test.ts`: `matchesAllSharedParityCasesWithJava` — lê `docs/fixtures/builder-parity.json` (≥ 40 casos), roda `evaluateBoard` em cada caso e exige igualdade exata de cada `raw`, `formatted`, `error.code` e `cycleNodes` (D2).
  - `format.test.ts`: formatação de `MONEY`, `PERCENT`, `NUMBER`, negativos com `U+2212` e valores até `10^24` sem notação científica.
- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- src/features/builder/engine/`. Expected: FAIL.
- [ ] **Step 3: Implementar** `dag.ts` (Kahn + detecção de ciclos), `evaluator.ts` (as 9 funções PT-BR + aliases EN, short-circuit `SE`/`E`/`OU`, `SEERRO` não engolindo `CYCLE`/`LIMIT_EXCEEDED`, contador `MAX_EVAL_OPS`) e `format.ts`.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS (todos os casos da fixture compartilhada idênticos ao Java!).
- [ ] **Step 5: Commit** `feat(builder): add ts dag evaluator and shared java-ts parity tests`.

### Task 3: Fronteiras (`boundaries.js`), cliente lazy `shared/api/builder.ts`, `live` e mocks MSW

**Files:**

- Modify: `web/eslint/boundaries.js`
- Modify: `web/eslint/boundaries.test.js`
- Create: `web/src/shared/api/builder.ts` _(não reexportar em `shared/api/index.ts`)_
- Modify: `web/src/shared/live/invalidation.ts`
- Modify: `web/src/shared/live/invalidation.test.ts`
- Modify: `web/src/mocks/data.ts`
- Modify: `web/src/mocks/handlers.ts`

**Interfaces:**

- Consumes: tipos gerados em `web/src/shared/api/schema.ts` (Plano 15.1).
- Produces:
  - `'builder'` em `OPTIONAL` de `web/eslint/boundaries.js`.
  - `builderKeys`:
    - `all: (ws: string) => [...queryKeys.workspace(ws), 'builder'] as const`
    - `boards: (ws: string) => [...builderKeys.all(ws), 'boards'] as const`
    - `board: (ws: string, id: string) => [...builderKeys.all(ws), 'board', id] as const`
    - `templates: (ws: string) => [...builderKeys.all(ws), 'templates'] as const`
  - Hooks em `web/src/shared/api/builder.ts`: `useBuilderBoards`, `useBuilderBoard`, `useBuilderTemplates`, `useCreateBuilderBoard`, `useUpdateBuilderBoard`, `useDuplicateBuilderBoard`, `useArchiveBuilderBoard`, `useUnarchiveBuilderBoard`, `useDeleteBuilderBoard`.
  - `invalidation.ts`: `'builder': [['builder']]` e `'modules'` inclui `['builder']`.
  - MSW: acrescentar `'builder'` em `MODULE_KEYS` em `web/src/mocks/handlers.ts` + estado e handlers para `/builder/boards`, `/builder/templates`, `/builder/boards/:id`, `duplicate`, `archive`, `unarchive`, `DELETE`, `evaluate`.

- [ ] **Step 1: Escrever os testes:**
  - `boundaries.test.js`: `blocksBuilderFromImportingOtherFeatures` (`features/builder/a.ts` importando `@/features/ventures/b`, `@/features/learn/b` ou `@/features/dashboard/b` → erro; `@/shared/api/builder` → permitido).
  - `invalidation.test.ts`: `builderNoticeInvalidatesBuilder` (`invalidationPrefixes('builder')` retorna `[['builder']]` e bate com `builderKeys.all('ws1').slice(2)`).
- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- eslint/boundaries.test.js src/shared/live/invalidation.test.ts`. Expected: FAIL.
- [ ] **Step 3: Implementar** `boundaries.js`, `shared/api/builder.ts`, `invalidation.ts` e handlers MSW.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(builder): add boundaries, lazy api client, live invalidation and msw handlers`.

### Task 4: Registro do módulo, `MorePage`, `routes.tsx` (`NoYouthRoute`) e `BuilderRoutes.tsx`

**Files:**

- Create: `web/src/features/builder/register.ts`
- Create: `web/src/features/builder/messages.pt-BR.ts`
- Create: `web/src/features/builder/BuilderRoutes.tsx`
- Modify: `web/src/shared/i18n/formatjs.d.ts` _(registrar `builderMessages` em `FormatjsIntl.Message['ids']` por tipo para manter `typecheck` verde)_
- Modify: `web/src/features/modules/moduleCatalog.ts`
- Modify: `web/src/features/modules/messages.pt-BR.ts`
- Modify: `web/src/features/modules/ModulesPage.test.tsx` _(atualizar contagem de módulos de `6`/`5` para `7`/`6`, incluir `'Construtor'` e cobrir `ModuleNotice` ocultando link para `YOUTH`)_
- Modify: `web/src/features/privacy/messages.pt-BR.ts` e `web/src/features/privacy/activityPhrase.test.ts` _(adicionar `'activity.module.builder': 'Construtor'` e `'activity.builder.board_deleted.me'`/`'other'` para legibilidade em `/mais/privacidade/atividade`)_
- Modify: `web/src/app/routes.tsx`
- Modify: `web/src/app/MorePage.tsx`
- Modify: `web/src/app/MorePage.test.tsx`

**Interfaces:**

- Produces:
  - `register.ts`: `registerModule({ key: 'builder', available: true })` (5 linhas).
  - `moduleCatalog.ts`: `OPTIONAL_MODULES` inclui `'builder'` após `'learn'`.
  - `modulesMessages`: `'modules.builder': 'Construtor'`, `'modules.builder.description': 'Quadros e tabelas reativas com fórmulas simples e modelos prontos da família.'`.
  - `BuilderRoutes.tsx`: exporta `builderRoutePaths = ['modelos', ':id']` e componente `BuilderRoutes` com `useRoutes` + `Suspense` e chunks `lazy` separados para `BuilderHubPage`, `BuilderTemplatesPage` e `BoardPage`.
  - `routes.tsx`: `import '@/features/builder/register'` + `<ModuleRoute module="builder">` → `<NoYouthRoute>` → `/mais/construtor/*` (D4).
  - `MorePage.tsx`: registra `builderMessages` e mostra link `/mais/construtor` (`builder.nav`) apenas quando `builderOn && !youth`.

- [ ] **Step 1: Escrever os testes** em `MorePage.test.tsx`:
  - `hidesBuilderFromYouthInMoreAndHelp`: com `builder` ligado, `OWNER`, `ADULT` e `VIEWER` veem `"Construtor"` (`/mais/construtor`); `YOUTH` **não** vê o link; com `builder` desligado, ninguém vê.
- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- src/app/MorePage.test.tsx src/features/modules/ModulesPage.test.tsx src/features/privacy/activityPhrase.test.ts`. Expected: FAIL.
- [ ] **Step 3: Implementar** `register.ts`, `messages.pt-BR.ts`, `formatjs.d.ts`, `BuilderRoutes.tsx`, `moduleCatalog.ts`, `modulesMessages`, `privacy/messages.pt-BR.ts`, `routes.tsx` e `MorePage.tsx`.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(builder): wire builder module into catalog, routes with youth guard and more page`.

### Task 5: Catálogo de ajuda (`tour` + dicas ≤ 140 chars), `HowItWorksPage` e `helpCoverage.test.ts`

**Files:**

- Modify: `web/src/shared/help/catalog.ts`
- Modify: `web/src/shared/help/catalog.test.ts` _(atualizar `expect(Object.keys(screenTips)).toHaveLength(28)` → `30`)_
- Modify: `web/src/shared/help/messages.pt-BR.ts`
- Modify: `web/src/features/help/messages.pt-BR.ts`
- Modify: `web/src/features/help/messages.test.ts` _(adicionar `'builder'` à lista esperada de `moduleHelp`)_
- Modify: `web/src/app/helpCoverage.test.ts`
- Modify: `web/src/features/help/HowItWorksPage.test.tsx`

**Interfaces:**

- Produces:
  - `TipId`: adiciona `'builder-templates' | 'builder-board'`.
  - `TourId`: adiciona `'builder'`.
  - `tours.builder`:
    1. `{ anchor: 'builder-boards', messageId: 'tips.tour.builder.boards' }` → `"Crie quadros com nomes claros para somar, ratear ou comparar contas da família."`
    2. `{ anchor: 'builder-templates', messageId: 'tips.tour.builder.templates' }` → `"Comece de um modelo pronto e ajuste os valores para a realidade da sua casa."`
    3. `{ anchor: 'builder-formulas', messageId: 'tips.tour.builder.formulas' }` → `"Use variáveis nomeadas e fórmulas simples; os totais se atualizam na hora."`
  - `screenTips`:
    - `'builder-templates'` (`tips.builderTemplates`) → `"Escolha um modelo com exemplos editáveis para abrir seu quadro já estruturado."`
    - `'builder-board'` (`tips.builderBoard`) → `"Altere valores ou fórmulas pelo nome. Nada aqui vira lançamento no controle."`
  - `moduleHelp`: `{ module: 'builder', tour: 'builder', path: '/mais/construtor', titleId: 'help.module.builder.title', hiddenForYouth: true }` (D4).
  - `routeHelp`:
    - `'/mais/construtor': { tour: 'builder' }`
    - `'/mais/construtor/modelos': { tip: 'builder-templates' }`
    - `'/mais/construtor/:id': { tip: 'builder-board' }`
  - `howItWorksMessages`: `'help.module.builder.title': 'Construtor'`, `'help.module.builder': 'Quadros e tabelas reativas com fórmulas simples e modelos prontos para organizar contas da família.'`.
  - `helpCoverage.test.ts`: `innerPaths` adiciona `'/mais/construtor': builderRoutePaths`.

- [ ] **Step 1: Escrever o teste** em `HowItWorksPage.test.tsx`:
  - `showsBuilderModuleForAdultsAndHidesForYouth`: quando `builder` ligado, `OWNER` vê `Construtor` e `YOUTH` não vê.
- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- src/shared/help/ src/features/help/`. Expected: FAIL.
- [ ] **Step 3: Implementar** catálogo e mensagens (conferindo zero `LOSS` e ≤ 140 chars — D3).
- [ ] **Step 4: Rodar e ver passar.** Run: `corepack pnpm --dir web test -- src/shared/help/ src/features/help/`. Expected: PASS.
- [ ] **Step 5: Commit** `feat(help): add builder tour, screen tips and youth-hidden module entry`.

### Task 6: `BuilderHubPage` (`/mais/construtor`) e `BuilderTemplatesPage` (`/mais/construtor/modelos`)

**Files:**

- Create: `web/src/features/builder/BuilderHubPage.tsx`
- Create: `web/src/features/builder/BuilderTemplatesPage.tsx`
- Modify: `web/src/features/builder/messages.pt-BR.ts`
- Test: `web/src/features/builder/BuilderHubPage.test.tsx`
- Test: `web/src/features/builder/BuilderTemplatesPage.test.tsx`

**Interfaces:**

- Consumes: `useBuilderBoards`, `useBuilderTemplates`, `useCreateBuilderBoard`, `useDuplicateBuilderBoard`, `useArchiveBuilderBoard`, `useUnarchiveBuilderBoard`, `useDeleteBuilderBoard`, `useCurrentWorkspace`, `PageTour`, `PageTip`.
- Produces:
  - `BuilderHubPage`:
    - Seção `[data-tour="builder-boards"]` com quadros ativos e seção recolhível/discreta de arquivados;
    - Atalho `[data-tour="builder-templates"]` → `/mais/construtor/modelos`;
    - Bloco explicativo `[data-tour="builder-formulas"]`;
    - Indicador calmo de cota quando `limitReached` ou no `FREE` (`"X de 2 quadros ativos"`, sem urgência; link discreto para `/mais/plano`);
    - Ações de criar quadro vazio, duplicar, arquivar/desarquivar e excluir (com confirmação) visíveis apenas para `OWNER`/`ADULT` (ocultas para `VIEWER`);
    - `<PageTour id="builder" />` (sem `<PageTip>`).
  - `BuilderTemplatesPage`:
    - Lista os 5 modelos prontos Brasil-first vindos de `useBuilderTemplates` (com nota educativa CVM no modelo 5);
    - Botão "Usar modelo" para `OWNER`/`ADULT` (chama `POST /builder/boards` com `templateSlug` e navega para `/mais/construtor/:id`; mostra aviso calmo quando `limitReached` no plano `FREE`);
    - `<PageTip id="builder-templates" />` (sem `<PageTour>`).

- [ ] **Step 1: Escrever os testes:**

| Teste                                                                 | Afirma                                                                                                                                             |
| --------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------- |
| `BuilderHubPage.listsBoardsRespectsFreeCapAndHidesMutationsForViewer` | exibe quadros ativos/arquivados, os 3 `data-tour`, cota calma quando `limitReached`, e oculta botões criar/duplicar/arquivar/excluir para `VIEWER` |
| `BuilderTemplatesPage.rendersFiveTemplatesAndCreatesBoard`            | exibe os 5 modelos prontos, nota educativa no comparador, e clicar em "Usar modelo" dispara `POST` e abre o quadro criado                          |

- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- src/features/builder/BuilderHubPage.test.tsx src/features/builder/BuilderTemplatesPage.test.tsx`. Expected: FAIL.
- [ ] **Step 3: Implementar** `BuilderHubPage` e `BuilderTemplatesPage`.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(builder): add builder hub and 5-template gallery pages`.

### Task 7: `BoardPage` reativo (mobile 375 px + desktop, editor de fórmulas por nomes e modo "e se?" para `VIEWER`)

**Files:**

- Create: `web/src/features/builder/BoardPage.tsx`
- Create: `web/src/features/builder/VariablesSection.tsx`
- Create: `web/src/features/builder/TableSection.tsx`
- Create: `web/src/features/builder/SummariesSection.tsx`
- Create: `web/src/features/builder/FormulaEditorSheet.tsx`
- Create: `web/src/features/builder/builderTexts.test.ts` _(valida zero `LOSS` e zero palavra de recomendação CVM em `messages.pt-BR.ts`)_
- Test: `web/src/features/builder/BoardPage.test.tsx`

**Interfaces:**

- Consumes: `useBuilderBoard`, `useUpdateBuilderBoard`, `evaluateBoard`, `formatDisplayValue`, `parsePtBrNumberInput`, `useCurrentWorkspace`, `useOnline`, `Disclaimer`, `PageTip`.
- Produces:
  - `BoardPage`:
    - Carrega quadro do servidor e mantém rascunho local reavaliado a cada digitação com `evaluateBoard(draft)` (zero latência de rede, funciona offline).
    - Exibe `<Disclaimer>` fixo quando `templateSlug === 'comparador-compras-financiamento'` ou `evaluated.hasOfficialIndicators === true`.
    - **`OWNER`/`ADULT`:** editam título, variáveis (adicionar/renomear/alterar valor ou fórmula), tabelas (adicionar/remover linhas, editar células, adicionar/editar colunas-fórmula via `FormulaEditorSheet`), blocos de resumo e clicam em "Salvar" (`PUT /boards/{id}` com `version`); conflito `409` exibe banner calmo com "Recarregar versão atual" (D8); sem sinal mostra aviso calmo preservando o rascunho (D7).
    - **`VIEWER` (modo "e se?"):** altera valores de variáveis e células numéricas em memória com recálculo instantâneo pelo motor TS, exibe banner `"Modo simulação — suas alterações ficam só neste aparelho e não mudam o quadro da família."` + botão `"Voltar aos valores da família"` (D3, D5), e **nunca** exibe nem aciona botões de gravação.
    - `TableSection`: cartões empilhados por linha em `< md` (375 px) e `<table>` alinhada (`tabular-nums`) em `>= md` (D6).
    - `FormulaEditorSheet`: campo de expressão + chips clicáveis com slugs das variáveis/colunas e funções PT-BR (`SOMA`, `MEDIA`, `MIN`, `MAX`, `CONTAR`, `SE`, `ARRED`, `ABS`, `SEERRO`) + prévia instantânea do resultado ou mensagem clara do erro (`DIV_ZERO`, `CYCLE`, `UNKNOWN_REF`, etc.).
    - `<PageTip id="builder-board" />` (sem `<PageTour>`).

- [ ] **Step 1: Escrever os testes:**

| Teste                                                                  | Afirma                                                                                                                                                                                                                    |
| ---------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `BoardPage.recalculatesInstantlyOnEditAndSavesWithVersion`             | editar variável `pessoas` de `2` para `4` atualiza `por_pessoa_igual` na tela imediatamente sem rede; clicar em "Salvar" envia `PUT` com `version` atual                                                                  |
| `BoardPage.viewerWhatIfSimulatesInMemoryWithoutWriteRequestsAndResets` | como `VIEWER`, alterar uma variável recalcula na hora, exibe o banner de simulação, não renderiza botão Salvar, não dispara `PUT`/`POST`, e clicar em `"Voltar aos valores da família"` reverte para os valores originais |
| `BoardPage.handles409ConflictAndOfflineGracefully`                     | `409` exibe aviso calmo com recarga sem perda silenciosa; `online = false` não envia `PUT` e mantém o rascunho editado                                                                                                    |
| `BoardPage.showsClearInlineErrorForCycleAndDivZero`                    | fórmula com `1 / 0` mostra `"Divisão por zero"` no bloco afetado mantendo os demais blocos calculados; ciclo mostra `"Dependência circular"`                                                                              |
| `builderTexts.test.ts`                                                 | zero `LOSS` (bloqueia `resta`/`restaurar`, `falta`, `perd`) e zero palavra de recomendação CVM em `builder/messages.pt-BR.ts`                                                                                             |

- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- src/features/builder/ src/app/helpCoverage.test.ts`. Expected: FAIL.
- [ ] **Step 3: Implementar** `BoardPage`, `VariablesSection`, `TableSection`, `SummariesSection`, `FormulaEditorSheet` e `builderTexts.test.ts`.
- [ ] **Step 4: Rodar e ver passar (incluindo `helpCoverage.test.ts`).** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(builder): add reactive board editor, formula chips and viewer what-if mode`.

### Task 8: `check-chunks.mjs` (`lazyOnly`) e verificação completa do frontend

**Files:**

- Modify: `web/scripts/check-chunks.mjs`

**Interfaces:**

- Produces: `builderFiles` (todas as telas, subcomponentes, `engine/*.ts`, `messages.pt-BR.ts` — deixando `register.ts` de fora de propósito) + `'src/shared/api/builder.ts'` adicionados a `lazyOnlyFiles`.

- [ ] **Step 1: Atualizar `web/scripts/check-chunks.mjs`** adicionando `builderFiles` e `'src/shared/api/builder.ts'` em `lazyOnlyFiles`.
- [ ] **Step 2: Rodar a suíte completa de verificação do frontend.** Run:
  - `corepack pnpm --dir web typecheck`
  - `corepack pnpm --dir web lint`
  - `corepack pnpm --dir web format:check`
  - `corepack pnpm --dir web test`
  - `corepack pnpm --dir web build`
  - `corepack pnpm --dir web check:chunks` (inicial `<= 200 KB` gzip, lazy `<= 260 KB` gzip, zero offenders em `lazyOnly`)
    Expected: PASS em todos.
- [ ] **Step 3: Commit** `chore(builder): enforce lazy-only chunk budget for builder module`.
