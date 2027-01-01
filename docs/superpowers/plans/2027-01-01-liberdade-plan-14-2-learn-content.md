# Liberdade · Plano 14.2: Central "Aprender" — conteúdo, trilhas, referências e glossário — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** a segunda entrega do Plano 14 (experiência de conteúdo completa da Central "Aprender" em `/mais/aprender/*`).

- Registra o módulo opcional `learn` no frontend (`OPTIONAL` em `boundaries.js`, `moduleCatalog`, `routes.tsx`, `MorePage`, `check-chunks.mjs`) visível para os 4 papéis (`OWNER`, `ADULT`, `YOUTH`, `VIEWER`) e carregado 100% sob demanda.
- Entrega o hub `/mais/aprender` (com destaque primeiro para `mesada-e-jovens` quando `workspace.role === 'YOUTH'`), as **5 trilhas × 5 lições** com checklist prático e botão "Marcar como feita" (com aviso calmo offline, sem fila), as **7 referências oficiais** com `SourceStamp` e data de revisão, e o **glossário pesquisável de 28 termos** com busca instantânea sem acento.
- Integra o catálogo de ajuda (`tour` `learn` de 3 passos, 5 dicas de subtela ≤ 140 chars, `moduleHelp` com `hiddenForYouth: false`, link discreto em `HowItWorksPage` e `helpCoverage.test.ts`).
- Garante conformidade CVM, ausência de substrings de `LOSS` (incluindo `empresta`!) e paridade de slugs com `LearningCatalog.java` por teste automatizado (`learnTexts.test.ts`).

**Architecture:**

- **Cliente HTTP lazy:** `web/src/shared/api/learn.ts` fora do barrel `shared/api/index.ts` (seguindo `shared/api/gamification.ts`).
- **Fronteira isolada:** `'learn'` em `OPTIONAL` (`web/eslint/boundaries.js`) só importa `@/shared` e a si mesmo. `web/src/features/learn/register.ts` (5 linhas) é o único arquivo de `learn` no grafo estático de `routes.tsx`.
- **Roteador interno:** `LearnRoutes.tsx` exporta `learnRoutePaths`, mantendo `helpCoverage.test.ts` e o roteador sincronizados. A rota `/mais/aprender/simuladores/:kind` nasce nesta entrega com estado informativo seguro (preservando `Disclaimer` e `<PageTip id="learn-simulator" />`) e é preenchida com os 4 simuladores interativos na 14.3.
- **Conteúdo estático tipado:** trilhas, referências e glossário vivem em `web/src/features/learn/{tracks,references,glossary}/catalog.ts`, carregados somente nos chunks de `learn`.

**Tech Stack:** o mesmo do repositório (React, react-router, react-query, react-intl, Tailwind CSS, Vitest, Testing Library, MSW, ESLint boundaries, `check-chunks.mjs`). Sem dependências novas.

**Spec:** [Spec do Plano 14](../specs/2026-12-28-liberdade-plan-14-aprender-design.md). Este plano cobre a entrega **14.2** (§5.2 frontend, §5.4, §5.5, §5.7, §5.8 e testes de conteúdo/ajuda/chunks de §7). Os 4 simuladores interativos, gráficos e E2E ficam na 14.3. O spec é a autoridade.

## Pré-requisito de execução

Executar com o Plano **14.1** na `main` (`api/openapi.json` e `web/src/shared/api/schema.ts` já com `ModuleKey` contendo `'learn'` e os endpoints `/v1/workspaces/{ws}/learn/*`). Não alterar nenhum arquivo em `web/src/features/ventures/investments/` nem remover os 7 termos compactos de `HowItWorksPage`.

## Decisões deste plano (D1 a D8)

- **D1. Regra rígida de `LOSS` em todo o texto de usuário:** o regex de `web/src/shared/help/testing/copyRules.ts` (`/perd|perca|resta|expir|quebr|corra|última chance|não deixe|falta/i`) pega substrings como **`empresta`** (`resta`), **`restante`** (`resta`), **`falta`**, **`perda`**. Portanto, **nenhum** texto visível (títulos, lições, checklists, glossário, dicas ou referências) usa essas palavras — o slug canônico `o-que-e-emprestar-dinheiro` fica apenas como identificador técnico, enquanto o título PT-BR diz _"O que é aplicar dinheiro em troca de juros"_.
- **D2. Alinhamento com `ventures/investments/texts.ts` sem importar de `ventures`:** por causa de `boundaries.js`, `learn` não importa nada de `features/ventures`. Os conceitos de `renda-fixa-basico` e os 7 termos compartilhados do glossário (`passkey`, `cdb`, `lciLca`, `cdi`, `ipca`, `selic`, `fgc`) espelham as definições e o limite do FGC com data de revisão explícita (`25/11/2026` ou data reconferida no PR).
- **D3. Paridade de slugs com o backend:** `learnTexts.test.ts` lê `../../../../api/src/main/java/br/com/liberdadefamilia/learn/domain/LearningCatalog.java?raw` (mesmo padrão de `web/src/features/legal/legalTexts.test.ts:2`) e compara os 5 `trackSlug` e 25 `lessonSlug` com `LEARN_TRACKS`.
- **D4. `Disclaimer` fixo onde a spec exige:** presente em `LearnHubPage`, em `TrackPage` apenas quando `slug === 'renda-fixa-basico'` (nas outras 4 trilhas entra nota educativa discreta no rodapé), em `SimulatorsHubPage`, em `SimulatorPage` e em `ReferencesPage`. `GlossaryPage` não usa `Disclaimer` fixo (apenas nota educativa no rodapé).
- **D5. Sem fila offline para progresso:** marcar/desmarcar lição usa chamada direta (`PUT`/`DELETE`). Sem rede (`!useOnline()`), o botão não envia requisição nem mostra erro genérico; exibe aviso calmo `"Sem conexão. Marcar lições como feitas volta com o sinal."`. A leitura de trilhas, referências e glossário funciona normalmente com o chunk em cache.
- **D6. Atalhos internos sensíveis ao papel e módulos:** o link de cada trilha só aparece quando o módulo correspondente está ligado (`useModuleEnabled`) e o papel tem acesso (ex.: `/planejar/orcamento` nunca aparece para `YOUTH`; `/mais/feira` exige `markets` ligado; `/planejar/metas` exige `planning` ligado).
- **D7. Stub limpo para `simuladores/:kind`:** nesta entrega, `SimulatorPlaceholderPage` renderiza `<Disclaimer>`, `<PageTip id="learn-simulator" />`, link de volta a `/mais/aprender/simuladores` e link oficial da Calculadora do Cidadão (BCB), garantindo `helpCoverage.test.ts` 100% verde antes da 14.3 substituir o componente lazy.
- **D8. Invalidação ao vivo sem peso no pacote inicial:** `web/src/shared/live/invalidation.ts` adiciona `'learn-progress': [['learn']]` escrito literalmente (mesmo padrão de `ventures` e `markets`), validado em `invalidation.test.ts` contra `learnKeys.all(ws)`.

## Global Constraints

- **Conformidade CVM:** zero recomendação (`recomend`, `melhor opção`, `ideal para você`, `indicamos`, `garantido` fora do nome oficial do FGC), zero nome de banco/corretora/plataforma/ticker/produto específico, zero promessa de retorno.
- **Ajuda e copy:** todas as dicas e passos de tour ≤ 140 caracteres, ≤ 2 frases e zero `LOSS`; nenhuma tela renderiza `<PageTip>` e `<PageTour>` ao mesmo tempo.
- **Papéis:** todos os 4 papéis acessam `/mais/aprender/*` (sem `NoYouthRoute`).
- **Bundle inicial:** `< 200 KB` gzip em `check:chunks`; nenhum arquivo de `src/features/learn/` (exceto `register.ts`) nem `src/shared/api/learn.ts` entra no pacote inicial.
- **Acessibilidade:** `<dl>` semântico no glossário, headings hierárquicos, links externos sempre `https://`, `target="_blank"`, `rel="noopener noreferrer"`.
- **Idioma:** PT-BR calmo e neutro em gênero em toda a interface e textos; identificadores de código em inglês.

## Review Focus

1. **`YOUTH` vê `mesada-e-jovens` primeiro e não vê atalho de orçamento adulto** (teste na Task 5: `youthSeesAllowanceTrackFirstAndKeepsLearningAccess`).
2. **Alternar lição sem internet mostra aviso calmo sem enfileirar nem disparar erro** (teste na Task 5: `lessonToggleShowsCalmNoticeWhenOffline`).
3. **Busca no glossário ignora acentos e caixa e trata busca sem resultado** (teste na Task 7: `glossarySearchIgnoresAccentsAndCase`).
4. **Todos os textos de `learn` passam CVM, zero `LOSS` (incluindo `empresta`), data do FGC, `https://` e paridade com `LearningCatalog.java`** (teste na Task 4: `learnTextsPassCvmLossFgcAndSlugParity`).
5. **Chunks de `learn` e `shared/api/learn.ts` permanecem fora do pacote inicial** (verificação na Task 8: `learnChunksStayOutOfInitialBundle` via `check:chunks`).

---

### Task 1: Fronteiras (`boundaries.js`), cliente lazy `shared/api/learn.ts`, `live` e mocks MSW

**Files:**

- Modify: `web/eslint/boundaries.js:20-27`
- Modify: `web/eslint/boundaries.test.js`
- Create: `web/src/shared/api/learn.ts` _(não reexportar em `shared/api/index.ts`)_
- Modify: `web/src/shared/live/invalidation.ts`
- Modify: `web/src/shared/live/invalidation.test.ts`
- Modify: `web/src/mocks/data.ts`
- Modify: `web/src/mocks/handlers.ts`

**Interfaces:**

- Consumes: tipos gerados em `web/src/shared/api/schema.ts` (Plano 14.1).
- Produces:
  - `'learn'` em `OPTIONAL` de `web/eslint/boundaries.js`.
  - `learnKeys`:
    - `all: (ws: string) => [...queryKeys.workspace(ws), 'learn'] as const`
    - `progress: (ws: string) => [...learnKeys.all(ws), 'progress'] as const`
    - `prefill: (ws: string) => [...learnKeys.all(ws), 'prefill'] as const`
  - Funções e hooks em `web/src/shared/api/learn.ts`:
    - `type SimulationKind = 'compound' | 'cash-vs-installments' | 'debt-vs-save' | 'reserve-planner'`
    - `getLearnProgress(ws: string)`, `useLearnProgress(ws: string)`
    - `markLessonDone(ws: string, trackSlug: string, lessonSlug: string)`, `useMarkLessonDone(ws: string)` (invalida `learnKeys.progress(ws)` e `gamificationKeys.achievements(ws)`)
    - `unmarkLessonDone(ws: string, trackSlug: string, lessonSlug: string)`, `useUnmarkLessonDone(ws: string)`
    - `getLearnPrefill(ws: string)`, `useLearnPrefill(ws: string)`
    - `runLearnSimulation<K extends SimulationKind>(ws: string, kind: K, body: ...)` e `useRunLearnSimulation(ws: string, kind: K)`
  - `invalidation.ts`: `'learn-progress': [['learn']]` e `'modules'` passa a incluir `['learn']`.
  - MSW: `mockState.learnProgress` e `mockState.learnPrefill` + handlers `GET /learn/progress`, `PUT/DELETE /learn/tracks/:t/lessons/:l`, `GET /learn/prefill`.

- [ ] **Step 1: Escrever os testes:**
  - `boundaries.test.js`: `blocksLearnFromImportingOtherFeatures` (`features/learn/a.ts` importando `@/features/ventures/b`, `@/features/dashboard/EChart` e `@/features/planning/b` → `1`; `@/shared/api/learn` → `0`).
  - `invalidation.test.ts`: `learnProgressInvalidatesLearn` (`invalidationPrefixes('learn-progress')` retorna `[['learn']]` e bate com `learnKeys.all('ws1').slice(2)`).
- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- eslint/boundaries.test.js src/shared/live/invalidation.test.ts`. Expected: FAIL.
- [ ] **Step 3: Implementar** `'learn'` em `boundaries.js`, `shared/api/learn.ts`, `invalidation.ts` e handlers MSW básicos.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(learn): add boundaries, lazy api client and live invalidation`.

### Task 2: Registro do módulo, `MorePage`, `routes.tsx` e `LearnRoutes.tsx`

**Files:**

- Create: `web/src/features/learn/register.ts`
- Create: `web/src/features/learn/messages.pt-BR.ts`
- Create: `web/src/features/learn/LearnRoutes.tsx`
- Modify: `web/src/features/modules/moduleCatalog.ts`
- Modify: `web/src/features/modules/messages.pt-BR.ts`
- Modify: `web/src/app/routes.tsx`
- Modify: `web/src/app/MorePage.tsx`
- Modify: `web/src/app/MorePage.test.tsx` _(ou criar teste cobrindo visibilidade para `YOUTH`)_

**Interfaces:**

- Produces:
  - `register.ts`: `registerModule({ key: 'learn', available: true })` (5 linhas, sem imports extras).
  - `moduleCatalog.ts`: `OPTIONAL_MODULES` inclui `'learn'` após `'markets'`.
  - `modulesMessages`: `'modules.learn': 'Aprender'`, `'modules.learn.description': 'Trilhas curtas, simuladores educativos, glossário e fontes oficiais.'`.
  - `LearnRoutes.tsx`: exporta `learnRoutePaths: readonly string[]` (`['trilhas/:slug', 'simuladores', 'simuladores/:kind', 'referencias', 'glossario']`) e componente `LearnRoutes` usando `useRoutes` + `Suspense` com chunks `lazy` separados para cada tela.
  - `routes.tsx`: `import '@/features/learn/register'` + `<ModuleRoute module="learn">` envolvendo `/mais/aprender/*` (sem `NoYouthRoute`).
  - `MorePage.tsx`: registra `learnMessages` e renderiza link `/mais/aprender` (`learn.nav`) para os **4 papéis** quando `learnOn === true`.

- [ ] **Step 1: Escrever os testes:**
  - `MorePage`: com `learn` ligado, `OWNER` e `YOUTH` veem o link `"Aprender"` apontando para `/mais/aprender`; com `learn` desligado, o link não aparece.
- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- src/app/MorePage.test.tsx`. Expected: FAIL.
- [ ] **Step 3: Implementar** `register.ts`, `messages.pt-BR.ts` (com `'learn.nav': 'Aprender'` e strings base), `LearnRoutes.tsx` (telas reais criadas nas Tasks 5–7), `moduleCatalog`, `modulesMessages`, `routes.tsx` e `MorePage.tsx`.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(learn): wire learn module into catalog, routes and more menu`.

### Task 3: Catálogo de ajuda, `HowItWorksPage` e `helpCoverage.test.ts`

**Files:**

- Modify: `web/src/shared/help/catalog.ts`
- Modify: `web/src/shared/help/messages.pt-BR.ts`
- Modify: `web/src/features/help/messages.pt-BR.ts`
- Modify: `web/src/features/help/HowItWorksPage.tsx`
- Modify: `web/src/app/helpCoverage.test.ts:13-16`
- Modify: `web/src/features/help/HowItWorksPage.test.tsx`

**Interfaces:**

- Produces:
  - `TipId`: adiciona `'learn-track' | 'learn-simulators' | 'learn-simulator' | 'learn-references' | 'learn-glossary'`.
  - `TourId`: adiciona `'learn'`.
  - `tours.learn`:
    1. `{ anchor: 'learn-tracks', messageId: 'tips.tour.learn.tracks' }` → `"Escolha uma trilha curta para aprender no seu ritmo, passo a passo."`
    2. `{ anchor: 'learn-simulators', messageId: 'tips.tour.learn.simulators' }` → `"Use os simuladores para testar cenários com juros, parcelas ou reserva."`
    3. `{ anchor: 'learn-references', messageId: 'tips.tour.learn.references' }` → `"Consulte o glossário e as fontes oficiais sempre que quiser revisar um termo."`
  - `screenTips`:
    - `'learn-track'` (`tips.learnTrack`) → `"Leia cada lição e marque como feita para salvar o seu progresso."`
    - `'learn-simulators'` (`tips.learnSimulators`) → `"Escolha uma conta educativa para testar cenários. Nenhum valor vira lançamento."`
    - `'learn-simulator'` (`tips.learnSimulator`) → `"Os números servem só para simular e entender a conta, não como conselho."`
    - `'learn-references'` (`tips.learnReferences`) → `"Links públicos e gratuitos de órgãos oficiais, com a data em que foram revisados."`
    - `'learn-glossary'` (`tips.learnGlossary`) → `"Digite uma palavra para achar o significado em linguagem simples."`
  - `moduleHelp`: `{ module: 'learn', tour: 'learn', path: '/mais/aprender', titleId: 'help.module.learn.title', hiddenForYouth: false }`.
  - `routeHelp`:
    - `'/mais/aprender': { tour: 'learn' }`
    - `'/mais/aprender/trilhas/:slug': { tip: 'learn-track' }`
    - `'/mais/aprender/simuladores': { tip: 'learn-simulators' }`
    - `'/mais/aprender/simuladores/:kind': { tip: 'learn-simulator' }`
    - `'/mais/aprender/referencias': { tip: 'learn-references' }`
    - `'/mais/aprender/glossario': { tip: 'learn-glossary' }`
  - `howItWorksMessages`: `'help.module.learn.title': 'Aprender'`, `'help.module.learn': 'Trilhas curtas, simuladores educativos, glossário e fontes oficiais, no seu ritmo.'`, `'help.glossary.more': 'Ver glossário completo (28 termos)'`.
  - `HowItWorksPage.tsx`: mantém os 7 termos compactos e, quando `learn` está ligado, mostra um link discreto para `/mais/aprender/glossario` na seção `Palavras`.
  - `helpCoverage.test.ts`: `innerPaths` adiciona `'/mais/aprender': learnRoutePaths`.

- [ ] **Step 1: Escrever o teste** em `HowItWorksPage.test.tsx`:
  - `showsLearnModuleAndGlossaryLinkWhenLearnIsOn` (visível inclusive para `YOUTH`, mantendo os 7 termos originais).
  - `hidesGlossaryLinkWhenLearnIsOff`.
- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- src/shared/help/ src/features/help/`. Expected: FAIL.
- [ ] **Step 3: Implementar** catálogo, mensagens e link em `HowItWorksPage.tsx` (atualizar `helpCoverage.test.ts` agora; `tipsAndToursRendered` fecha verde na Task 7 quando todas as telas renderizarem seus `<PageTip>`/`<PageTour>`).
- [ ] **Step 4: Rodar e ver passar os testes de mensagens e ajuda.** Run: `corepack pnpm --dir web test -- src/shared/help/ src/features/help/`. Expected: PASS (≤ 140 chars, ≤ 2 frases, zero `LOSS`).
- [ ] **Step 5: Commit** `feat(help): add learn tour, screen tips and glossary link`.

### Task 4: Catálogo das 5 trilhas × 5 lições e `learnTexts.test.ts`

**Files:**

- Create: `web/src/features/learn/tracks/catalog.ts`
- Create: `web/src/features/learn/references/catalog.ts`
- Create: `web/src/features/learn/glossary/catalog.ts`
- Create: `web/src/features/learn/learnTexts.test.ts`

**Interfaces:**

- Produces:
  - `LearnTrack`, `LearnLesson`, `LEARN_TRACKS: readonly LearnTrack[]` (5 trilhas × 5 lições com os slugs exatos de §5.5 da spec), `FGC_REVIEWED_ON = '2026-11-25'`, `findTrack(slug)`. Cada lição tem `{ slug, title, summary, paragraphs: readonly string[], checklist: readonly string[], internalLink?: { to: string; label: string; module?: ModuleKey; hideForYouth?: boolean } }`.
  - `OfficialReference`, `REFERENCES_REVIEWED_ON = '2026-12-28'`, `OFFICIAL_REFERENCES: readonly OfficialReference[]` (as 7 URLs exatas de §5.7).
  - `GlossaryEntry`, `GLOSSARY_ENTRIES: readonly GlossaryEntry[]` (os 28 termos exatos de §5.8), `normalizeSearchText(value: string): string` e `filterGlossary(entries, query)`.
  - Atalhos internos das trilhas (D6):
    - `organizar-o-mes` → `/planejar/orcamento` (`module: 'planning'`, `hideForYouth: true`)
    - `reserva-de-emergencia` → `/mais/aprender/simuladores/reserve-planner`
    - `economizar-na-feira` → `/mais/feira` (`module: 'markets'`)
    - `renda-fixa-basico` → `/mais/aprender/simuladores/compound`
    - `mesada-e-jovens` → `/planejar/metas` (`module: 'planning'`)

- [ ] **Step 1: Escrever `learnTexts.test.ts`** cobrindo **todos** os catálogos (espelhando `ventures/investments/texts.test.ts` e importando `LOSS` de `shared/help/testing/copyRules.ts`):

| Teste                                           | Afirma                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                              |
| ----------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `learnTextsPassCvmLossFgcAndSlugParity`         | lê todos os textos de trilhas, referências e glossário: zero palavras de recomendação (`/recomend/i`, `/melhor opção/i`, `/ideal para você/i`, `/indicamos/i`, `/garantido/i` fora de `Fundo Garantidor de Créditos`), zero `LOSS` (bloqueia `empresta`, `restante`, `falta`, `perda`), zero nomes próprios fora da allowlist oficial (`FGC`, `CDB`, `LCI`, `LCA`, `CDI`, `Selic`, `IPCA`, `Tesouro`, `Direto`, `Banco`, `Central`, `CVM`, `B3`, `Imposto`, `Renda`, `IR`, `MEI`, `CNPJ`, `TED`, `CET`, `IOF`, `Passkey`, `PIN`, `Consumidor`, `Receita`, `Federal`, `Calculadora`, `Cidadão`, `Brasil`, `Brasileiro` + nomes completos das siglas) |
| `slugsMatchBackendLearningCatalog`              | lê `LearningCatalog.java?raw` (D3) e afirma igualdade exata dos 5 `trackSlug` e 25 `lessonSlug` na mesma ordem                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                      |
| `acronymsExplainedOnFirstUseInFixedIncomeTrack` | `FGC`, `CDB`, `LCI`, `LCA`, `CDI`, `IPCA` e `Selic` explicados na primeira ocorrência em `renda-fixa-basico`                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                        |
| `fgcCitesItsReviewDate`                         | `renda-fixa-basico` (`protecao-do-fgc`) e o termo `fgc` do glossário citam `R$ 250 mil`, `R$ 1 milhão` e a data `dd/mm/aaaa` de `FGC_REVIEWED_ON`                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                   |
| `referencesUseHttpsAndHaveDescriptions`         | exatamente 7 referências, todas `https://`, título e descrição não vazios                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                           |
| `glossaryHas28UniqueEntries`                    | `GLOSSARY_ENTRIES.length === 28`, ids únicos, e os 7 termos base (`passkey`, `cdb`, `lci-lca`, `cdi`, `ipca`, `selic`, `fgc`) presentes                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                             |

- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- src/features/learn/learnTexts.test.ts`. Expected: FAIL.
- [ ] **Step 3: Escrever os 3 catálogos** (texto PT-BR curto, leitura ≤ 2 min por lição, gênero neutro, CVM-safe, **zero** substrings de `LOSS` — D1). No `references/catalog.ts`, conferir HTTP 200 dos 7 links durante a execução da Task 6 e atualizar `REFERENCES_REVIEWED_ON` se algum caminho tiver mudado.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(learn): add tracks, official references and 28-term glossary catalogs`.

### Task 5: `LearnHubPage` e `TrackPage`

**Files:**

- Create: `web/src/features/learn/LearnHubPage.tsx`
- Create: `web/src/features/learn/TrackPage.tsx`
- Modify: `web/src/features/learn/messages.pt-BR.ts`
- Test: `web/src/features/learn/LearnHubPage.test.tsx`
- Test: `web/src/features/learn/TrackPage.test.tsx`

**Interfaces:**

- Consumes: `LEARN_TRACKS`, `findTrack` (Task 4), `useLearnProgress`, `useMarkLessonDone`, `useUnmarkLessonDone` (Task 1), `useCurrentWorkspace`, `useModuleEnabled`, `useOnline`, `Disclaimer`, `PageTour`, `PageTip`.
- Produces:
  - `LearnHubPage`: `<Disclaimer>` fixo (`"Conteúdo educativo. Não é recomendação de investimento."`), resumo calmo de progresso (`X de 25 lições feitas`), seção `[data-tour="learn-tracks"]` com os 5 cartões (reordenados com `mesada-e-jovens` em 1º quando `workspace?.role === 'YOUTH'`), atalho `[data-tour="learn-simulators"]` → `/mais/aprender/simuladores`, atalhos `[data-tour="learn-references"]` → `/mais/aprender/referencias` e `/mais/aprender/glossario`, e `<PageTour id="learn" />` (sem `<PageTip>`).
  - `TrackPage`: lê `:slug` (se desconhecido, exibe estado amigável com link de volta a `/mais/aprender`). `<Disclaimer>` fixo quando `slug === 'renda-fixa-basico'` (nota educativa no rodapé nas demais, D4). Lista as 5 lições com texto, checklist prático, atalho interno opcional respeitando `useModuleEnabled` e `hideForYouth` (D6), botão "Marcar como feita" / "Feita" (com aviso calmo offline, D5) e `<PageTip id="learn-track" />` (sem `<PageTour>`).

- [ ] **Step 1: Escrever os testes:**

| Teste                                                                  | Afirma                                                                                                                                                 |
| ---------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `LearnHubPage.youthSeesAllowanceTrackFirstAndKeepsLearningAccess`      | para `YOUTH`, primeiro cartão de trilha é `Mesada e meu primeiro dinheiro`; para `OWNER`, é `Organizar o mês sem aperto` e `Mesada` fica na 5ª posição |
| `LearnHubPage.rendersDisclaimerTourAnchorsAndProgress`                 | exibe `Disclaimer`, `3 de 25 lições feitas` (via MSW), os 3 `data-tour` e links para simuladores, referências e glossário                              |
| `TrackPage.togglesLessonProgressOnline`                                | clicar em "Marcar como feita" envia `PUT` e muda para "Feita"; clicar novamente envia `DELETE`                                                         |
| `TrackPage.lessonToggleShowsCalmNoticeWhenOffline`                     | com `online = false`, clicar não envia `PUT`/`DELETE` e exibe `"Sem conexão. Marcar lições como feitas volta com o sinal."`                            |
| `TrackPage.showsDisclaimerOnlyOnFixedIncomeAndHidesAdultLinksForYouth` | `renda-fixa-basico` tem `[role="note"]` fixo no topo; `organizar-o-mes` omite `/planejar/orcamento` para `YOUTH`                                       |

- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- src/features/learn/LearnHubPage.test.tsx src/features/learn/TrackPage.test.tsx`. Expected: FAIL.
- [ ] **Step 3: Implementar** `LearnHubPage` e `TrackPage`.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(learn): add hub and track pages with offline-safe progress toggle`.

### Task 6: `ReferencesPage` (7 fontes oficiais)

**Files:**

- Create: `web/src/features/learn/ReferencesPage.tsx`
- Test: `web/src/features/learn/ReferencesPage.test.tsx`

**Interfaces:**

- Consumes: `OFFICIAL_REFERENCES`, `REFERENCES_REVIEWED_ON` (Task 4), `Disclaimer`, `SourceStamp`, `PageTip`.
- Produces:
  - `ReferencesPage`: `<Disclaimer>` fixo, `<PageTip id="learn-references" />`, lista das 7 fontes oficiais agrupadas/identificadas por categoria, cada uma com link externo `https://` (`target="_blank"`, `rel="noopener noreferrer"`), descrição curta e `<SourceStamp source={ref.source} url={ref.url} updatedAt={`${REFERENCES_REVIEWED_ON}T12:00:00Z`} stale={false} />`.

- [ ] **Step 1: Escrever o teste** em `ReferencesPage.test.tsx`:
  - `rendersAllSevenOfficialLinksWithDisclaimerAndSourceStamp`: verifica `Disclaimer`, as 7 URLs `https://` com `target="_blank"` e `rel="noopener noreferrer"`, e a data de revisão exibida.
- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- src/features/learn/ReferencesPage.test.tsx`. Expected: FAIL.
- [ ] **Step 3: Conferir HTTP 200** das 7 URLs públicas (atualizar `REFERENCES_REVIEWED_ON` se necessário) e implementar `ReferencesPage.tsx`.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(learn): add official references page with source stamps`.

### Task 7: `GlossaryPage` (28 termos) e `SimulatorsHubPage` / stub de `:kind`

**Files:**

- Create: `web/src/features/learn/GlossaryPage.tsx`
- Create: `web/src/features/learn/SimulatorsHubPage.tsx`
- Create: `web/src/features/learn/SimulatorPlaceholderPage.tsx` _(substituído na 14.3 por `SimulatorPage.tsx`)_
- Test: `web/src/features/learn/GlossaryPage.test.tsx`
- Test: `web/src/features/learn/SimulatorsHubPage.test.tsx`

**Interfaces:**

- Consumes: `GLOSSARY_ENTRIES`, `filterGlossary` (Task 4), `Disclaimer`, `PageTip`.
- Produces:
  - `GlossaryPage`: campo de busca rotulado (`input type="search"`), contagem discreta de termos exibidos, `<dl>` semântico, nota educativa no rodapé (sem `Disclaimer` fixo, D4), estado vazio amigável (`"Nenhum termo encontrado para esta busca."`), `<PageTip id="learn-glossary" />`.
  - `SimulatorsHubPage`: `<Disclaimer>` fixo, `<PageTip id="learn-simulators" />`, cartões para os 4 simuladores (`compound`, `cash-vs-installments`, `debt-vs-save`, `reserve-planner`).
  - `SimulatorPlaceholderPage`: `<Disclaimer>` fixo, `<PageTip id="learn-simulator" />`, aviso calmo e link oficial da Calculadora do Cidadão (D7).

- [ ] **Step 1: Escrever os testes:**

| Teste                                                 | Afirma                                                                                                                                                                                                                                            |
| ----------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `GlossaryPage.glossarySearchIgnoresAccentsAndCase`    | abre com 28 `<dt>`; digitar `"credito"` filtra `"FGC"` / `"LCI e LCA"` / `"Rotativo do cartão"`; digitar `"liquidez"` mostra `"Liquidez"`; digitar `"IPCA"` mostra `"IPCA"`; digitar `"xyzzy"` exibe `"Nenhum termo encontrado para esta busca."` |
| `GlossaryPage.hasNoFixedDisclaimer`                   | não renderiza `[role="note"]` sticky no topo, mas mostra nota educativa no rodapé                                                                                                                                                                 |
| `SimulatorsHubPage.listsFourSimulatorsWithDisclaimer` | exibe `Disclaimer` fixo e links para os 4 `/mais/aprender/simuladores/*`                                                                                                                                                                          |

- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- src/features/learn/GlossaryPage.test.tsx src/features/learn/SimulatorsHubPage.test.tsx`. Expected: FAIL.
- [ ] **Step 3: Implementar** `GlossaryPage`, `SimulatorsHubPage` e `SimulatorPlaceholderPage`.
- [ ] **Step 4: Rodar e ver passar (incluindo `helpCoverage.test.ts`).** Run: `corepack pnpm --dir web test -- src/features/learn/ src/app/helpCoverage.test.ts`. Expected: PASS.
- [ ] **Step 5: Commit** `feat(learn): add searchable glossary and simulators entry screens`.

### Task 8: `check-chunks.mjs` (`lazyOnly`) e verificação completa

**Files:**

- Modify: `web/scripts/check-chunks.mjs`

**Interfaces:**

- Produces: `learnFiles` (todas as telas/catálogos de `src/features/learn/`, deixando `register.ts` de fora de propósito) + `'src/shared/api/learn.ts'` na lista `lazyOnly`.

- [ ] **Step 1: Atualizar `web/scripts/check-chunks.mjs`** adicionando `learnFiles` e `'src/shared/api/learn.ts'` a `lazyOnly`.
- [ ] **Step 2: Rodar a suíte completa de verificação do frontend.** Run:
  - `corepack pnpm --dir web typecheck`
  - `corepack pnpm --dir web lint`
  - `corepack pnpm --dir web format:check`
  - `corepack pnpm --dir web test`
  - `corepack pnpm --dir web build`
  - `corepack pnpm --dir web check:chunks` (`learnChunksStayOutOfInitialBundle`: zero offenders, inicial `< 200 KB` gzip)
    Expected: PASS em todos.
- [ ] **Step 3: Commit** `chore(learn): enforce lazy-only chunk budget for learn module`.
