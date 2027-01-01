# Liberdade · Plano 14.1: Central "Aprender" — backend `learn` — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** a primeira entrega do Plano 14 (backend completo do módulo opcional `learn`).

- Cria o módulo `ModuleKey.LEARN` (wire `"learn"`), desligado por padrão em famílias novas (S2), **100% Grátis** (sem `@RequiresPlan`) e aberto aos quatro papéis (`OWNER`, `ADULT`, `YOUTH`, `VIEWER`).
- Guarda o progresso individual de lições por `(workspace_id, membership_id, track_slug, lesson_slug)` em `learning_lesson_progress`, sem texto livre nem resultados de simulação no banco e sem auditar cliques de checklist.
- Entrega o catálogo canônico de 5 trilhas × 5 lições (`LearningCatalog`) e os 4 simuladores educativos puros em `BigDecimal` (`compound`, `cash-vs-installments`, `debt-vs-save`, `reserve-planner`) com JaCoCo ≥ 90% em `learn/domain`.
- Expõe `GET /learn/progress`, `PUT/DELETE /learn/tracks/{trackSlug}/lessons/{lessonSlug}`, `GET /learn/prefill` (com guarda dupla impedindo `YOUTH` de receber reserva dos adultos) e `POST /learn/simulations/{kind}`.
- Integra as 2 conquistas éticas (`FIRST_LESSON`, `FIRST_TRACK_COMPLETED`), o aviso ao vivo `learn-progress` restrito ao próprio membro (`new Member(membershipId)`), a exportação LGPD pessoal (`aprender-progresso.csv` + `learningProgress` em `dados.json`, `FORMAT_VERSION` `+1`, ausente em `writeFamily`) e a Política de Privacidade nos dois trilhos com `LegalDocuments.KEEPS_ACCEPTANCE`.

**Architecture:**

- **Novo módulo Spring Modulith `br.com.liberdadefamilia.learn`:** `allowedDependencies = {"workspace", "indicators", "planning", "shared"}` (independente do Plano 13.2; `personalInflation` sai `null` até a ligação curta pós-13.2 adicionar `"markets"`).
- **Contratos somente leitura mínimos:** `indicators` publica `InflationReference` (reutilizando o do Plano 13.2 se já existir na `main`) e `IndicatorRates` (restrito a `SELIC_TARGET` e `CDI`); `planning` publica `ReserveSnapshotProvider` com guarda `YOUTH` interna.
- **`gamification`, `privacy` e `live`:** passam a declarar `"learn"` em `allowedDependencies`; nenhum dos módulos de baixo (`workspace`, `indicators`, `planning`, `shared`) conhece `learn`.
- **Web mínimo nesta entrega:** apenas os tipos regerados por `gen:api`, as 2 strings de conquistas em `features/gamification/messages.pt-BR.ts` e os textos da Política de Privacidade em `features/legal/`. As telas de `/mais/aprender/*` ficam na 14.2 e os simuladores UI na 14.3.

**Tech Stack:** o mesmo do repositório (Java, Spring Boot, Spring Modulith, JdbcClient, Flyway, PostgreSQL/Testcontainers, JUnit 5, AssertJ, JaCoCo, springdoc OpenAPI, `corepack pnpm --dir web gen:api`). Sem dependências novas.

**Spec:** [Spec do Plano 14](../specs/2026-12-28-liberdade-plan-14-aprender-design.md). Este plano cobre a entrega **14.1** (§5.1, §5.2, §5.3, contratos de API de §5.5 e §5.6, §5.9, §5.10 e parte backend de §7). As telas de conteúdo ficam na 14.2; os formulários, gráficos e E2E na 14.3. O spec é a autoridade.

## Pré-requisito de execução

Antes da Task 1, conferir contra a `main`:

- **Flyway sequencial (`out-of-order = false`):** no estado atual do branch a última migração é `V43__created_by_fk.sql`. Usar `V60__learn.sql` **somente** depois que `V44`–`V46` (Plano 12) e `V50` (Plano 13) estiverem na `main`; caso contrário, usar o próximo número sequencial livre na `main` ao abrir o PR (e manter **todos** os valores existentes no `CHECK` de `workspace_modules` + `'learn'`).
- **`FORMAT_VERSION` em `ExportService.java`:** hoje é `11`. Aplicar **`+1`** sobre o valor real da `main` ao abrir o PR (se Plano 12 ou 13 já tiver incrementado, somar 1 sobre esse valor).
- **`LegalDocuments.java`:** hoje `WITHOUT_BILLING` aponta `privacy-2026-11.6` e `WITH_BILLING` aponta `privacy-2026-12.6`. Usar `.7` (ou próximo `.N` livre na `main`) encadeado em `KEEPS_ACCEPTANCE` sobre a versão imediatamente anterior de cada trilho.
- **`InflationReference` em `br.com.liberdadefamilia.indicators`:** se o Plano 13.2 já tiver publicado `InflationReference` / `InflationSnapshot`, **reutilizar sem duplicar**. Se ainda não existir, criar na Task 3 com a assinatura exata abaixo.
- **`corepack pnpm --dir web typecheck` após `gen:api`:** verificar se incluir `'learn'` em `ModuleKey` no `schema.ts` exige ajuste em algum mapa exaustivo no frontend. Diferenças vão para o relatório.

## Decisões deste plano (D1 a D10)

- **D1. Independência frente ao Plano 13.2:** na 14.1, `learn` declara `allowedDependencies = {"workspace", "indicators", "planning", "shared"}`. `LearnPrefillView` já inclui o campo nullable `personalInflation` (sempre `null` na 14.1) para que a ligação curta pós-13.2 (`learn → markets` via `PersonalInflationReference`) não quebre o contrato OpenAPI nem o frontend.
- **D2. Sem auditoria de cliques de lição:** `audit_events_target_type_check` não é alterado e `audit` não depende de `learn`. Marcar/desmarcar lição educativa não movimenta dinheiro nem altera permissões e geraria ruído no limite de 100 itens recentes de `AuditTrail`. Ligar/desligar o módulo `learn` já é auditado por `ModuleToggled` (`target_type = 'MODULE'`).
- **D3. Reuso de matemática sem depender de `ventures`:** `learn/domain/MonthlyRate` implementa o mesmo algoritmo de Newton de `ventures/domain/MonthlyRoot` (`MathContext(20, HALF_EVEN)`, tolerância `1E-19`, máx. 100 iterações), aceitando `annualPercent > -100` (diferente de `MonthlyRoot`, cobre retorno real negativo até `-5%` com margem). `ventures` não é alterado.
- **D4. Guarda dupla para `YOUTH` na reserva:** `ReserveSnapshotProvider.snapshot(member)` devolve `Optional.empty()` se `member.role() == Role.YOUTH` (sem chamar `ReserveService.view`), e `LearnPrefillService` repete `member.role() == Role.YOUTH` antes de consultar o provider.
- **D5. Exportação estritamente pessoal:** `learningProgress` e `aprender-progresso.csv` entram apenas em `ExportService.writeMine`, seguindo o precedente de privacidade de `AchievementJdbcExport`. `writeFamily` (`Dono`) não recebe progresso individual de nenhum membro (o mapa `modules` já inclui `"learn"` automaticamente ao iterar `ModuleKey.values()`).
- **D6. Política de privacidade sem bloqueio:** a nova versão nos dois trilhos (`WITHOUT_BILLING` e `WITH_BILLING`) entra em `LegalDocuments.KEEPS_ACCEPTANCE`, gerando apenas aviso passivo sem bloquear famílias existentes com `DocumentsGate`. Como `web/src/features/legal/legalTexts.test.ts` lê `LegalDocuments.java` diretamente, os arquivos `privacy-2026-11.7.ts` / `privacy-2026-12.7.ts`, `legalConfig.ts` e `messages.pt-BR.ts` entram junto na Task 8.
- **D7. Conquistas de módulo desligado:** `FIRST_LESSON` e `FIRST_TRACK_COMPLETED` têm `module = ModuleKey.LEARN` e `roles = {OWNER, ADULT, YOUTH, VIEWER}`. Quando `learn` está desligado, nada novo é concedido; conquistas não ganhas ficam ocultas e conquistas já ganhas continuam visíveis (comportamento já existente em `GamificationController.java:67-70`).
- **D8. Simulações efêmeras e sem log de valores:** `POST /v1/workspaces/{ws}/learn/simulations/{kind}` não grava em nenhuma tabela, não publica evento e nunca registra valores digitados em logs. Erros de faixa retornam `422` (`learn.simulation-invalid`) em Problem Details; `kind` desconhecido retorna `404` (`learn.simulation-not-found`).
- **D9. `IndicatorRates` restrito:** `br.com.liberdadefamilia.indicators.IndicatorRates.latest(String code)` aceita apenas `"SELIC_TARGET"` e `"CDI"`, devolvendo `Optional.empty()` para qualquer outro código (nunca expõe `IndicatorCode` interno).
- **D10. `LearnOpenApiConfig`:** segue o padrão de `IndicatorsOpenApiConfig` e `GamificationOpenApiConfig` para marcar referências nullable (`rates`, `reserve`, `personalInflation`, `realTotal`, `annualRealRatePercent`, `payoffMonths`, `monthsWithoutReturn`, `monthsWithRealReturn`, etc.) com `allOf + nullable: true` no contrato OpenAPI.

## Global Constraints

- **Conformidade CVM:** zero recomendação de produto/banco/corretora/ticker e zero promessa de retorno em mensagens de erro, OpenAPI ou textos da política/conquistas.
- **100% Grátis:** zero anotações `@RequiresPlan` nos controladores de `learn`.
- **Papéis:** os 4 papéis (`OWNER`, `ADULT`, `YOUTH`, `VIEWER`) leem progresso, marcam/desmarcam o **próprio** progresso e rodam os 4 simuladores. Ligar/desligar `ModuleKey.LEARN` continua restrito a `OWNER` e `ADULT`.
- **Precisão numérica (ADR-0006):** `MathContext(20, RoundingMode.HALF_EVEN)` em contas intermediárias; dinheiro e percentuais na saída como `BigDecimal` escala `2` (`HALF_EVEN`), serializados como texto decimal em JSON (`"1234.56"`); `currentMonthsCovered` na reserva truncado em 1 casa (`RoundingMode.DOWN`), igual a `ReserveView`.
- **Cobertura JaCoCo:** mínimo `0.80` no bundle e `0.90` em `br.com.liberdadefamilia.*.domain*` (`api/build.gradle.kts:142-158`).
- **Fronteiras:** `ApplicationModulesTest` deve passar sem ciclos nem violações.
- **Escopo por família e membro (ADR-0008):** toda query em `learning_lesson_progress` filtra por `workspace_id` e `membership_id`.
- **Idioma:** PT-BR em mensagens ao usuário, OpenAPI descriptions e textos legais; inglês em código, SQL, endpoints e commits.

## Review Focus

1. **Jovem nunca recebe reserva no `prefill`, mesmo com `planning` ligado** (teste na Task 3: `youthGetsEmptySnapshot`; e na Task 6: `youthNeverGetsReservePrefillEvenWithPlanningOn`).
2. **`PUT` repetido na mesma lição é idempotente e não republica eventos** (teste na Task 6: `putIsIdempotentAndDoesNotRepublishEvent` — preserva `completedAt` original e não dispara novo `LearnLessonCompleted` nem `LearnProgressChanged`).
3. **Dívida cujo pagamento mensal não cobre os juros do mês não entra em loop infinito** (teste na Task 5: `debtThatNeverShrinksStopsWithoutInfiniteLoop` — retorna `debtGrowsWarning = true`, `payoffExceedsLimit = true`, `payoffMonths = null`).
4. **Valores extremos no `compound` (`999999999.99`, `100.00% a.a.`, `50` anos) não estouram nem viram `Infinity`** (teste na Task 5: `compoundExtremeInputsDoNotOverflow` — `BigDecimal` da ordem de `10^24`, texto decimal plano sem notação científica).
5. **Exportação da família (`writeFamily`) omite progresso individual dos outros membros** (teste na Task 8: `familyExportOmitsOtherMembersLearningProgress` — `learningProgress` e `aprender-progresso.csv` existem apenas em `writeMine`).

---

### Task 1: Migração `V60__learn.sql` (ou próximo sequencial livre) e `LearnSchemaIT`

**Files:**

- Create: `api/src/main/resources/db/migration/V60__learn.sql` _(ajustar número para o próximo sequencial livre na `main`)_
- Test: `api/src/test/java/br/com/liberdadefamilia/learn/LearnSchemaIT.java`
- Modify: `docs/data-model.md` (acrescentar seção da migração `learn`)

**Interfaces:**

- Produces:
  - Tabela `learning_lesson_progress(workspace_id uuid not null references workspaces(id) on delete cascade, membership_id uuid not null, track_slug text not null check (track_slug ~ '^[a-z0-9-]{1,64}$'), lesson_slug text not null check (lesson_slug ~ '^[a-z0-9-]{1,64}$'), completed_at timestamptz not null default now(), primary key (workspace_id, membership_id, track_slug, lesson_slug), foreign key (workspace_id, membership_id) references memberships(workspace_id, id) on delete cascade)`.
  - Índice `learning_lesson_progress_by_workspace on learning_lesson_progress (workspace_id, completed_at)`.
  - `workspace_modules_module_key_check` aceitando `('planning', 'indicators', 'gamification', 'ventures', 'markets', 'learn')`.
  - `audit_events_target_type_check` **inalterado** (D2).

- [ ] **Step 1: Escrever os testes** em `LearnSchemaIT`:

| Teste                                           | Afirma                                                                                              |
| ----------------------------------------------- | --------------------------------------------------------------------------------------------------- |
| `workspaceModulesAcceptsLearnAndRejectsUnknown` | inserir `'learn'` em `workspace_modules` funciona; `'unknown'` viola `check`                        |
| `slugChecksEnforceFormat`                       | `'Organizar'`, `'a_b'`, `''` e string de 65 chars em `track_slug` ou `lesson_slug` violam `check`   |
| `compositeFkBlocksMismatchedWorkspace`          | `membership_id` da família B com `workspace_id` da família A viola FK composta                      |
| `deletingMembershipOrWorkspaceCascades`         | apagar a participação (ou a família) remove as linhas correspondentes em `learning_lesson_progress` |
| `primaryKeyPreventsDuplicateLesson`             | segundo `INSERT` sem `on conflict` para a mesma tupla `(ws, member, track, lesson)` falha           |

- [ ] **Step 2: Rodar e ver falhar.** Run (em `api/`): `./gradlew test --tests '*LearnSchemaIT'`. Expected: FAIL (tabela não existe).
- [ ] **Step 3: Escrever `V60__learn.sql`** (confirmando primeiro o último `V*.sql` na `main` para manter sequência estrita). Copiar o SQL exato de §5.3 da spec (sem tocar `audit_events`).
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Documentar** a tabela em `docs/data-model.md`.
- [ ] **Step 6: Commit** `feat(learn): add learning_lesson_progress table and learn module key`.

### Task 2: `ModuleKey.LEARN`, `ModuleController` e fronteiras Spring Modulith

**Files:**

- Modify: `api/src/main/java/br/com/liberdadefamilia/workspace/ModuleKey.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/workspace/internal/ModuleController.java:53-59`
- Create: `api/src/main/java/br/com/liberdadefamilia/learn/package-info.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/gamification/package-info.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/privacy/package-info.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/live/package-info.java`
- Modify: `api/src/test/java/br/com/liberdadefamilia/workspace/ModulesIT.java`

**Interfaces:**

- Produces:
  - `ModuleKey.LEARN` (`wire()` → `"learn"`).
  - `ModuleController.setModule`: `@Schema(allowableValues = {"planning", "indicators", "gamification", "ventures", "markets", "learn"})`.
  - `learn/package-info.java`: `@ApplicationModule(allowedDependencies = {"workspace", "indicators", "planning", "shared"})`.
  - `gamification`, `privacy` e `live`: acrescentam `"learn"` em `allowedDependencies`.

- [ ] **Step 1: Escrever o teste** em `ModulesIT`:
  - `learnModuleStartsOffAndOnlyAdultsToggle`: família nova lista `"learn"` com `enabled = false`; `YOUTH` e `VIEWER` recebem `403` no `PUT /modules/learn`; `OWNER` e `ADULT` ligam e desligam com `200` (e evento `ModuleToggled` continua auditado como `MODULE`).
- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*ModulesIT' --tests '*ApplicationModulesTest'`. Expected: FAIL (`learn` desconhecido).
- [ ] **Step 3: Implementar** as alterações em `ModuleKey`, `ModuleController` e nos 4 `package-info.java`.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS (zero ciclos ou violações Modulith).
- [ ] **Step 5: Commit** `feat(workspace): register learn module key and modulith boundaries`.

### Task 3: Contratos públicos somente leitura em `indicators` e `planning`

**Files:**

- Create _(pular se já existir do Plano 13.2)_: `api/src/main/java/br/com/liberdadefamilia/indicators/InflationReference.java`
- Create _(pular se já existir do Plano 13.2)_: `api/src/main/java/br/com/liberdadefamilia/indicators/InflationSnapshot.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/indicators/IndicatorRates.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/indicators/RateSnapshot.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/indicators/internal/IndicatorReferenceService.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/planning/ReserveSnapshotProvider.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/planning/ReserveSnapshot.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/planning/internal/ReserveSnapshotService.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/indicators/IndicatorRatesIT.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/planning/ReserveSnapshotProviderIT.java`

**Interfaces:**

- Produces:
  - `record InflationSnapshot(String code, String value, LocalDate referenceDate, String sourceName, String sourceRef, @Nullable String sourceUrl, @Nullable Instant updatedAt, boolean stale)`
  - `interface InflationReference { Optional<InflationSnapshot> latestIpca12m(); }`
  - `record RateSnapshot(String code, String value, LocalDate referenceDate, String sourceName, @Nullable String sourceUrl, @Nullable Instant updatedAt, boolean stale)`
  - `interface IndicatorRates { Optional<RateSnapshot> latest(String code); }` (D9: apenas `"SELIC_TARGET"` e `"CDI"`)
  - `record ReserveSnapshot(BigDecimal balance, @Nullable BigDecimal averageMonthlyCost, String costSource, int targetMonths, String currency)`
  - `interface ReserveSnapshotProvider { Optional<ReserveSnapshot> snapshot(WorkspaceMember member); }` (D4: `Role.YOUTH` → `Optional.empty()`)

- [ ] **Step 1: Escrever os testes:**

| Teste                                                             | Afirma                                                                                                                                                                                             |
| ----------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `returnsSelicAndCdiWithSourceAndStaleness` (`IndicatorRatesIT`)   | com pontos semeados, `latest("SELIC_TARGET")` e `latest("CDI")` retornam valor formatado com 2 casas, `sourceName = "Banco Central do Brasil"`, `referenceDate`, `sourceUrl`, `updatedAt`, `stale` |
| `rejectsNonRateCodes` (`IndicatorRatesIT`)                        | `latest("USD_PTAX_SELL")` e `latest("IPCA_MONTH")` retornam `Optional.empty()`                                                                                                                     |
| `latestIpca12mReturnsEmptyWhenNoPoints` (`IndicatorRatesIT`)      | sem pontos de `IPCA_12M`, `latestIpca12m()` retorna `Optional.empty()`                                                                                                                             |
| `adultsAndViewerGetReserveSnapshot` (`ReserveSnapshotProviderIT`) | `OWNER`, `ADULT` e `VIEWER` recebem saldo, custo médio (ou `null` em `NONE`), `costSource`, `targetMonths` e moeda delegando a `ReserveService.view(member)`                                       |
| `youthGetsEmptySnapshot` (`ReserveSnapshotProviderIT`)            | com `ReserveService` contendo reserva positiva e custo histórico, `snapshot(youthMember)` devolve `Optional.empty()`                                                                               |

- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*IndicatorRatesIT' --tests '*ReserveSnapshotProviderIT'`. Expected: FAIL.
- [ ] **Step 3: Implementar** os contratos e adapters reaproveitando `IndicatorRepository`, `Staleness.isStale(..., ZoneId.of("America/Sao_Paulo"))` e `ReserveService.view(member)`. Se `InflationReference` / `InflationSnapshot` já existirem na `main` por causa do Plano 13.2, apenas implementar/reaproveitar sem criar duplicata.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(indicators,planning): expose read-only rate, inflation and reserve snapshots`.

### Task 4: `learn/domain` — `LearningCatalog` e `MonthlyRate`

**Files:**

- Create: `api/src/main/java/br/com/liberdadefamilia/learn/domain/LearningCatalog.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/learn/domain/MonthlyRate.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/learn/domain/LearningCatalogTest.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/learn/domain/MonthlyRateTest.java`

**Interfaces:**

- Produces:
  - `LearningCatalog`:
    - `record Track(String slug, List<String> lessons)`
    - `static List<Track> tracks()` (exatamente as 5 trilhas × 5 lições da spec §5.5:
      1. `organizar-o-mes`: `olhar-entradas-e-saidas`, `separar-fixos-e-variaveis`, `definir-limites-simples`, `prever-contas-do-ano`, `revisao-de-10-minutos`
      2. `reserva-de-emergencia`: `para-que-serve`, `calcular-custo-essencial`, `definir-meta-de-meses`, `onde-guardar-conceitos`, `separar-e-manter`
      3. `economizar-na-feira`: `lista-antes-de-sair`, `preco-por-unidade`, `trocas-e-sazonalidade`, `comparar-sem-pressa`, `acompanhar-sua-inflacao`
      4. `renda-fixa-basico`: `o-que-e-emprestar-dinheiro`, `prefixado-selic-cdi-ipca`, `liquidez-e-prazo`, `imposto-regressivo-e-taxas`, `protecao-do-fgc`
      5. `mesada-e-jovens`: `combinar-a-mesada`, `querer-vs-precisar`, `anotar-no-seu-ritmo`, `objetivo-pequeno`, `primeira-conversa-sobre-juros`)
    - `static boolean contains(String trackSlug, String lessonSlug)`
    - `static int totalLessons()` (retorna `25`)
    - `static Optional<Track> findTrack(String trackSlug)`
  - `MonthlyRate`:
    - `static BigDecimal ofAnnualPercent(BigDecimal annualPercent)` (`MathContext(20, HALF_EVEN)`, tolerância `1E-19`, máx. 100 iterações; `0` → `BigDecimal.ZERO`; `<= -100` lança `IllegalArgumentException`).
    - `static BigDecimal annualFromMonthly(BigDecimal monthlyRate)` (`((1 + i_m)^12 - 1) × 100`, sem arredondamento prematuro).

- [ ] **Step 1: Escrever os testes:**

```java
// LearningCatalogTest
@Test void hasFiveTracksWithFiveUniqueValidSlugs() {
    assertThat(LearningCatalog.tracks()).hasSize(5);
    assertThat(LearningCatalog.totalLessons()).isEqualTo(25);
    for (var track : LearningCatalog.tracks()) {
        assertThat(track.slug()).matches("^[a-z0-9-]{1,64}$");
        assertThat(track.lessons()).hasSize(5).doesNotHaveDuplicates();
        track.lessons().forEach(l -> assertThat(l).matches("^[a-z0-9-]{1,64}$"));
    }
    assertThat(LearningCatalog.contains("renda-fixa-basico", "protecao-do-fgc")).isTrue();
    assertThat(LearningCatalog.contains("renda-fixa-basico", "inexistente")).isFalse();
}

// MonthlyRateTest
@ParameterizedTest
@ValueSource(strings = {"0", "10", "12", "100", "-5"})
void roundTripsAnnualRate(String rate) {
    BigDecimal annual = new BigDecimal(rate);
    BigDecimal monthly = MonthlyRate.ofAnnualPercent(annual);
    assertThat(MonthlyRate.annualFromMonthly(monthly)).isCloseTo(annual, within(new BigDecimal("1E-12")));
}
@Test void zeroReturnsExactZeroAndMinusHundredThrows() {
    assertThat(MonthlyRate.ofAnnualPercent(BigDecimal.ZERO)).isEqualTo(BigDecimal.ZERO);
    assertThatThrownBy(() -> MonthlyRate.ofAnnualPercent(new BigDecimal("-100")))
            .isInstanceOf(IllegalArgumentException.class);
}
```

- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*learn.domain*'`. Expected: FAIL.
- [ ] **Step 3: Implementar** `LearningCatalog` e `MonthlyRate` (D3).
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(learn): add learning catalog and monthly rate helper`.

### Task 5: Os 4 simuladores puros em `learn/domain`

**Files:**

- Create: `api/src/main/java/br/com/liberdadefamilia/learn/domain/CompoundSimulator.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/learn/domain/CashVsInstallmentsSimulator.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/learn/domain/DebtVsSaveSimulator.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/learn/domain/ReservePlannerSimulator.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/learn/domain/SimulationModels.java` _(records de entrada/saída e enums)_
- Test: `CompoundSimulatorTest.java`, `CashVsInstallmentsSimulatorTest.java`, `DebtVsSaveSimulatorTest.java`, `ReservePlannerSimulatorTest.java` em `api/src/test/java/br/com/liberdadefamilia/learn/domain/`

**Interfaces:**

- Consumes: `MonthlyRate` (Task 4).
- Produces:
  - `CompoundSimulator.simulate(CompoundInput) → CompoundResult`:
    - `CompoundInput(BigDecimal initialAmount, BigDecimal monthlyContribution, BigDecimal annualRatePercent, int years, @Nullable BigDecimal annualInflationPercent)`
    - `CompoundResult(BigDecimal grossTotal, BigDecimal totalContributed, BigDecimal interestEarned, @Nullable BigDecimal realTotal, @Nullable BigDecimal annualRealRatePercent, List<CompoundYearRow> yearlyRows)`
    - `CompoundYearRow(int year, BigDecimal grossBalance, BigDecimal totalContributed, BigDecimal interestEarned, @Nullable BigDecimal realBalance)`
  - `CashVsInstallmentsSimulator.simulate(CashVsInstallmentsInput) → CashVsInstallmentsResult`:
    - `CashVsInstallmentsInput(BigDecimal fullPrice, BigDecimal cashDiscountPercent, int installments, BigDecimal annualYieldPercent, boolean firstInstallmentToday)`
    - `enum CashComparison { CASH_LOWER_PV, INSTALLMENTS_LOWER_PV, TIE }`
    - `CashVsInstallmentsResult(BigDecimal cashPrice, BigDecimal installmentAmount, BigDecimal installmentsPresentValue, BigDecimal pvDifference, BigDecimal endingBalance, BigDecimal breakEvenDiscountPercent, CashComparison comparison, List<InstallmentRow> schedule)`
    - `InstallmentRow(int month, BigDecimal balanceBefore, BigDecimal interestEarned, BigDecimal payment, BigDecimal balanceAfter)`
  - `DebtVsSaveSimulator.simulate(DebtVsSaveInput) → DebtVsSaveResult`:
    - `DebtVsSaveInput(BigDecimal debtBalance, BigDecimal monthlyDebtInterestPercent, BigDecimal monthlyBudgetAvailable, BigDecimal optionalExtraPayment, BigDecimal referenceAnnualYieldPercent)`
    - `enum DebtComparison { PAYOFF_HIGHER_NET, SAVE_HIGHER_NET, TIE, NO_EXTRA_PAYMENT }`
    - `DebtScenarioSummary(@Nullable Integer payoffMonths, boolean payoffExceedsLimit, boolean debtGrowsWarning, BigDecimal totalInterestPaid, BigDecimal endingSavings, BigDecimal endingDebt, BigDecimal netPosition)`
    - `DebtVsSaveResult(BigDecimal equivalentAnnualDebtPercent, int horizonMonths, DebtScenarioSummary payoffFirst, DebtScenarioSummary payBaseAndSave, BigDecimal netDifference, DebtComparison comparison, List<DebtSeriesRow> series)`
    - `DebtSeriesRow(int month, BigDecimal payoffFirstNet, BigDecimal payBaseAndSaveNet)`
  - `ReservePlannerSimulator.simulate(ReservePlannerInput) → ReservePlannerResult`:
    - `ReservePlannerInput(BigDecimal monthlyEssentialCost, int targetMonths, BigDecimal currentReserve, BigDecimal monthlyDeposit, @Nullable BigDecimal annualRealReturnPercent)`
    - `ReservePlannerResult(BigDecimal targetAmount, BigDecimal remainingGap, boolean alreadyReached, BigDecimal currentMonthsCovered, @Nullable Integer monthsWithoutReturn, boolean noDeposit, boolean exceedsHorizon, @Nullable Integer monthsWithRealReturn, boolean realReturnExceedsHorizon, List<ReserveSeriesRow> series)`
    - `ReserveSeriesRow(int month, BigDecimal balanceWithoutReturn, @Nullable BigDecimal balanceWithRealReturn)`
  - Constantes e fórmulas exatas conforme §5.6 da spec (`MAX_MONTHS = 600`; `H = 60` quando nenhum cenário de dívida quita; `currentMonthsCovered` escala `1` com `RoundingMode.DOWN`; série de reserva agrupada por ano quando `> 36` meses).

- [ ] **Step 1: Escrever os testes unitários** (todos cobrindo as fórmulas e casos de borda de §5.6):

| Classe                            | Testes obrigatórios                                                                                                                                                                                                                                                                                                                                                                                                                      |
| --------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `CompoundSimulatorTest`           | `prdRealRateExample` (`10%` e `4%` → `annualRealRatePercent = 5.77`); `zeroRateHasZeroInterest`; `zeroInflationMatchesGross`; `inflationAboveRateGivesNegativeRealRate`; `bothAmountsZeroReturnsZeros`; `matchesGrossOfVenturesInvestmentSimulator`; `compoundExtremeInputsDoNotOverflow` (`999999999.99`, `999999999.99`, `100.00`, `50` anos → sem exceção, `grossTotal.toPlainString()` sem `'E'`, ordem `10^24`)                     |
| `CashVsInstallmentsSimulatorTest` | `zeroDiscountAndZeroYieldIsTie`; `zeroDiscountAndPositiveYieldFavorsInstallmentsPv`; `positiveDiscountAndZeroYieldFavorsCashPv`; `firstInstallmentTodayRaisesPresentValue`; `breakEvenDiscountMatchesExactPv`; `supports2And48Installments`                                                                                                                                                                                              |
| `DebtVsSaveSimulatorTest`         | `equivalentAnnualRateFor10PercentMonthly` (`213.84`); `zeroExtraReturnsNoExtraPayment`; `zeroDebtInterestPaysLinearly`; `comparesScenarioAAndBWithSameMonthlyOutlay`; `debtThatNeverShrinksStopsWithoutInfiniteLoop` (`debtBalance=1000`, `10%/m`, `base=100`, `extra=0` → `debtGrowsWarning=true`, `payoffExceedsLimit=true`, `payoffMonths=null`); `zeroReferenceYieldAccumulatesWithoutInterest`; `exceeds600MonthsUsesCommonHorizon` |
| `ReservePlannerSimulatorTest`     | `alreadyReachedReturnsZeroMonths`; `zeroDepositReturnsNullWithoutReturnButCanConvergeWithRealReturn`; `exceeds600MonthsFlagsHorizon`; `currentMonthsCoveredFloorsToOneDecimal` (`10000 / 3000` → `3.3`, `19999 / 3000` → `6.6`); `positiveAndNegativeRealReturnSensitivity`; `seriesAggregatesYearlyOver36Months`                                                                                                                        |

- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*learn.domain*'`. Expected: FAIL.
- [ ] **Step 3: Implementar** os 4 simuladores puros e `SimulationModels` com validação apenas de invariantes matemáticos (validação de faixa HTTP fica na Task 6).
- [ ] **Step 4: Rodar e ver passar e conferir JaCoCo.** Run: `./gradlew test jacocoTestCoverageVerification --tests '*learn.domain*'`. Expected: PASS (≥ 90% line coverage em `learn.domain`).
- [ ] **Step 5: Commit** `feat(learn): add the four pure educational simulators`.

### Task 6: Endpoints `/learn/*`, progresso individual, `prefill` seguro e eventos públicos

**Files:**

- Create: `api/src/main/java/br/com/liberdadefamilia/learn/LearnLessonCompleted.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/learn/LearnProgressChanged.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/learn/LearnFacts.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/learn/internal/LearnProgressRepository.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/learn/internal/LearnProgressService.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/learn/internal/LearnFactsService.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/learn/internal/LearnPrefillService.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/learn/internal/LearnSimulationService.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/learn/internal/LearnController.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/learn/internal/LearnViews.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/learn/internal/LearnMemberListener.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/learn/internal/LearnNotFoundException.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/learn/internal/LearnRejectedException.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/learn/LearnProgressIT.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/learn/LearnPrefillIT.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/learn/LearnSimulationsIT.java`
- Modify: `api/src/test/java/br/com/liberdadefamilia/RoleMatrixIT.java`

**Interfaces:**

- Consumes: `LearningCatalog`, os 4 simuladores (Tasks 4–5), `InflationReference`, `IndicatorRates`, `ReserveSnapshotProvider` (Task 3), `Modules`.
- Produces:
  - Eventos públicos:
    - `record LearnLessonCompleted(UUID workspaceId, UUID membershipId, String trackSlug, String lessonSlug)`
    - `record LearnProgressChanged(UUID workspaceId, UUID membershipId)`
  - Interface pública `LearnFacts`:
    - `int completedLessonsCount(UUID workspaceId, UUID membershipId)`
    - `int completedTrackCount(UUID workspaceId, UUID membershipId)`
  - Rotas (todas `@RequiresModule(ModuleKey.LEARN)`, `@WorkspaceScoped(allow = {OWNER, ADULT, YOUTH, VIEWER})`, **zero** `@RequiresPlan`):
    - `GET /v1/workspaces/{ws}/learn/progress` → `200 LearnProgressView(int totalLessons, int totalCompleted, List<TrackProgressView> tracks)` onde `TrackProgressView(String trackSlug, int totalLessons, int completedCount, boolean completed, List<LessonProgressItem> lessons)` e `LessonProgressItem(String lessonSlug, Instant completedAt)`.
    - `PUT /v1/workspaces/{ws}/learn/tracks/{trackSlug}/lessons/{lessonSlug}` → `200 LessonProgressView(String trackSlug, String lessonSlug, Instant completedAt)`. Idempotente (`insert ... on conflict do nothing`); publica `LearnLessonCompleted` e `LearnProgressChanged` apenas quando `inserted == 1`.
    - `DELETE /v1/workspaces/{ws}/learn/tracks/{trackSlug}/lessons/{lessonSlug}` → `204`. Idempotente; publica `LearnProgressChanged` apenas quando `deleted == 1`.
    - `GET /v1/workspaces/{ws}/learn/prefill` → `200 LearnPrefillView(@Nullable PrefillRates rates, @Nullable PrefillReserve reserve, @Nullable PrefillPersonalInflation personalInflation)` (`personalInflation` sempre `null` na 14.1, D1).
    - `POST /v1/workspaces/{ws}/learn/simulations/{kind}` → `kind` ∈ `{"compound", "cash-vs-installments", "debt-vs-save", "reserve-planner"}`; outro valor → `404 learn.simulation-not-found`; violação de faixa (valores exatos de §5.6: dinheiro `0.00`/`0.01`..`999999999.99` máx. 2 casas, `years` `1..50`, `installments` `2..48`, `targetMonths` `1..24`, `cashDiscountPercent` `0..90`, `monthlyDebtInterestPercent` `0..50`, `annualInflationPercent` `-5..100`, `annualRealReturnPercent` `-5..30`, `annualRatePercent`/`annualYieldPercent`/`referenceAnnualYieldPercent` `0..100`) → `422 learn.simulation-invalid`.
  - `LearnMemberListener`: `@EventListener void on(MemberRemoved event)` remove linhas em `learning_lesson_progress` na mesma transação.
  - Serialização JSON: valores `BigDecimal` de dinheiro e percentual saem como texto decimal com 2 casas (`"1234.56"`), e `currentMonthsCovered` com 1 casa (`"3.3"`).

- [ ] **Step 1: Escrever os testes de integração:**

| Suite / Teste                                                   | Afirma                                                                                                                                                                                                                                                                       |
| --------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `LearnProgressIT.putIsIdempotentAndDoesNotRepublishEvent`       | 1º `PUT` insere e publica 1 `LearnLessonCompleted` e 1 `LearnProgressChanged`; 2º `PUT` devolve o mesmo `completedAt` e publica **0** eventos                                                                                                                                |
| `LearnProgressIT.deleteIsIdempotentAndOnlyPublishesWhenDeleted` | 1º `DELETE` retorna `204` e publica `LearnProgressChanged`; 2º retorna `204` e não publica                                                                                                                                                                                   |
| `LearnProgressIT.unknownSlugReturns404`                         | `PUT` e `DELETE` com trilha ou lição inválida → `404 learn.not-found`                                                                                                                                                                                                        |
| `LearnProgressIT.progressIsIsolatedPerMember`                   | membro A marca lição; membro B vê `totalCompleted = 0` e `DELETE` por B não afeta A                                                                                                                                                                                          |
| `LearnProgressIT.moduleOffBlocksEndpointsAndKeepsRows`          | com `learn` desligado, endpoints retornam `403`/`404`; religar restaura o progresso                                                                                                                                                                                          |
| `LearnProgressIT.memberRemovedDeletesProgress`                  | disparar remoção do membro apaga suas linhas de progresso                                                                                                                                                                                                                    |
| `LearnPrefillIT.youthNeverGetsReservePrefillEvenWithPlanningOn` | com `indicators` e `planning` ligados, `YOUTH` recebe `rates`, `reserve == null` e `personalInflation == null`                                                                                                                                                               |
| `LearnPrefillIT.adultsAndViewerGetRatesAndReserveWhenModulesOn` | `OWNER`, `ADULT` e `VIEWER` recebem `rates` e `reserve` com os valores corretos; `personalInflation == null`                                                                                                                                                                 |
| `LearnPrefillIT.disabledModulesReturnNullSections`              | com `indicators` e `planning` desligados, `rates == null` e `reserve == null`                                                                                                                                                                                                |
| `LearnSimulationsIT.runsAllFourKindsAndStoresNothing`           | testa os 4 `kind` com resposta esperada e contagem de linhas inalterada; `POST .../simulations/other` → `404 learn.simulation-not-found`; faixas inválidas (ex.: `years = 51`, `installments = 1`, `targetMonths = 25`, `3 casas decimais`) → `422 learn.simulation-invalid` |
| `RoleMatrixIT`                                                  | os 4 papéis acessam `/learn/progress`, `/learn/prefill` e `/learn/simulations/compound` mesmo no plano `FREE`                                                                                                                                                                |

- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*Learn*IT' --tests '*RoleMatrixIT'`. Expected: FAIL.
- [ ] **Step 3: Implementar** todas as classes listadas acima, sem `@RequiresPlan`, sem logar inputs de simulação, mantendo guarda dupla `YOUTH` em `LearnPrefillService` (D4).
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(learn): add progress, prefill and simulation endpoints`.

### Task 7: Conquistas éticas (`gamification`) e tempo real (`live`)

**Files:**

- Modify: `api/src/main/java/br/com/liberdadefamilia/gamification/domain/AchievementKey.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/gamification/internal/AchievementListeners.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/gamification/internal/AchievementService.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/live/internal/LiveRelay.java`
- Modify: `web/src/features/gamification/messages.pt-BR.ts` _(labels das 2 novas chaves)_
- Test: `api/src/test/java/br/com/liberdadefamilia/gamification/LearnAchievementsIT.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/live/LearnLiveIT.java`

**Interfaces:**

- Consumes: `LearnLessonCompleted`, `LearnProgressChanged`, `LearnFacts` (Task 6).
- Produces:
  - `AchievementKey.FIRST_LESSON(Set.of(OWNER, ADULT, YOUTH, VIEWER), ModuleKey.LEARN, 0)`
  - `AchievementKey.FIRST_TRACK_COMPLETED(Set.of(OWNER, ADULT, YOUTH, VIEWER), ModuleKey.LEARN, 0)`
  - `AchievementListeners.on(LearnLessonCompleted)` (`AFTER_COMMIT`, `REQUIRES_NEW`, `silent = false`).
  - `AchievementListeners.on(ModuleToggled)` inclui `event.key() == ModuleKey.LEARN` (`silent = true`).
  - `LiveRelay.on(LearnProgressChanged)` → `send(event.workspaceId(), "learn-progress", null, new Member(event.membershipId()), ModuleKey.LEARN)`.
  - `gamificationMessages`: `'gamification.achievement.FIRST_LESSON.name': 'Primeira lição'`, `.hint: 'Conclua uma lição em Aprender.'`, `'gamification.achievement.FIRST_TRACK_COMPLETED.name': 'Primeira trilha concluída'`, `.hint: 'Conclua todas as lições de uma trilha em Aprender.'`.

- [ ] **Step 1: Escrever os testes:**

| Teste                                                             | Afirma                                                                                                                                                                          |
| ----------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `LearnAchievementsIT.grantsFirstLessonAndFirstTrackOnAfterCommit` | concluir 1ª lição concede `FIRST_LESSON` (`silent = false`); concluir as 5 lições da trilha concede `FIRST_TRACK_COMPLETED` (`silent = false`)                                  |
| `LearnAchievementsIT.youthAndViewerEarnLearnAchievements`         | `YOUTH` e `VIEWER` recebem as duas conquistas quando `learn` e `gamification` estão ligados                                                                                     |
| `LearnAchievementsIT.silentGrantWhenReEnablingModule`             | lição feita com `gamification` desligado é concedida com `silent = true` ao ligar `gamification` (e idem ao religar `learn`)                                                    |
| `LearnAchievementsIT.earnedStayVisibleWhenLearnIsTurnedOff`       | com `learn` desligado, conquista já ganha continua em `/gamification/achievements` e a não ganha some                                                                           |
| `LearnLiveIT.progressChangedReachesOnlySameMember`                | `LearnProgressChanged` envia `{"entity":"learn-progress"}` ao stream do próprio `membershipId` quando `learn` está ligado, e não envia a outro membro nem com `learn` desligado |

- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*LearnAchievementsIT' --tests '*LearnLiveIT'`. Expected: FAIL.
- [ ] **Step 3: Implementar** as alterações em `gamification`, `live` e `web/src/features/gamification/messages.pt-BR.ts`.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando + `./gradlew test --tests '*Gamification*' --tests '*Live*'`. Expected: PASS.
- [ ] **Step 5: Commit** `feat(gamification,live): add learn achievements and member live sync`.

### Task 8: Exportação LGPD pessoal (`FORMAT_VERSION` +1) e Política de Privacidade (`KEEPS_ACCEPTANCE`)

**Files:**

- Create: `api/src/main/java/br/com/liberdadefamilia/learn/ExportedLessonProgress.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/learn/LearnExport.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/learn/internal/LearnJdbcExport.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/privacy/internal/ExportService.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/privacy/internal/LegalDocuments.java`
- Modify: `api/src/test/java/br/com/liberdadefamilia/privacy/ExportIT.java`, `ExportMarketsIT.java`, `VentureExportIT.java` _(atualizar versão esperada)_
- Modify: `api/src/test/java/br/com/liberdadefamilia/privacy/LegalCurrentIT.java`, `DocumentsBillingIT.java`
- Create: `api/src/test/java/br/com/liberdadefamilia/privacy/LearnExportIT.java`
- Create: `web/src/features/legal/texts/privacy-2026-11.7.ts`
- Create: `web/src/features/legal/texts/privacy-2026-12.7.ts`
- Modify: `web/src/features/legal/legalConfig.ts`, `web/src/features/legal/messages.pt-BR.ts`, `web/src/features/legal/legalTexts.test.ts`

**Interfaces:**

- Produces:
  - `record ExportedLessonProgress(String trackSlug, String lessonSlug, Instant completedAt)`
  - `interface LearnExport { List<ExportedLessonProgress> of(UUID workspaceId, UUID membershipId); }` _(ignora se `learn` está ligado, igual a `AchievementJdbcExport`)_
  - `ExportService`:
    - `FORMAT_VERSION` `+1` sobre o valor de `main` (hoje `11` → `12`).
    - `writeMine`: `dados.json` ganha `learningProgress` (`[{ workspaceId, trackSlug, lessonSlug, completedAt }]`); novo arquivo `aprender-progresso.csv` com cabeçalho `familia;trilha;licao;concluida_em` via `CsvWriter` (UTF-8 com BOM, `;`, `\r\n`, neutralização de fórmula).
    - `writeFamily`: **não** inclui `learningProgress` nem `aprender-progresso.csv` (D5).
  - `LegalDocuments`:
    - `WITHOUT_BILLING` `PRIVACY` → `"privacy-2026-11.7"` (ou próximo `.N` livre na `main`).
    - `WITH_BILLING` `PRIVACY` → `"privacy-2026-12.7"` (ou próximo `.N` livre na `main`).
    - `KEEPS_ACCEPTANCE`: adiciona `"privacy-2026-11.7" -> "privacy-2026-11.6"` e `"privacy-2026-12.7" -> "privacy-2026-12.6"` (D6).
  - Texto da política (ambos os trilhos): explica em linguagem simples que o módulo opcional Aprender guarda apenas quais lições cada membro marcou como feitas (incluído na exportação pessoal e apagado ao sair ou excluir a conta) e que os simuladores não guardam os valores digitados.

- [ ] **Step 1: Escrever os testes:**

| Teste                                                                   | Afirma                                                                                                                                                                                                                              |
| ----------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `LearnExportIT.personalExportIncludesLearningProgressEvenWhenModuleOff` | com lição concluída e módulo `learn` desligado, `writeMine` traz `formatVersion` incrementado, chave `learningProgress` em `dados.json` e `aprender-progresso.csv` com cabeçalho `familia;trilha;licao;concluida_em` (BOM + `\r\n`) |
| `LearnExportIT.familyExportOmitsOtherMembersLearningProgress`           | `writeFamily` (`Dono`) contém `"learn"` em `modules`, mas **não** contém `learningProgress` em `dados.json` nem `aprender-progresso.csv`                                                                                            |
| `LegalCurrentIT` / `DocumentsBillingIT`                                 | versão `.7` está em vigor nos dois trilhos; quem aceitou `.6` recebe `acceptanceRequired = false` (`KEEPS_ACCEPTANCE`)                                                                                                              |
| `legalTexts.test.ts`                                                    | `.7` embutido nos dois trilhos, `latest.privacy = 'privacy-2026-12.7'`, menciona módulo Aprender e que simuladores não guardam valores                                                                                              |

- [ ] **Step 2: Rodar e ver falhar.** Run (em `api/`): `./gradlew test --tests '*LearnExportIT' --tests '*LegalCurrentIT' --tests '*DocumentsBillingIT'`. Expected: FAIL.
- [ ] **Step 3: Implementar** `LearnExport`, `LearnJdbcExport`, atualização de `ExportService`, `LegalDocuments` e os textos correspondentes em `web/src/features/legal/`.
- [ ] **Step 4: Rodar e ver passar.** Run: `./gradlew test --tests '*privacy*'` e `corepack pnpm --dir web test -- src/features/legal`. Expected: PASS.
- [ ] **Step 5: Commit** `feat(privacy): export personal learn progress and update privacy policy`.

### Task 9: OpenAPI, `schema.ts` e verificação final

**Files:**

- Create: `api/src/main/java/br/com/liberdadefamilia/learn/internal/LearnOpenApiConfig.java`
- Modify: `api/openapi.json` _(regerado)_
- Modify: `web/src/shared/api/schema.ts` _(regerado)_

**Interfaces:**

- Produces:
  - `LearnOpenApiConfig`: garante `allOf + nullable: true` (D10) em todas as referências nullable de `LearnPrefillView` (`rates`, `reserve`, `personalInflation`) e nos campos/objetos nullable dos simuladores.
  - `api/openapi.json` e `web/src/shared/api/schema.ts` sincronizados, incluindo `"learn"` em `ModuleKey` e `allowableValues` de `/v1/workspaces/{ws}/modules/{key}`, além de `FIRST_LESSON` e `FIRST_TRACK_COMPLETED` em `AchievementKey`.

- [ ] **Step 1: Implementar `LearnOpenApiConfig`** seguindo o padrão de `IndicatorsOpenApiConfig`.
- [ ] **Step 2: Regerar o contrato.** Run: `UPDATE_OPENAPI=true ./gradlew test --rerun --tests '*OpenApiDriftIT'` (em `api/`), depois `corepack pnpm --dir web gen:api`.
- [ ] **Step 3: Conferir tudo.** Run: `./gradlew build` (em `api/` — roda Modulith, testes e JaCoCo 0.80/0.90) e `corepack pnpm --dir web typecheck`. Expected: PASS.
- [ ] **Step 4: Commit** `chore(learn): sync openapi contract and generated web types`.
