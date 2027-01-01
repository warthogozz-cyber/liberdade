# Liberdade · Plano 14.3: Central "Aprender" — simuladores UI, gráficos acessíveis e E2E — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** a terceira e última entrega do Plano 14 (UI completa dos 4 simuladores educativos, gráficos SVG acessíveis e validação E2E/WCAG).

- Extrai `web/src/shared/ui/EChart.tsx` (fora do barrel `shared/ui/index.ts`, mantendo os 6 módulos enxutos) para uso compartilhado entre `dashboard` e `learn` (pulando a extração se o Plano 13.2 já a tiver feito).
- Entrega os 4 simuladores interativos (`compound`, `cash-vs-installments`, `debt-vs-save`, `reserve-planner`) ligados a `POST /v1/workspaces/{ws}/learn/simulations/{kind}`, com pré-preenchimento opcional de `GET /learn/prefill`, `SourceStamp` / `"valor informado por você"`, formatação segura para valores extremos (`10^24`), gráficos SVG (`aria-hidden="true"`) e tabelas HTML equivalentes acessíveis.
- Valida o isolamento de `YOUTH` (zero pré-preenchimento de reserva), mensagens calmas offline, fluxos E2E em Playwright (`web/e2e/learn.spec.ts`) e conformidade `axe-core` WCAG 2.2 AA nos temas claro e escuro (`web/e2e/a11y.spec.ts`).

**Architecture:**

- **`web/src/shared/ui/EChart.tsx`:** wrapper fino sobre `echarts/core` com exatamente os 6 registros atuais (`PieChart, LineChart, BarChart, GridComponent, DatasetComponent, SVGRenderer`). Não entra no barrel `shared/ui/index.ts` e entra em `lazyOnly` (`check-chunks.mjs`).
- **`web/src/features/learn/simulators/`:**
  - `format.ts`: formatador monetário/percentual baseado em string/`BigInt` capaz de formatar valores de até `10^24+` sem perda de precisão nem notação científica, mais rótulos compactos de eixo (`R$ 1 mi`, `R$ 1 bi`, `R$ 1 tri`, `R$ 10^15+`).
  - `chartOptions.ts`: funções puras (zero import de runtime do `echarts`) que produzem opções de gráfico com paleta de contraste ≥ 3:1 nos dois temas (`#009689`, `#3080ff`, `#f54900`).
  - `PrefillBadge.tsx`, `AccessibleTable.tsx`, `SimulatorPage.tsx` (dispatcher por `:kind`) e os 4 formulários (`CompoundSimulatorForm`, `CashVsInstallmentsForm`, `DebtVsSaveForm`, `ReservePlannerForm`).
- **MSW e E2E:** `web/src/mocks/handlers.ts` passa a responder `POST /learn/simulations/:kind` de forma determinística para testes de componente; `web/e2e/learn.spec.ts` e `web/e2e/a11y.spec.ts` exercitam o backend real.

**Tech Stack:** o mesmo do repositório (React, react-query, react-intl, `echarts`, Tailwind CSS, Vitest, Testing Library, MSW, Playwright, `@axe-core/playwright`). Sem dependências novas.

**Spec:** [Spec do Plano 14](../specs/2026-12-28-liberdade-plan-14-aprender-design.md). Este plano cobre a entrega **14.3** (extração de `EChart` de §5.2, UI/visualização dos 4 simuladores de §5.6 e E2E/axe de §7). O spec é a autoridade.

## Pré-requisito de execução

Executar com os Planos **14.1** e **14.2** na `main`. Antes da Task 1, verificar se `web/src/shared/ui/EChart.tsx` já existe (caso o Plano 13.2 tenha chegado primeiro): se existir, apenas reutilizar e pular a movimentação.

## Decisões deste plano (D1 a D7)

- **D1. `EChart` fora do barrel:** `web/src/shared/ui/EChart.tsx` **nunca** é reexportado em `web/src/shared/ui/index.ts`, preservando `echarts` fora do bundle inicial. Mantém os 6 módulos atuais (`PieChart, LineChart, BarChart, GridComponent, DatasetComponent, SVGRenderer`).
- **D2. Paleta local sem tocar `dashboard/charts.ts`:** `learn` não pode importar `features/dashboard` (`boundaries.js`). `simulators/chartOptions.ts` declara as 3 cores HEX já verificadas com contraste ≥ 3:1 sobre `#ffffff` e `#12303a` (`#009689`, `#3080ff`, `#f54900`).
- **D3. Formatação exata para valores extremos (`10^24`):** `formatLargeMoney(decimal: string, currency: string, locale: string)` separa sinal, parte inteira e fração por regex/string (sem converter para `Number`) e agrupa milhares com `.` e decimal com `,` (ex.: `BRL`/`pt-BR`), evitando `Infinity`, perda de precisão acima de `2^53` e notação científica (`e+24`). `formatCompactAxis` abrevia eixos do gráfico para nunca cortar rótulos.
- **D4. Origem explícita de cada campo pré-preenchido:** segue o padrão de `web/src/features/ventures/investments/InvestmentSimulatorPage.tsx:286-297`:
  - Taxas BCB (`SELIC_TARGET`, `CDI`, `IPCA_12M`): `<SourceStamp>` com fonte, link `https://`, data e badge `desatualizado` quando `stale === true`.
  - Reserva (`planning`): `"Valor vindo do seu Planejamento"`.
  - Inflação pessoal (`markets`, após 13.2): `"Inflação da feira nos últimos 12 meses"`.
  - Assim que a pessoa digita no campo, o selo muda imediatamente para `"valor informado por você"`.
- **D5. Offline sem perder valores digitados:** sem rede (`!useOnline()`), clicar em simular não faz requisição e mostra `"Sem conexão. Os simuladores calculam no servidor e voltam com o sinal."` preservando o estado do formulário.
- **D6. Nada gravado no aparelho nem enviado fora do pedido:** simulações não entram em `localStorage`, `sessionStorage` ou `IndexedDB`.
- **D7. Acessibilidade estrita dos gráficos:** todo `<EChart>` fica dentro de `aria-hidden="true"` (próprio componente) acompanhado logo abaixo por `<AccessibleTable>` (`<table>` com `<caption>`, `<th scope="col">` e linhas em ordem cronológica/comparativa).

## Global Constraints

- **Conformidade CVM:** `<Disclaimer>` fixo no topo de todos os simuladores; notas educativas fixas sobre ausência de IR/IOF/CET/taxas e taxa constante; zero palavra de recomendação (`recomend`, `melhor opção`, `ideal para você`, `indicamos`, `garantido`).
- **Zero `LOSS`:** todas as mensagens e alertas seguem `copyRules.ts` (zero `perd`, `perca`, `resta`, `expir`, `quebr`, `corra`, `última chance`, `não deixe`, `falta`).
- **Isolamento de `YOUTH`:** quando `prefill.reserve === null`, os campos do planejador de reserva iniciam vazios sem qualquer indicação de dado dos adultos.
- **Bundle inicial:** `< 200 KB` gzip em `check:chunks`; `src/shared/ui/EChart.tsx` e `src/features/learn/simulators/**` ficam em `lazyOnly`.
- **WCAG 2.2 AA:** `axe-core` sem violações nos temas claro e escuro.
- **Idioma:** PT-BR calmo e neutro em gênero na interface; identificadores de código em inglês.

## Review Focus

1. **Saldos extremos do `compound` (`10^24`) formatam sem perda de precisão nem notação científica** (teste na Task 2: `formatsExtremeCompoundTotalsWithoutPrecisionLoss`).
2. **Editar campo pré-preenchido troca `SourceStamp` / origem para `"valor informado por você"`** (teste na Task 3: `editingPrefilledRateSwitchesBadgeToUserValue`).
3. **Dívida que cresce acima do pagamento exibe aviso calmo sem alarme nem `LOSS`** (teste na Task 5: `debtGrowsWarningRendersCalmBannerWithoutAlarm`).
4. **`YOUTH` não recebe nem exibe pré-preenchimento de reserva dos adultos** (testes na Task 6: `youthDoesNotSeeAdultReservePrefillInSimulator`, e na Task 7: `learn.spec.ts`).
5. **Todo gráfico tem `aria-hidden="true"` e tabela HTML equivalente acessível nos dois temas** (testes nas Tasks 3–6 e auditoria `axe-core` na Task 7: `chartsHaveAriaHiddenAndEquivalentAccessibleTable`).

---

### Task 1: Extrair `web/src/shared/ui/EChart.tsx` (pular se já existir do 13.2)

**Files:**

- Move: `web/src/features/dashboard/EChart.tsx` → `web/src/shared/ui/EChart.tsx`
- Move: `web/src/features/dashboard/EChart.test.tsx` → `web/src/shared/ui/EChart.test.tsx`
- Modify: `web/src/features/dashboard/DashboardPage.tsx` _(atualizar import para `@/shared/ui/EChart`)_
- Modify: `web/scripts/check-chunks.mjs` _(adicionar `'src/shared/ui/EChart.tsx'` e os novos arquivos de `simulators/` em `lazyOnly`)_

**Interfaces:**

- Produces:
  - `EChart({ option: EChartsCoreOption, height: number, onItemClick?: (id: string) => void })` em `web/src/shared/ui/EChart.tsx` (fora de `shared/ui/index.ts`, D1).

- [ ] **Step 1: Conferir se `web/src/shared/ui/EChart.tsx` já existe.** Se sim, pular para a Task 2 após confirmar que `lazyOnly` em `check-chunks.mjs` inclui `src/shared/ui/EChart.tsx`.
- [ ] **Step 2: Mover `EChart.tsx` e `EChart.test.tsx`** para `web/src/shared/ui/` e atualizar o import em `DashboardPage.tsx`.
- [ ] **Step 3: Atualizar `check-chunks.mjs`** incluindo `'src/shared/ui/EChart.tsx'` em `lazyOnly`.
- [ ] **Step 4: Rodar testes e chunks.** Run: `corepack pnpm --dir web test -- src/shared/ui/EChart.test.tsx src/features/dashboard/` e `corepack pnpm --dir web build && corepack pnpm --dir web check:chunks`. Expected: PASS (`echarts` continua fora do bundle inicial).
- [ ] **Step 5: Commit** `refactor(ui): move EChart wrapper to shared/ui outside barrel`.

### Task 2: `format.ts`, `chartOptions.ts` e componentes base (`PrefillBadge`, `AccessibleTable`)

**Files:**

- Create: `web/src/features/learn/simulators/format.ts`
- Create: `web/src/features/learn/simulators/chartOptions.ts`
- Create: `web/src/features/learn/simulators/PrefillBadge.tsx`
- Create: `web/src/features/learn/simulators/AccessibleTable.tsx`
- Test: `web/src/features/learn/simulators/format.test.ts`
- Test: `web/src/features/learn/simulators/chartOptions.test.ts`

**Interfaces:**

- Produces:
  - `format.ts`:
    - `parseDecimalInput(text: string, allowNegative?: boolean): string | null` (aceita vírgula ou ponto decimal PT-BR, devolve texto decimal normalizado com ponto para a API ou `null`).
    - `formatLargeMoney(decimal: string, currency: string, locale?: string): string` (D3: string-based, usa `U+2212` para negativos).
    - `formatPercent(decimal: string): string` (`"5.77"` → `"5,77%"`, negativos com `U+2212`).
    - `formatCompactAxis(decimal: string): string` (abrevia eixo Y em `mil`, `mi`, `bi`, `tri`, ou `10^N` quando ≥ `10^15`).
  - `chartOptions.ts` (puro, sem import runtime de `echarts`):
    - `buildCompoundOption(rows, textColor, animate)`
    - `buildCashVsInstallmentsOption(cashPrice, installmentsPv, labels, textColor, animate)`
    - `buildDebtVsSaveOption(series, textColor, animate)`
    - `buildReservePlannerOption(series, targetAmount, textColor, animate)`
  - `PrefillBadge({ source })`: aceita `{ kind: 'bcb', stamp } | { kind: 'planning' } | { kind: 'personalInflation', windowLabel: string } | { kind: 'user' } | { kind: 'none' }` (D4).
  - `AccessibleTable({ caption, headers, rows })`: `<table>` responsivo (`overflow-x-auto`), `<caption>`, `<th scope="col">`, células `tabular-nums`.

- [ ] **Step 1: Escrever os testes:**

| Teste                                                              | Afirma                                                                                                                                                                     |
| ------------------------------------------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `format.test.ts: formatsExtremeCompoundTotalsWithoutPrecisionLoss` | `"123456789012345678901234.56"` → `"R$ 123.456.789.012.345.678.901.234,56"` (sem `NaN`, sem `e+24`); negativo usa `−R$`; `formatCompactAxis("1500000.00")` → `"R$ 1,5 mi"` |
| `format.test.ts: parsesPtBrDecimalInputs`                          | `"1.500,50"` → `"1500.50"`; `"11,25"` → `"11.25"`; `"-2,5"` com `allowNegative` → `"-2.5"`; texto inválido → `null`                                                        |
| `chartOptions.test.ts: buildsPureOptionsWithAccessiblePalette`     | as 4 funções retornam objetos simples com cores da paleta local (`#009689`, `#3080ff`, `#f54900`) e `animation: false` quando `animate === false`                          |

- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- src/features/learn/simulators/`. Expected: FAIL.
- [ ] **Step 3: Implementar** `format.ts`, `chartOptions.ts`, `PrefillBadge.tsx` e `AccessibleTable.tsx`.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(learn): add extreme-safe money formatting, chart options and simulator primitives`.

### Task 3: `SimulatorPage` dispatcher, handlers MSW de simulação e `CompoundSimulatorForm`

**Files:**

- Create: `web/src/features/learn/simulators/SimulatorPage.tsx`
- Create: `web/src/features/learn/simulators/CompoundSimulatorForm.tsx`
- Modify: `web/src/features/learn/LearnRoutes.tsx` _(apontar `simuladores/:kind` para `SimulatorPage`)_
- Modify: `web/src/features/learn/messages.pt-BR.ts` _(mensagens dos 4 simuladores)_
- Modify: `web/src/mocks/handlers.ts` _(handler `POST /v1/workspaces/:ws/learn/simulations/:kind`)_
- Test: `web/src/features/learn/simulators/CompoundSimulatorForm.test.tsx`

**Interfaces:**

- Consumes: `useLearnPrefill`, `useRunLearnSimulation` (14.2), `EChart` (Task 1), `format.ts`, `chartOptions.ts`, `PrefillBadge`, `AccessibleTable` (Task 2), `useOnline`, `Disclaimer`, `PageTip`.
- Produces:
  - `SimulatorPage`: `<Disclaimer>` fixo, `<PageTip id="learn-simulator" />`, despacha `:kind` (`compound`, `cash-vs-installments`, `debt-vs-save`, `reserve-planner`; outro valor mostra estado amigável com link para `/mais/aprender/simuladores`).
  - `CompoundSimulatorForm`: campos (`initialAmount`, `monthlyContribution`, `annualRatePercent` pré-preenchido com `SELIC_TARGET`/`CDI`, `years`, `annualInflationPercent` opcional pré-preenchido com `IPCA_12M` ou `personalInflation` se houver), botão "Simular", nota fixa sobre simulação bruta sem IR/IOF/taxas, resumo (`grossTotal`, `totalContributed`, `interestEarned`, `realTotal`, `annualRealRatePercent` com texto calmo `"abaixo da inflação"` quando negativo), `<EChart>` (`height={240}`) + `<AccessibleTable>` anual.

- [ ] **Step 1: Escrever os testes** em `CompoundSimulatorForm.test.tsx`:

| Teste                                              | Afirma                                                                                                                                                   |
| -------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `editingPrefilledRateSwitchesBadgeToUserValue`     | carrega `SELIC_TARGET` com `<SourceStamp>` `"Banco Central do Brasil"`; editar o campo troca o selo imediatamente para `"valor informado por você"`      |
| `rendersRealRateAndBelowInflationCalmly`           | resultado com `annualRealRatePercent: "-1.20"` exibe `"abaixo da inflação"` sem texto de `LOSS`                                                          |
| `chartsHaveAriaHiddenAndEquivalentAccessibleTable` | contêiner do gráfico tem `aria-hidden="true"` e tabela anual logo abaixo traz `<caption>`, `<th scope="col">` e linhas formatadas via `formatLargeMoney` |
| `offlineSubmitKeepsInputsAndShowsCalmNotice`       | com `online = false`, não envia `POST`, mantém valores e mostra `learn.sim.offline`                                                                      |

- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- src/features/learn/simulators/CompoundSimulatorForm.test.tsx`. Expected: FAIL.
- [ ] **Step 3: Implementar** handlers MSW, `SimulatorPage` (com links/placeholders enquanto Tasks 4–6 não concluem) e `CompoundSimulatorForm`, atualizando `LearnRoutes.tsx` e `messages.pt-BR.ts`.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(learn): add simulator dispatcher and compound interest UI`.

### Task 4: `CashVsInstallmentsForm` (à vista × parcelado)

**Files:**

- Create: `web/src/features/learn/simulators/CashVsInstallmentsForm.tsx`
- Modify: `web/src/features/learn/simulators/SimulatorPage.tsx`
- Test: `web/src/features/learn/simulators/CashVsInstallmentsForm.test.tsx`

**Interfaces:**

- Consumes: `useLearnPrefill`, `useRunLearnSimulation`, `EChart`, `buildCashVsInstallmentsOption`, `PrefillBadge`, `AccessibleTable`, `formatLargeMoney`, `formatPercent`.
- Produces:
  - Campos: `fullPrice`, `cashDiscountPercent`, `installments` (2..48), `annualYieldPercent` (pré-preenchido opcional de `CDI`), toggle `firstInstallmentToday` ("Primeira parcela paga hoje").
  - Saída neutra (zero palavra de recomendação!): compara `cashPrice`, `installmentsPresentValue`, `pvDifference`, `endingBalance`, `breakEvenDiscountPercent`, frase neutra para `CASH_LOWER_PV` ("Valor presente menor à vista"), `INSTALLMENTS_LOWER_PV` ("Valor presente menor parcelado") ou `TIE` ("Empate em valor presente"), nota fixa sobre IR/IOF e parcelas sem acréscimo, `<EChart>` de barras comparativas (`aria-hidden="true"`) + `<AccessibleTable>` do fluxo mensal.

- [ ] **Step 1: Escrever os testes:**
  - `rendersComparisonBreakEvenAndAccessibleSchedule` (verifica valores, ausência de palavras de recomendação, `aria-hidden="true"` no gráfico e `<table>` mensal).
  - `switchesCdiPrefillToUserValueOnEdit`.
  - `sendsFirstInstallmentTodayToggle`.
- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- src/features/learn/simulators/CashVsInstallmentsForm.test.tsx`. Expected: FAIL.
- [ ] **Step 3: Implementar** `CashVsInstallmentsForm` e ligar em `SimulatorPage`.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(learn): add cash vs installments simulator UI`.

### Task 5: `DebtVsSaveForm` (quitar dívida × guardar)

**Files:**

- Create: `web/src/features/learn/simulators/DebtVsSaveForm.tsx`
- Modify: `web/src/features/learn/simulators/SimulatorPage.tsx`
- Test: `web/src/features/learn/simulators/DebtVsSaveForm.test.tsx`

**Interfaces:**

- Consumes: `useLearnPrefill`, `useRunLearnSimulation`, `EChart`, `buildDebtVsSaveOption`, `PrefillBadge`, `AccessibleTable`.
- Produces:
  - Campos: `debtBalance`, `monthlyDebtInterestPercent` (% a.m.), `monthlyBudgetAvailable`, `optionalExtraPayment` (padrão `0,00`), `referenceAnnualYieldPercent` (pré-preenchido opcional de `CDI`).
  - Saída: `equivalentAnnualDebtPercent`, aviso calmo para `NO_EXTRA_PAYMENT` (orienta a preencher valor extra), banner calmo para `debtGrowsWarning` (`"Com esse pagamento, a dívida cresce acima dos juros do mês. Aumente o valor para testar a quitação."`), comparação lado a lado `payoffFirst` vs `payBaseAndSave` no horizonte comum `horizonMonths`, nota fixa sobre CET/IOF/IR, `<EChart>` de linhas (`aria-hidden="true"`) + `<AccessibleTable>`.

- [ ] **Step 1: Escrever os testes:**
  - `debtGrowsWarningRendersCalmBannerWithoutAlarm` (com `debtGrowsWarning: true` e `payoffMonths: null`, renderiza o banner calmo, zero `LOSS`, e mantém o restante da tela estável).
  - `noExtraPaymentGuidesUserToCompare`.
  - `rendersScenarioComparisonWithAccessibleTable` (verifica `equivalentAnnualDebtPercent`, `aria-hidden="true"` no gráfico e `<table>`).
- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- src/features/learn/simulators/DebtVsSaveForm.test.tsx`. Expected: FAIL.
- [ ] **Step 3: Implementar** `DebtVsSaveForm` e ligar em `SimulatorPage`.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(learn): add debt vs save simulator UI`.

### Task 6: `ReservePlannerForm` (planejador de reserva com isolamento `YOUTH`)

**Files:**

- Create: `web/src/features/learn/simulators/ReservePlannerForm.tsx`
- Modify: `web/src/features/learn/simulators/SimulatorPage.tsx`
- Modify: `web/src/features/learn/SimulatorPlaceholderPage.tsx` _(remover arquivo obsoleto)_
- Modify: `web/scripts/check-chunks.mjs` _(atualizar lista `learnFiles` removendo placeholder e incluindo `simulators/`)_
- Test: `web/src/features/learn/simulators/ReservePlannerForm.test.tsx`

**Interfaces:**

- Consumes: `useLearnPrefill`, `useRunLearnSimulation`, `EChart`, `buildReservePlannerOption`, `PrefillBadge`, `AccessibleTable`.
- Produces:
  - Campos: `monthlyEssentialCost` (pré-preenchido **somente** se `prefill.reserve?.monthlyEssentialCost` existir), `targetMonths` (1..24, pré-preenchido se `prefill.reserve` existir), `currentReserve` (pré-preenchido **somente** se `prefill.reserve?.currentReserve` existir), `monthlyDeposit`, `annualRealReturnPercent` (opcional).
  - Saída: `targetAmount`, `remainingGap`, `currentMonthsCovered` (`"3,3 meses"`), `monthsWithoutReturn` (ou mensagem calma se `alreadyReached`, `noDeposit` ou `exceedsHorizon`), `monthsWithRealReturn` (ou aviso de horizonte se `realReturnExceedsHorizon`), `<EChart>` de progresso até a meta (`aria-hidden="true"`) + `<AccessibleTable>`.

- [ ] **Step 1: Escrever os testes:**
  - `youthDoesNotSeeAdultReservePrefillInSimulator` (MSW devolve `reserve: null` → `monthlyEssentialCost` e `currentReserve` começam vazios, sem `"Valor vindo do seu Planejamento"`).
  - `adultPrefillsReserveAndSwitchesBadgeOnEdit` (MSW devolve `reserve` → campos preenchidos com selo `"Valor vindo do seu Planejamento"`, editar troca para `"valor informado por você"`).
  - `rendersAlreadyReachedAndExceedsHorizonStates` (zero `LOSS`).
  - `rendersChartWithAriaHiddenAndAccessibleTable`.
- [ ] **Step 2: Rodar e ver falhar.** Run: `corepack pnpm --dir web test -- src/features/learn/simulators/ReservePlannerForm.test.tsx`. Expected: FAIL.
- [ ] **Step 3: Implementar** `ReservePlannerForm`, ligar em `SimulatorPage`, remover `SimulatorPlaceholderPage.tsx` e atualizar `check-chunks.mjs`.
- [ ] **Step 4: Rodar e ver passar.** Run: `corepack pnpm --dir web test -- src/features/learn/ src/app/helpCoverage.test.ts`. Expected: PASS.
- [ ] **Step 5: Commit** `feat(learn): add reserve planner simulator UI and drop placeholder`.

### Task 7: E2E Playwright (`learn.spec.ts`), `axe-core` claro/escuro (`a11y.spec.ts`) e verificação final

**Files:**

- Create: `web/e2e/learn.spec.ts`
- Modify: `web/e2e/a11y.spec.ts` _(reutilizar `expectNoViolations` nos temas claro e escuro)_

**Interfaces:**

- Consumes: helpers existentes em `web/e2e/support.ts` (`signInWithGoogle`, `createFamily`, `setModules`, `joinAsYouth`, `seedGoal`, etc.) e `expectNoViolations` de `web/e2e/a11y.spec.ts`.

- [ ] **Step 1: Escrever `web/e2e/learn.spec.ts`** cobrindo:
  1. `enablesLearnCompletesTourLessonAndAchievement`: liga `learn` e `gamification` em `/mais/modulos`, abre `/mais/aprender`, conclui o tour de 3 passos, abre uma trilha, marca lição como feita e confere conquista `Primeira lição` em `/mais/conquistas`.
  2. `filtersGlossaryWithoutAccentsAndOpensReferences`: busca `"credito"` e `"liquidez"` em `/mais/aprender/glossario`, confere os 7 links `https://` em `/mais/aprender/referencias`.
  3. `runsAllFourSimulators`: envia formulários de `compound`, `cash-vs-installments`, `debt-vs-save` e `reserve-planner`, confirmando resultado numérico, `[data-chart][aria-hidden="true"]` e `<table>` acessível.
  4. `youthSeesAllowanceTrackFirstAndNoReservePrefill`: com a família configurando custo mensal manual e reserva positiva em `/planejar/reserva`, entra como `YOUTH`, abre `/mais/aprender` (confere `Mesada e meu primeiro dinheiro` em 1º), abre `/mais/aprender/simuladores/reserve-planner` e afirma que `monthlyEssentialCost` e `currentReserve` estão vazios sem `"Valor vindo do seu Planejamento"`.
- [ ] **Step 2: Adicionar checks WCAG 2.2 AA claro/escuro em `web/e2e/a11y.spec.ts`** para `/mais/aprender`, `/mais/aprender/trilhas/renda-fixa-basico`, `/mais/aprender/referencias`, `/mais/aprender/glossario` e `/mais/aprender/simuladores/compound` (após simular, validando gráfico + tabela).
- [ ] **Step 3: Conferir tudo localmente:**
  - `corepack pnpm --dir web typecheck`
  - `corepack pnpm --dir web lint`
  - `corepack pnpm --dir web format:check`
  - `corepack pnpm --dir web test`
  - `corepack pnpm --dir web build`
  - `corepack pnpm --dir web check:chunks` (`< 200 KB` gzip, zero offenders em `lazyOnly`)
  - `./gradlew build` (em `api/`) se houver qualquer ajuste de contrato; rodar Playwright no CI (ou localmente se o ambiente tiver browser/backend E2E configurado).
    Expected: PASS.
- [ ] **Step 4: Commit** `test(e2e): cover learn flows, youth isolation and wcag 2.2 aa`.
