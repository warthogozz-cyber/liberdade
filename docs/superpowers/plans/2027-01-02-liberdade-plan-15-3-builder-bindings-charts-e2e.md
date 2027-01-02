# Liberdade · Plano 15.3: Construtor — variáveis conectadas, gráficos acessíveis e E2E — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** a terceira e última entrega do Plano 15 (variáveis conectadas somente-leitura com gate `FAMILY`, gráfico opcional acessível via `shared/ui/EChart.tsx` e cobertura E2E/WCAG 2.2 AA em desktop e mobile).

- Amplia o módulo `builder` para resolver **8 fontes somente-leitura** via interfaces mínimas Spring Modulith (sem jamais acessar tabelas internas): indicadores oficiais (`SELIC_TARGET`, `CDI`, `IPCA_12M` via `IndicatorRates` e `InflationReference`), agregados de `ledger` (`LEDGER_MONTH_INCOME`, `LEDGER_MONTH_EXPENSE`, `LEDGER_ACTIVE_BALANCE` via `LedgerFigures`) e reserva de `planning` (`PLANNING_RESERVE_BALANCE`, `PLANNING_RESERVE_MONTHLY_COST` via `ReserveSnapshotProvider`).
- Aplica o gate do plano `FAMILY` para criar/editar/atualizar variáveis conectadas (tudo aberto enquanto a cobrança estiver desligada, e downgrade preservando o último snapshot em modo leitura), persistindo o snapshot no quadro para funcionamento **100% offline**.
- Exibe obrigatoriamente `<SourceStamp>` e `<Disclaimer>` CVM sempre que um quadro usa indicador oficial conectado.
- Entrega a seção de **gráfico opcional** (`NONE`, `BAR`, `LINE`, `PIE`) usando [`web/src/shared/ui/EChart.tsx`](../../../web/src/shared/ui/EChart.tsx) (fora do barrel `shared/ui/index.ts`) com `aria-hidden="true"` + tabela HTML equivalente acessível (`<caption>`, `<th scope="col">`).
- Valida todos os fluxos ponta a ponta em Playwright (`web/e2e/builder.spec.ts`, desktop e mobile 375 px) e conformidade `axe-core` WCAG 2.2 AA nos temas claro e escuro (`web/e2e/a11y.spec.ts`).

**Architecture:**

- **Backend (`builder` + extensão mínima de `ledger`):**
  - `LedgerFigures` ganha apenas `BigDecimal confirmedIncomeTotal(UUID workspaceId, LocalDate from, LocalDate to)` implementado em `JdbcLedgerFigures`.
  - `builder/package-info.java` passa de `{"workspace", "billing", "shared"}` para `{"workspace", "billing", "indicators", "ledger", "planning", "shared"}` (zero ciclos em `ApplicationModulesTest`).
  - `BuilderBindingResolver` resolve as 8 fontes, respeita `Modules.isEnabled` e `Plans`, e preenche `BindingSnapshot(value, referenceDate, sourceName, sourceUrl, updatedAt, stale, unavailable)`.
  - Zero nova migração Flyway: `builder_boards.definition jsonb` (`V70__builder.sql`) já comporta `binding` e `chart` desde a `15.1`.
- **Frontend (`web/src/features/builder/`):**
  - `ConnectedVariablePicker.tsx`: seleciona fonte conectável, exibe estado (`AVAILABLE`, `MODULE_OFF`, `PLAN_REQUIRED`, `NO_DATA`), `<SourceStamp>` para indicadores oficiais e data do último snapshot quando offline.
  - `chartOptions.ts` (puro, sem import runtime de `echarts`, paleta de contraste ≥ 3:1 nos dois temas) + `BoardChartSection.tsx` (configuração de gráfico + `<EChart>` lazy + tabela HTML equivalente acessível).
  - `web/e2e/builder.spec.ts` e `web/e2e/a11y.spec.ts` exercitam o backend real com desktop (`chromium`) e mobile (`mobile-chrome` / `mobile-safari`).

**Tech Stack:** o mesmo do repositório (Java 25, Spring Modulith, JdbcClient, React 19, `echarts` via `shared/ui/EChart.tsx`, Vitest, Testing Library, MSW, Playwright, `@axe-core/playwright`). Sem dependências novas.

**Spec:** [Spec do Plano 15](../specs/2027-01-02-liberdade-plan-15-construtor-design.md). Este plano cobre a entrega **15.3** (§5.2 contratos `15.3`, §5.7, visualização com `EChart` em §5.8 e E2E/axe de §7). O spec é a autoridade.

## Pré-requisito de execução

Executar com os Planos **15.1** e **15.2** na `main`. Confirmar que `web/src/shared/ui/EChart.tsx` permanece fora do barrel `shared/ui/index.ts` e listado em `lazyOnlyFiles` em `web/scripts/check-chunks.mjs`.

## Decisões deste plano (D1 a D7)

- **D1. Zero SQL cruzado entre módulos:** `builder` lê exclusivamente pelas interfaces públicas `IndicatorRates`, `InflationReference` (`indicators`), `LedgerFigures` (`ledger`) e `ReserveSnapshotProvider` (`planning`). `ApplicationModulesTest` garante a integridade da fronteira.
- **D2. Gate `FAMILY` com cobrança desligada aberta e downgrade gentil:** criar ou alterar uma variável para `mode = CONNECTED` ou chamar `POST /boards/{id}/refresh-bindings` exige `!plans.legalSetEnabled() || plans.current(workspaceId).key() == PlanKey.FAMILY` (caso contrário `403 plan.required`). Em downgrade de `FAMILY` → `FREE`, `PUT /boards/{id}` **permite** salvar outras edições do quadro desde que bindings já existentes não sejam criados nem trocados de fonte, preservando seus snapshots em modo leitura (ou convertendo-os para `MANUAL`).
- **D3. Snapshot persistido para uso 100% offline:** cada variável conectada salva `binding.snapshot` dentro de `definition jsonb`. Sem rede, o avaliador TS calcula normalmente usando `binding.snapshot.value` (ou `fallbackValue`), exibe `"Último valor salvo em dd/mm/aaaa"` e desabilita o botão `"Atualizar valores conectados"` com aviso calmo.
- **D4. Degradação graciosa com módulos desligados ou sem dados:** se `ModuleKey.INDICATORS` ou `ModuleKey.PLANNING` estiver desligado (ou sem dado coletado), o resolver **nunca** derruba o quadro: mantém o último `snapshot.value` com `unavailable = true` (ou usa `fallbackValue` se nunca houve snapshot), explicando de forma calma o motivo na interface.
- **D5. Conformidade CVM obrigatória com indicadores oficiais:** quando qualquer variável do quadro usa `INDICATOR_SELIC_TARGET`, `INDICATOR_CDI` ou `INDICATOR_IPCA_12M`, a tela exibe `<Disclaimer>` fixo no topo (`"Conteúdo educativo. Não é recomendação de investimento."`) e `<SourceStamp>` ao lado da variável (com badge `desatualizado` quando `stale === true`).
- **D6. Gráfico acessível sem importar `features/dashboard`:** `builder/chartOptions.ts` declara paleta local verificada com contraste ≥ 3:1 sobre `#ffffff` e `#12303a` (`#009689`, `#3080ff`, `#f54900`, `#7c3aed`) e importa `EChart` apenas de `@/shared/ui/EChart`. Todo gráfico tem `aria-hidden="true"` (próprio `EChart`) e tabela HTML equivalente (`<table>` com `<caption>` e `<th scope="col">`) sempre disponível para leitores de tela e teclado.
- **D7. `YOUTH` segue 100% bloqueado:** os novos endpoints `/bindings/sources` e `/boards/{id}/refresh-bindings` usam `@WorkspaceScoped(allow = {OWNER, ADULT, VIEWER})` e `{OWNER, ADULT}` respectivamente (`403` para `YOUTH`), e o `ReserveSnapshotProvider` mantém sua guarda interna para `YOUTH`.

## Global Constraints

- **Proteção ao Jovem (US-10):** `YOUTH` recebe `403` em todos os endpoints novos e continua bloqueado pela `<NoYouthRoute>` e SSE `NoYouth`.
- **Conformidade CVM:** `<Disclaimer>` + `<SourceStamp>` presentes em qualquer quadro com indicador oficial conectado; zero recomendação ou promessa de retorno.
- **Zero `LOSS`:** todas as mensagens novas (incluindo avisos de snapshot offline, módulo desligado e plano Família) passam por `builderTexts.test.ts`.
- **Bundle:** `check:chunks` `<= 200 KB` inicial e `<= 260 KB` por chunk lazy (gzip); `EChart.tsx` e todos os arquivos de `builder` permanecem em `lazyOnlyFiles`.
- **WCAG 2.2 AA:** `axe-core` com zero violações nos temas claro e escuro, em desktop e mobile (375 px).
- **Idioma:** PT-BR calmo e neutro em gênero na interface; identificadores de código em inglês.

## Review Focus

1. **Zero ciclo no Spring Modulith após conectar `indicators`, `ledger` e `planning`** (teste na Task 1: `ApplicationModulesTest`).
2. **Gate `FAMILY` bloqueia criação/refresh de bindings no `FREE` com cobrança ligada, libera com cobrança desligada e preserva snapshot em downgrade** (teste na Task 2: `freePlanBlocksNewBindingsWhenBillingOnAndPreservesExistingOnDowngrade`).
3. **Quadro com indicador oficial conectado exibe `<SourceStamp>` (com `stale`) e `<Disclaimer>` CVM, e recalcula 100% offline usando o último snapshot** (testes na Task 4: `officialIndicatorBindingShowsSourceStampAndDisclaimerAndWorksOffline`).
4. **Gráfico `<EChart>` tem `aria-hidden="true"` e tabela HTML equivalente acessível; `EChart` continua fora do bundle inicial** (testes na Task 5 e `check:chunks`).
5. **E2E Playwright valida desktop + mobile 375 px, modo "e se?" do `VIEWER`, bloqueio total do `YOUTH` e `axe-core` claro/escuro** (Task 6).

---

### Task 1: Estender `LedgerFigures` (`confirmedIncomeTotal`) e atualizar `builder/package-info.java`

**Files:**

- Modify: `api/src/main/java/br/com/liberdadefamilia/ledger/LedgerFigures.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/ledger/internal/JdbcLedgerFigures.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/builder/package-info.java`
- Modify: `api/src/test/java/br/com/liberdadefamilia/ledger/LedgerFiguresIT.java` _(ou criar teste dedicado se o nome diferir)_

**Interfaces:**

- Produces:
  - `LedgerFigures.confirmedIncomeTotal(UUID workspaceId, LocalDate from, LocalDate to) → BigDecimal` (soma `amount` de transações `kind = 'INCOME'`, `status = 'CONFIRMED'`, `deleted_at IS NULL`, `occurred_on BETWEEN :from AND :to`; retorna `BigDecimal.ZERO` quando não há receitas).
  - `builder/package-info.java`: `@ApplicationModule(allowedDependencies = {"workspace", "billing", "indicators", "ledger", "planning", "shared"})`.

- [ ] **Step 1: Escrever os testes:**
  - `confirmedIncomeTotalSumsOnlyConfirmedNonDeletedIncomesInPeriod`: inclui receitas confirmadas no período, ignora gastos, transferências, receitas planejadas (`PLANNED`), excluídas (`deleted_at IS NOT NULL`) e de outro mês/família; retorna `0` quando vazio.
- [ ] **Step 2: Rodar e ver falhar.** Run (em `api/`): `./gradlew test --tests '*LedgerFigures*' --tests '*ApplicationModulesTest'`. Expected: FAIL.
- [ ] **Step 3: Implementar** `confirmedIncomeTotal` em `LedgerFigures` / `JdbcLedgerFigures` e atualizar `builder/package-info.java`.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS (zero ciclos Modulith).
- [ ] **Step 5: Commit** `feat(ledger,builder): expose confirmedIncomeTotal and wire read-only builder module deps`.

### Task 2: `BuilderBindingResolver`, `/bindings/sources`, `/refresh-bindings` e gate `FAMILY`

**Files:**

- Create: `api/src/main/java/br/com/liberdadefamilia/builder/internal/BuilderBindingResolver.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/builder/internal/BuilderBoardService.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/builder/internal/BuilderController.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/builder/internal/BuilderViews.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/builder/BuilderBindingsIT.java`
- Modify: `api/src/test/java/br/com/liberdadefamilia/RoleMatrixIT.java`

**Interfaces:**

- Consumes: `IndicatorRates`, `InflationReference`, `LedgerFigures`, `ReserveSnapshotProvider`, `Modules`, `Plans`, `Clock`.
- Produces:
  - `GET /v1/workspaces/{ws}/builder/bindings/sources` (`@RequiresModule(ModuleKey.BUILDER)`, `@WorkspaceScoped(allow = {OWNER, ADULT, VIEWER})`) → `BindingSourcesView(boolean planAllowed, List<BindingSourceItem> sources)` onde cada item traz `source`, `type`, `status` (`AVAILABLE | MODULE_OFF | PLAN_REQUIRED | NO_DATA`), `value`, `referenceDate`, `sourceName`, `sourceUrl`, `updatedAt`, `stale`.
  - `POST /v1/workspaces/{ws}/builder/boards/{id}/refresh-bindings` (`@RequiresModule(ModuleKey.BUILDER)`, `@WorkspaceScoped(allow = {OWNER, ADULT})`) → `200 BoardDetailView` (checa gate `FAMILY` / cobrança OFF lançando `br.com.liberdadefamilia.billing.PlanRequiredException` — `403 plan.required` —, atualiza `binding.snapshot` de todas as variáveis `CONNECTED`, incrementa `version`, publica `BuilderBoardChanged`).
  - `POST /boards` e `PUT /boards/{id}`: removem a rejeição temporária `422 builder.binding-not-supported` da `15.1`, passam a resolver snapshots iniciais para variáveis `CONNECTED` quando plano permitido, bloqueiam criação/troca de bindings no `FREE` com cobrança ligada reutilizando `PlanRequiredException` (`403 plan.required`) e preservam bindings existentes intocados durante downgrade (`FAMILY` → `FREE`) (D2, D4).

- [ ] **Step 1: Escrever os testes de integração** em `BuilderBindingsIT`:

| Teste                                                                   | Afirma                                                                                                                                                                                                                                                                         |
| ----------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `resolvesAllEightSourcesWhenModulesOnAndFamilyOpen`                     | com indicadores semeados, receitas/gastos/saldo no `ledger` e reserva em `planning`, `GET /bindings/sources` e `POST /refresh-bindings` preenchem as 8 fontes com valores exatos em `BigDecimal`, `SourceStamp` e `hasOfficialIndicators = true`                               |
| `freePlanBlocksNewBindingsWhenBillingOnAndPreservesExistingOnDowngrade` | cobrança ON + `FREE`: criar/editar binding ou chamar `/refresh-bindings` → `403 plan.required`; com quadro já contendo binding de quando era `FAMILY`, editar título ou variáveis manuais continua funcionando (`200`) preservando o último snapshot; cobrança OFF libera tudo |
| `degradesGracefullyWhenIndicatorsOrPlanningModuleIsOff`                 | desligar `indicators` ou `planning` devolve `status = MODULE_OFF` em `/bindings/sources` e, no refresh, preserva último snapshot com `unavailable = true` sem erro 500                                                                                                         |
| `youthGets403AndViewerCannotRefreshBindings`                            | `YOUTH` recebe `403` em `/bindings/sources` e `/refresh-bindings`; `VIEWER` lê `/bindings/sources` (`200`) e recebe `403` em `/refresh-bindings`                                                                                                                               |

- [ ] **Step 2: Rodar e ver falhar.** Run (em `api/`): `./gradlew test --tests '*BuilderBindingsIT' --tests '*RoleMatrixIT'`. Expected: FAIL.
- [ ] **Step 3: Implementar** `BuilderBindingResolver` e ligar em `BuilderBoardService` e `BuilderController`.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando + `./gradlew test --tests '*Builder*'`. Expected: PASS.
- [ ] **Step 5: Commit** `feat(builder): resolve read-only indicator, ledger and planning bindings with family gate`.

### Task 3: Atualizar OpenAPI (`openapi.json`), `schema.ts`, `shared/api/builder.ts` e MSW

**Files:**

- Modify: `api/src/main/java/br/com/liberdadefamilia/builder/internal/BuilderOpenApiConfig.java` _(se houver novas refs nullable em `BindingSourcesView`)_
- Modify: `api/openapi.json` _(regerado)_
- Modify: `web/src/shared/api/schema.ts` _(regerado)_
- Modify: `web/src/shared/api/builder.ts` _(adicionar `useBuilderBindingSources` e `useRefreshBoardBindings`)_
- Modify: `web/src/shared/live/invalidation.ts`, `web/src/shared/live/invalidation.test.ts` _(adicionar `builderBindingSources = ['builder', 'binding-sources']` em `transaction`, `account` e `reserve`, espelhando `learnPrefill`)_
- Modify: `web/src/mocks/data.ts`, `web/src/mocks/handlers.ts`

**Interfaces:**

- Produces:
  - `builderKeys.bindingSources: (ws: string) => [...builderKeys.all(ws), 'binding-sources'] as const`.
  - `useBuilderBindingSources(ws: string)` e `useRefreshBoardBindings(ws: string, id: string)` em `web/src/shared/api/builder.ts`.
  - `invalidation.ts`: `transaction`, `account` e `reserve` invalidam `['builder', 'binding-sources']` para manter o catálogo de agregados de `ledger`/`planning` atualizado ao vivo (e `modules` já invalida `['builder']`).
  - Handlers MSW para `GET /builder/bindings/sources` e `POST /builder/boards/:id/refresh-bindings`.

- [ ] **Step 1: Regerar OpenAPI e tipos.** Run: `UPDATE_OPENAPI=true ./gradlew test --rerun --tests '*OpenApiDriftIT'` (em `api/`), depois `corepack pnpm --dir web gen:api`.
- [ ] **Step 2: Adicionar hooks e handlers MSW** em `shared/api/builder.ts` e `mocks/`.
- [ ] **Step 3: Validar.** Run: `./gradlew build` (em `api/`) e `corepack pnpm --dir web typecheck`. Expected: PASS.
- [ ] **Step 4: Commit** `chore(builder): sync openapi and web api client for connected bindings`.

### Task 4: UI de variáveis conectadas (`SourceStamp`, `Disclaimer` CVM e snapshot offline)

**Files:**

- Create: `web/src/features/builder/ConnectedVariablePicker.tsx`
- Modify: `web/src/features/builder/VariablesSection.tsx`
- Modify: `web/src/features/builder/BoardPage.tsx`
- Modify: `web/src/features/builder/messages.pt-BR.ts`
- Test: `web/src/features/builder/ConnectedVariablePicker.test.tsx`
- Modify: `web/src/features/builder/BoardPage.test.tsx`

**Interfaces:**

- Consumes: `useBuilderBindingSources`, `useRefreshBoardBindings`, `SourceStamp`, `Disclaimer`, `useOnline`.
- Produces:
  - `ConnectedVariablePicker`: permite a `OWNER`/`ADULT` conectar uma variável a uma das 8 fontes (quando `planAllowed === true`, ou mostra aviso calmo `"Disponível no plano Família"` apontando para `/mais/plano` sem urgência), configurar `fallbackValue` opcional ou desconectar para valor manual.
  - Em `VariablesSection` / `BoardPage`:
    - Exibe `<SourceStamp>` (com `stale`) para variáveis conectadas a `INDICATOR_SELIC_TARGET`, `INDICATOR_CDI`, `INDICATOR_IPCA_12M`, e selo discreto `"Último valor salvo em dd/mm/aaaa"` para agregados de `ledger`/`planning` ou quando offline (D3, D5).
    - Exibe `<Disclaimer>` fixo no topo sempre que `evaluated.hasOfficialIndicators === true` (D5).
    - Botão `"Atualizar valores conectados"` (`OWNER`/`ADULT`, desabilitado com aviso calmo offline).

- [ ] **Step 1: Escrever os testes:**

| Teste                                                                  | Afirma                                                                                                                                                                                                                                                                                                            |
| ---------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `officialIndicatorBindingShowsSourceStampAndDisclaimerAndWorksOffline` | quadro com variável conectada a `INDICATOR_SELIC_TARGET` (`stale: true`) renderiza `<Disclaimer>` fixo, `<SourceStamp>` com `"Banco Central do Brasil"` e badge `desatualizado`; com `online = false`, recalcula usando `binding.snapshot.value`, exibe data do último snapshot e desabilita o botão de atualizar |
| `freePlanShowsCalmFamilyNoticeWithoutUrgency`                          | quando `planAllowed === false`, o seletor mostra mensagem calma com link para `/mais/plano`, sem `LOSS`, e permite manter ou converter um binding existente para manual                                                                                                                                           |

- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- src/features/builder/`. Expected: FAIL.
- [ ] **Step 3: Implementar** `ConnectedVariablePicker` e integrar em `VariablesSection`, `BoardPage` e `messages.pt-BR.ts`.
- [ ] **Step 4: Rodar e ver passar (incluindo `builderTexts.test.ts`).** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(builder): add connected variables ui with source stamps, cvm disclaimer and offline snapshot`.

### Task 5: Gráfico opcional acessível (`shared/ui/EChart.tsx` + tabela HTML equivalente) e `check-chunks.mjs`

**Files:**

- Create: `web/src/features/builder/chartOptions.ts`
- Create: `web/src/features/builder/BoardChartSection.tsx`
- Modify: `web/src/features/builder/BoardPage.tsx`
- Modify: `web/scripts/check-chunks.mjs` _(incluir `ConnectedVariablePicker.tsx`, `BoardChartSection.tsx` e `chartOptions.ts` em `builderFiles`)_
- Test: `web/src/features/builder/chartOptions.test.ts`
- Test: `web/src/features/builder/BoardChartSection.test.tsx`

**Interfaces:**

- Consumes: `EChart` (`@/shared/ui/EChart`, fora do barrel), `formatDisplayValue`, `prefersReducedMotion`.
- Produces:
  - `buildBoardChartOption(chart, table, evaluatedTable, textColor, animate)`: função pura (zero import runtime de `echarts`) suportando `BAR`, `LINE` e `PIE` sobre qualquer tabela do quadro, com paleta local de contraste ≥ 3:1 (`#009689`, `#3080ff`, `#f54900`, `#7c3aed`) e `animation: false` quando `animate === false` (D6).
  - `BoardChartSection`:
    - Permite a `OWNER`/`ADULT` ativar/desativar e escolher `type` (`NONE`, `BAR`, `LINE`, `PIE`), título, tabela, coluna de rótulo e coluna numérica/fórmula;
    - Renderiza `<EChart option={...} height={240} />` (com `aria-hidden="true"` e `data-chart=""`) acompanhado de `<table>` HTML equivalente (`<caption>`, `<th scope="col">`, valores formatados via `formatDisplayValue`, nunca escondida de leitores de tela);
    - Quando `type === 'NONE'` ou sem pontos numéricos válidos, exibe estado vazio limpo sem renderizar gráfico quebrado.

- [ ] **Step 1: Escrever os testes:**
  - `chartOptions.test.ts`: testa `BAR`, `LINE` e `PIE`, cores da paleta acessível, ignorando linhas com erro de fórmula sem lançar exceção, e `animation: false`.
  - `BoardChartSection.test.tsx`: afirma `[data-chart][aria-hidden="true"]`, `<table>` com `<caption>` e `<th scope="col">` exibindo os mesmos valores do gráfico, e omissão de controles de edição para `VIEWER`.
- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- src/features/builder/`. Expected: FAIL.
- [ ] **Step 3: Implementar** `chartOptions.ts`, `BoardChartSection.tsx`, integrar em `BoardPage.tsx` e atualizar `web/scripts/check-chunks.mjs`.
- [ ] **Step 4: Rodar testes e verificar chunk budget.** Run: `corepack pnpm --dir web test -- src/features/builder/ src/app/helpCoverage.test.ts`, `corepack pnpm --dir web build`, `corepack pnpm --dir web check:chunks`. Expected: PASS (`<= 200 KB` inicial, `<= 260 KB` lazy, `EChart.tsx` e `builder` 100% fora do bundle inicial).
- [ ] **Step 5: Commit** `feat(builder): add optional accessible echart with equivalent table`.

### Task 6: E2E Playwright (`builder.spec.ts`, desktop + mobile) e `axe-core` WCAG 2.2 AA claro/escuro (`a11y.spec.ts`)

**Files:**

- Create: `web/e2e/builder.spec.ts`
- Modify: `web/e2e/a11y.spec.ts`

**Interfaces:**

- Consumes: helpers existentes em `web/e2e/support.ts` (`signInWithGoogle`, `completeGoogleSignIn`, `createFamily`, `setModules`, `createInvitation`, `openInvitation`, `joinAsYouth`, `withContext`, `signInBudget`, `invitationBudget`) e `expectNoViolations` em `web/e2e/a11y.spec.ts`.
  - **Nota sobre convite de `VIEWER` e WebKit (`mobile-safari`):** `support.ts` não possui `joinAsViewer`; o cenário do `VIEWER` usa `createInvitation(page, 'Vini', 'Leitor')` + `openInvitation` + `Entrar com Google` (`completeGoogleSignIn`, padrão de `web/e2e/legal.spec.ts`), rodando nos 3 projetos (`chromium`, `mobile-chrome`, `mobile-safari`). O cenário de `YOUTH` usa `joinAsYouth`, que depende de `addVirtualAuthenticator` e roda em `chromium` e `mobile-chrome` (pulado automaticamente no WebKit/`mobile-safari`, igual a `web/e2e/learn.spec.ts`).

- [ ] **Step 1: Escrever `web/e2e/builder.spec.ts`** cobrindo (rodando nos projetos `chromium`, `mobile-chrome` e `mobile-safari` no CI):
  1. `enablesBuilderCompletesTourCreatesTemplateEditsAndSaves`: liga `builder` em `/mais/modulos`, abre `/mais/construtor`, conclui o tour de 3 passos, abre `/mais/construtor/modelos`, cria um quadro a partir de `Rateio de despesas da casa`, altera `pessoas` de `2` para `4` (conferindo recálculo imediato no navegador), adiciona linha na tabela, salva e recarrega a página confirmando persistência e exatidão com o backend Java.
  2. `viewerRunsWhatIfSimulationInMemoryWithoutPersisting`: entra como `VIEWER`, abre o quadro salvo, altera `pessoas` em modo "e se?", vê o banner de simulação e o valor recalculado na hora, clica em `"Voltar aos valores da família"` e recarrega confirmando que o quadro salvo não mudou.
  3. `youthCannotSeeOrOpenBuilder`: entra como `YOUTH`, confirma ausência de `"Construtor"` em `/mais` e `/mais/como-funciona`, e ao navegar direto para `/mais/construtor` é redirecionado para `/mais` (`NoYouthRoute`) sem vazar nenhum dado.
  4. `connectsOfficialIndicatorAndLedgerAggregateAndRendersAccessibleChart`: com `indicators` ligado e lançamentos no mês, conecta uma variável a `SELIC_TARGET` e outra a `LEDGER_MONTH_EXPENSE`, salva/atualiza snapshots, confirma `<Disclaimer>` CVM e `<SourceStamp>`, ativa gráfico de barras e afirma `[data-chart][aria-hidden="true"]` + `<table>` acessível equivalente (inclusive em viewport mobile 375 px sem overflow horizontal quebrado).
- [ ] **Step 2: Estender `web/e2e/a11y.spec.ts`** rodando `expectNoViolations` (WCAG 2.2 AA) nos temas **claro e escuro** para:
  - `/mais/construtor`
  - `/mais/construtor/modelos`
  - `/mais/construtor/:id` (com variável conectada + `SourceStamp` + `Disclaimer` + gráfico `EChart` + tabela equivalente visíveis).
- [ ] **Step 3: Verificação final completa:**
  - `./gradlew build` (em `api/`)
  - `corepack pnpm --dir web typecheck`
  - `corepack pnpm --dir web lint`
  - `corepack pnpm --dir web format:check`
  - `corepack pnpm --dir web test`
  - `corepack pnpm --dir web build`
  - `corepack pnpm --dir web check:chunks`
  - Playwright E2E no CI (projetos `chromium`, `mobile-chrome` e `mobile-safari`).
    Expected: PASS em todos.
- [ ] **Step 4: Commit** `test(e2e): cover builder desktop/mobile flows, viewer what-if, youth guard and wcag 2.2 aa`.
