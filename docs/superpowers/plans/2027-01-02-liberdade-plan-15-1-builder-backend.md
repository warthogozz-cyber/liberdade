# Liberdade · Plano 15.1: Construtor — motor de fórmulas Java, persistência e API — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** a primeira entrega do Plano 15 (backend completo e motor de fórmulas determinístico do módulo opcional `builder`, issue [#4](https://github.com/warthogozz-cyber/liberdade/issues/4) RF-03).

- Cria o módulo opcional `ModuleKey.BUILDER` (wire `"builder"`), desligado por padrão em famílias novas (S2), seguindo a blindagem de `ventures` (`YOUTH` recebe `403` em toda a API; `OWNER`/`ADULT` gerenciam; `VIEWER` lê e avalia).
- Entrega o motor de fórmulas próprio e determinístico em `builder/domain` (zero `eval`, zero float IEEE-754): lexer + parser AST + grafo DAG com detecção de ciclos + limites anti-DoS + `BigDecimal` (`MathContext.DECIMAL128`, `HALF_EVEN`) + 9 funções PT-BR (e aliases EN) + fixture compartilhada `docs/fixtures/builder-parity.json` (≥ 40 casos), com JaCoCo ≥ 90% em `builder/domain`.
- Entrega os **5 modelos prontos Brasil-first** (`BoardTemplates`), a migração `V70__builder.sql` (`builder_boards`, `created_by ON DELETE SET NULL`, cascata em `FamilyPurgeJob`), CRUD completo com controle otimista (`version`), limite freemium de **2 quadros ativos no plano `FREE`** (aberto enquanto a cobrança estiver desligada) e campo `binding` já previsto no contrato.
- Integra auditoria de exclusão (`BOARD`), SSE ao vivo (`entity = "builder"`, audiência `NoYouth`), exportação LGPD (`FORMAT_VERSION` `16 → 17`, `construtor-quadros.csv` e `builderBoards` em `dados.json`), Política de Privacidade `.8` nos dois trilhos com `LegalDocuments.KEEPS_ACCEPTANCE` e contrato OpenAPI/TS sincronizado.

**Architecture:**

- **Novo módulo Spring Modulith `br.com.liberdadefamilia.builder`:** `allowedDependencies = {"workspace", "billing", "shared"}` nesta entrega (na `15.3`, acrescenta `"indicators", "ledger", "planning"` para variáveis conectadas somente-leitura).
- **`privacy`, `live` e `audit`:** acrescentam `"builder"` em `allowedDependencies`; nenhum módulo inferior conhece `builder` (zero ciclos em `ApplicationModulesTest`).
- **Armazenamento:** `builder_boards` guarda metadados relacionais (`title`, `template_slug`, `archived_at`, `version`, `created_by`) e `definition jsonb` (`schema_version = 1`) validado e reavaliado atomicamente pelo domínio Java.
- **Web mínimo nesta entrega:** apenas os tipos regerados por `gen:api` (`web/src/shared/api/schema.ts`) e os textos da Política de Privacidade `.8` em `web/src/features/legal/`. O motor TS espelhado e a UI reativa ficam na `15.2`; variáveis conectadas, gráficos e E2E ficam na `15.3`.

**Tech Stack:** o mesmo do repositório (Java 25, Spring Boot, Spring Modulith, JdbcClient, Flyway, PostgreSQL 18 / Testcontainers, JUnit 5, AssertJ, JaCoCo, springdoc OpenAPI, `corepack pnpm --dir web gen:api`). Sem dependências novas.

**Spec:** [Spec do Plano 15](../specs/2027-01-02-liberdade-plan-15-construtor-design.md). Este plano cobre a entrega **15.1** (§5.1–§5.6, §5.9 e parte backend de §7). O motor TS e telas ficam na `15.2`; variáveis conectadas, gráficos `EChart` e E2E na `15.3`. O spec é a autoridade.

## Pré-requisito de execução

Antes da Task 1, conferir contra a `main` (atualmente em `1b7912f`):

- **Flyway sequencial (`out-of-order = false`):** a última migração na `main` é `V60__learn.sql`. Criar `V70__builder.sql` mantendo **todos** os valores existentes de `workspace_modules_module_key_check` (`'planning', 'indicators', 'gamification', 'ventures', 'markets', 'learn', 'builder'`) e `audit_events_target_type_check` (todos os de `V42` + `'BOARD'`).
- **`FORMAT_VERSION` em `ExportService.java`:** está em `16`; incrementar para `17`.
- **`LegalDocuments.java`:** `WITHOUT_BILLING` aponta `privacy-2026-11.7` e `WITH_BILLING` aponta `privacy-2026-12.7`. Subir para `.8` encadeado em `KEEPS_ACCEPTANCE` sobre `.7`.
- **`corepack pnpm --dir web typecheck` após `gen:api`:** confirmar se incluir `'builder'` em `ModuleKey` no `schema.ts` exige ajuste em algum mapa exaustivo no frontend (ex.: `OPTIONAL_MODULES` permanece intacto até a `15.2` ou é verificado pelo compilador).

## Decisões deste plano (D1 a D10)

- **D1. Motor próprio determinístico (sem HyperFormula):** toda a gramática, lexer, AST, DAG e aritmética vivem em `br.com.liberdadefamilia.builder.domain` (zero Spring/JDBC/reflection/`ScriptEngine`). Toda operação intermediária usa `MathContext.DECIMAL128` (34 dígitos, `RoundingMode.HALF_EVEN`); saída formatada por tipo (`MONEY` e `PERCENT` em 2 casas `HALF_EVEN`; `NUMBER` até 4 casas sem zeros supérfluos).
- **D2. Separador de argumentos `;` e decimal `,` ou `.`:** o separador de argumentos em fórmulas é exclusivamente `;` (padrão PT-BR). O lexer aceita `.` ou `,` entre dígitos como separador decimal e rejeita separador de milhar dentro de expressões, eliminando ambiguidade.
- **D3. Potência determinística segura (`^`):** expoentes inteiros em `[-600, 600]` usam exponenciação binária em `DECIMAL128` (`0^0` e `0^(-n)` → `DOMAIN_ERROR`; `|exp| > 600` → `OVERFLOW`). Expoentes fracionários em `[-100, 100]` com `base > 0` usam `exp(exp * ln(base))` com redução de argumento e série de `atanh`/Taylor em 38 dígitos arredondados para `DECIMAL128` (mesmo algoritmo espelhado em TS na `15.2`). Qualquer resultado com `|valor| > 10^24` retorna `OVERFLOW`.
- **D4. Short-circuit e `SEERRO` seguro:** `SE`, `E` e `OU` avaliam preguiçosamente (evitando `DIV_ZERO` em `SE(pessoas > 0; total / pessoas; 0)`). `SEERRO(expr; alt)` captura erros recuperáveis (`DIV_ZERO`, `DOMAIN_ERROR`, `TYPE_ERROR`, `OVERFLOW`, `UNKNOWN_REF`, `DISCONNECTED_BINDING`), mas **nunca** engole `CYCLE` nem `LIMIT_EXCEEDED`.
- **D5. Limite freemium espelhando `GoalService`:** `FREE_ACTIVE_BOARDS = 2`, checado sob `pg_advisory_xact_lock("builder:" + ws)` quando `plans.legalSetEnabled() && plans.current(workspaceId).key() == PlanKey.FREE`. Arquivados não contam; teto técnico `MAX_BOARDS_PER_WORKSPACE = 50` vale para todos os planos. Enquanto a cobrança estiver desligada, o limite de 2 não se aplica.
- **D6. Contrato de `binding` já pronto para `15.3`:** `BoardDefinition` já inclui `mode` (`MANUAL | FORMULA | CONNECTED`) e `binding` (`source`, `fallbackValue`, `snapshot`) no schema JSON e OpenAPI. Na `15.1`, enviar uma variável nova com `mode = CONNECTED` retorna `422 builder.binding-not-supported` até `15.3` ativar `BuilderBindingResolver` (mas o avaliador puro já sabe ler `binding.snapshot.value` / `fallbackValue` / `DISCONNECTED_BINDING`!).
- **D7. Auditoria apenas em exclusão definitiva (`BOARD`):** espelhando `VentureDeleted`, apenas `DELETE /boards/{id}` grava `builder.board_deleted` (`target_type = "BOARD"`, `metadata = Map.of()`). Edições e duplicações não poluem `audit_events`.
- **D8. Controle otimista (`version`):** `PUT /boards/{id}` exige `version` atual e usa `WHERE id = :id AND workspace_id = :ws AND version = :version`; divergência retorna `409 builder.version-conflict` sem sobrescrever em silêncio.
- **D9. Exportação LGPD com neutralização de fórmula CSV:** `writeFamily` inclui `builderBoards` em `dados.json` e `construtor-quadros.csv` (UTF-8 BOM, `;`, `\r\n`, via `CsvWriter` que neutraliza `=`, `+`, `-`, `@`). `writeMine` inclui `builderBoards` criados pela participação (omitindo `YOUTH`), seguindo `venturesCreatedBy`.
- **D10. Política de privacidade `.8` em `KEEPS_ACCEPTANCE`:** atualiza ambos os trilhos (`privacy-2026-11.8` e `privacy-2026-12.8`) sem exigir novo aceite bloqueante de famílias existentes, incluindo os arquivos correspondentes em `web/src/features/legal/` na Task 8 para manter `legalTexts.test.ts` verde.

## Global Constraints

- **Proteção ao Jovem (US-10):** `YOUTH` recebe `403` em todas as rotas `/v1/workspaces/{ws}/builder/**`, nunca recebe SSE (`new NoYouth()`) e nunca vê quadros em `writeMine`.
- **Sem logs de dados da família:** nunca logar títulos de quadros, fórmulas, nomes de variáveis ou valores calculados em logs ou `metadata` de auditoria.
- **Precisão numérica (ADR-0006):** zero `double`/`float` em `builder/domain`; apenas `BigDecimal` (`DECIMAL128`, `HALF_EVEN`) e saída em texto decimal plano (`toPlainString()`).
- **Cobertura JaCoCo:** mínimo `0.80` no bundle e `0.90` em `br.com.liberdadefamilia.builder.domain*`.
- **Fronteiras:** `ApplicationModulesTest` deve passar sem ciclos nem violações.
- **Idioma:** PT-BR calmo e neutro em gênero em mensagens de erro, nomes/descrições de modelos e política de privacidade; inglês em código, SQL, endpoints e commits.

## Review Focus

1. **Ciclos e ataques anti-DoS nunca derrubam a JVM** (testes nas Tasks 3–4: `directAndIndirectCyclesReturnCycleErrorWithoutStackOverflow`, `rejectsDeepAstLargeExponentsAndExcessiveEvalOps`).
2. **`SEERRO` captura `DIV_ZERO` mas nunca engole `CYCLE` nem `LIMIT_EXCEEDED`** (teste na Task 4: `ifErrorCatchesDivZeroButPropagatesCycleAndLimit`).
3. **Limite freemium de 2 quadros ativos respeita cobrança desligada, arquivamento e plano `FAMILY`** (teste na Task 6: `freePlanCapsAtTwoActiveBoardsWhenBillingOnAndAllowsUnrestrictedWhenOff`).
4. **Blindagem total de `YOUTH` na API, SSE e exportação** (testes nas Tasks 6–8: `youthGets403OnAllBuilderEndpoints`, `builderLiveEventsNeverReachYouth`, `youthPersonalExportOmitsBuilderBoards`).
5. **Neutralização de fórmula CSV e cascata de exclusão de família (`FamilyPurgeJob`)** (testes nas Tasks 1 e 8: `familyPurgeJobCascadesBuilderBoards`, `exportNeutralizesFormulaPrefixedBoardTitleInCsv`).

---

### Task 1: Migração `V70__builder.sql`, `BuilderSchemaIT` e `docs/data-model.md`

**Files:**

- Create: `api/src/main/resources/db/migration/V70__builder.sql`
- Test: `api/src/test/java/br/com/liberdadefamilia/builder/BuilderSchemaIT.java`
- Modify: `docs/data-model.md` _(acrescentar seção da migração `V70__builder.sql`)_

**Interfaces:**

- Produces:
  - Tabela `builder_boards` com colunas exatas de §5.5 da spec (`id`, `workspace_id`, `title`, `description`, `template_slug`, `schema_version`, `definition jsonb`, `archived_at`, `version`, `created_by`, `created_at`, `updated_at`), `UNIQUE (workspace_id, id)` e `FOREIGN KEY (workspace_id, created_by) REFERENCES memberships (workspace_id, id) ON DELETE SET NULL (created_by)`.
  - Índice `builder_boards_by_workspace ON builder_boards (workspace_id, archived_at, updated_at DESC, id)`.
  - `workspace_modules_module_key_check` incluindo `'builder'`.
  - `audit_events_target_type_check` incluindo `'BOARD'`.

- [ ] **Step 1: Escrever os testes** em `BuilderSchemaIT`:

| Teste                                                | Afirma                                                                                                                                               |
| ---------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------- |
| `workspaceModulesAcceptsBuilderAndAuditAcceptsBoard` | inserir `'builder'` em `workspace_modules` e `'BOARD'` em `audit_events` funciona; valores inválidos violam `check`                                  |
| `boardChecksEnforceTitleSlugSchemaAndVersion`        | título vazio ou > 80 chars, descrição > 240 chars, `template_slug` fora de `^[a-z0-9-]{1,64}$`, `schema_version != 1` e `version < 1` violam `check` |
| `deletingCreatorSetsCreatedByNullAndKeepsBoard`      | remover o `membership` criador define `created_by = NULL` sem apagar o quadro                                                                        |
| `familyPurgeJobCascadesBuilderBoards`                | marcar workspace com `deletion_requested_at` vencido e rodar `FamilyPurgeJob.purge()` remove todas as linhas da família em `builder_boards`          |

- [ ] **Step 2: Rodar e ver falhar.** Run (em `api/`): `./gradlew test --tests '*BuilderSchemaIT'`. Expected: FAIL (tabela não existe).
- [ ] **Step 3: Escrever `V70__builder.sql`** com o SQL exato de §5.5 da spec.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Documentar** a tabela e constraints em `docs/data-model.md`.
- [ ] **Step 6: Commit** `feat(builder): add builder_boards migration and module constraints`.

### Task 2: `ModuleKey.BUILDER`, `ModuleController` e fronteiras Spring Modulith

**Files:**

- Modify: `api/src/main/java/br/com/liberdadefamilia/workspace/ModuleKey.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/workspace/internal/ModuleController.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/builder/package-info.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/privacy/package-info.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/live/package-info.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/audit/package-info.java`
- Modify: `api/src/test/java/br/com/liberdadefamilia/workspace/ModulesIT.java`

**Interfaces:**

- Produces:
  - `ModuleKey.BUILDER` (`wire()` → `"builder"`).
  - `ModuleController.setModule`: `@Schema(allowableValues = {..., "learn", "builder"})`.
  - `builder/package-info.java`: `@ApplicationModule(allowedDependencies = {"workspace", "billing", "shared"})`.
  - `privacy`, `live` e `audit` acrescentam `"builder"` em `allowedDependencies`.

- [ ] **Step 1: Escrever o teste** em `ModulesIT`:
  - `builderModuleStartsOffAndOnlyAdultsToggle`: família nova lista `"builder"` com `enabled = false`; `YOUTH` e `VIEWER` recebem `403` no `PUT /modules/builder`; `OWNER` e `ADULT` ligam e desligam com `200` (gerando `ModuleToggled`).
- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*ModulesIT' --tests '*ApplicationModulesTest'`. Expected: FAIL.
- [ ] **Step 3: Implementar** `ModuleKey.BUILDER`, `ModuleController` e os 4 `package-info.java`.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS (zero ciclos ou violações Modulith).
- [ ] **Step 5: Commit** `feat(workspace): register builder module key and modulith boundaries`.

### Task 3: `builder/domain` — `DecimalMath`, `FormulaLexer` e `FormulaParser` (AST + limites anti-DoS)

**Files:**

- Create: `api/src/main/java/br/com/liberdadefamilia/builder/domain/BoardLimits.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/builder/domain/DecimalMath.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/builder/domain/FormulaError.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/builder/domain/FormulaValue.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/builder/domain/FormulaLexer.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/builder/domain/FormulaNode.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/builder/domain/FormulaParser.java`
- Test: `DecimalMathTest.java`, `FormulaLexerTest.java`, `FormulaParserTest.java` em `api/src/test/java/br/com/liberdadefamilia/builder/domain/`

**Interfaces:**

- Produces:
  - `BoardLimits`: constantes públicas (`MAX_DEFINITION_BYTES = 262_144`, `MAX_FORMULA_LENGTH = 500`, `MAX_AST_DEPTH = 20`, `MAX_AST_NODES = 128`, `MAX_VARIABLES = 50`, `MAX_TABLES = 5`, `MAX_COLUMNS_PER_TABLE = 12`, `MAX_ROWS_PER_TABLE = 100`, `MAX_SUMMARIES = 12`, `MAX_EVAL_OPS = 50_000`, `MAX_EVAL_MS = 200`, `MAX_BOARDS_PER_WORKSPACE = 50`, `FREE_ACTIVE_BOARDS = 2`, `MAX_MAGNITUDE = 1E24`, `MAX_INT_EXPONENT = 600`, `MAX_FRAC_EXPONENT = 100`).
  - `DecimalMath`: `MC = MathContext.DECIMAL128`, `add`, `subtract`, `multiply`, `divide`, `pow`, `round(BigDecimal, int)`, `abs`, `format(BigDecimal, ValueFormat)` (checando `MAX_MAGNITUDE`, `DIV_ZERO`, `DOMAIN_ERROR`, `OVERFLOW`).
  - `FormulaError(ErrorCode code, String detail)` com `enum ErrorCode { SYNTAX_ERROR, UNKNOWN_REF, CYCLE, DIV_ZERO, TYPE_ERROR, DOMAIN_ERROR, OVERFLOW, LIMIT_EXCEEDED, DISCONNECTED_BINDING }`.
  - `FormulaValue`: sealed interface (`NumberValue(BigDecimal)`, `TextValue(String)`, `BoolValue(boolean)`, `EmptyValue()`, `ErrorValue(FormulaError)` — `EmptyValue` é ignorado em `SOMA`/`MEDIA`/`MIN`/`MAX`/`CONTAR` e equivale a `0` em operadores aritméticos/comparação e `ARRED`/`ABS`).
  - `FormulaLexer.tokenize(String source)`: aceita literais decimais com `.` ou `,`, strings `"..."`, `;` como separador, operadores `+ - * / ^ = != <> < <= > >=`, palavras-chave case-insensitive (`E`, `OU`, `NAO`, `AND`, `OR`, `NOT`, `VERDADEIRO`, `FALSO`, `TRUE`, `FALSE`), identificadores `slug` e `tabela.coluna`.
  - `FormulaParser.parse(String source)`: recursive descent respeitando precedência de §5.3.2 (`OU` < `E` < `NAO` < comparação < `+ -` < `* /` < unário aritmético `+ -` < `^` com RHS `unary`, garantindo `NAO x > 0`, `-2 ^ 2 = -4` e `2 ^ -3 = 0.125`) e coletando referências (`Set<String> refs`), aplicando `MAX_FORMULA_LENGTH`, `MAX_AST_DEPTH` e `MAX_AST_NODES` (D1–D3).

- [ ] **Step 1: Escrever os testes unitários:**

| Classe              | Testes obrigatórios                                                                                                                                                                                                                                                                                                                   |
| ------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `DecimalMathTest`   | `halfEvenTieBreaking` (`2.5 → 2`, `3.5 → 4`, `1.005 → 1.00`, `1.015 → 1.02`); `integerPositiveAndNegativePow` (`(1 + 0.015)^(-24)`); `fractionalPowMatchesMonthlyRoot` (`(1 + 0.12)^(1/12) - 1` a 12 casas); `zeroPowZeroAndNegativeBaseFracPowFailDomain`; `rejectsLargeExponentsAndMagnitudeOverflow` (`abs(exp) > 600`, `> 10^24`) |
| `FormulaLexerTest`  | `normalizesPtBrCommaDecimalsAndSemicolonArgs`; `parsesTableColumnReferenceAndStringsWithEscapes`; `rejectsOverMaxLengthAndUnterminatedString`                                                                                                                                                                                         |
| `FormulaParserTest` | `respectsOperatorPrecedenceAndRightAssociativePow` (`-2 ^ 2 = -(2^2)`, `2 ^ -3 = 2 ^ (-3)`, `NAO x > 0 = NAO (x > 0)`); `supportsLogicalOperatorsAsInfixAndFunctionCalls`; `rejectsDeepAstLargeExponentsAndExcessiveAstNodes` (profundidade 21 e > 128 nós retornam `LIMIT_EXCEEDED`)                                                 |

- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*builder.domain*'`. Expected: FAIL.
- [ ] **Step 3: Implementar** `BoardLimits`, `DecimalMath`, `FormulaError`, `FormulaValue`, `FormulaLexer`, `FormulaNode` e `FormulaParser`.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(builder): add deterministic decimal math, lexer and ast parser`.

### Task 4: `builder/domain` — `BoardDefinition`, `DependencyGraph`, `FormulaEngine` e `BoardEvaluator`

**Files:**

- Create: `api/src/main/java/br/com/liberdadefamilia/builder/domain/BoardDefinition.java` _(records do quadro: `VariableDef`, `VariableBinding`, `BindingSnapshot`, `BindingSource`, `TableDef`, `ColumnDef`, `RowDef`, `SummaryDef`, `ChartDef`, enums `ValueType`, `VariableMode`, `ChartType`)_
- Create: `api/src/main/java/br/com/liberdadefamilia/builder/domain/BoardValidator.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/builder/domain/DependencyGraph.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/builder/domain/FormulaEngine.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/builder/domain/BoardEvaluator.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/builder/domain/EvaluationResult.java`
- Test: `BoardValidatorTest.java`, `BoardEvaluatorTest.java` em `api/src/test/java/br/com/liberdadefamilia/builder/domain/`

**Interfaces:**

- Consumes: `FormulaParser`, `DecimalMath`, `BoardLimits` (Task 3).
- Produces:
  - `BoardValidator.validate(BoardDefinition)`: checa slugs (`^[a-z][a-z0-9_]{0,49}$`), palavras reservadas proibidas, unicidade de namespaces (variáveis + resumos + tabelas não colidem), limites estruturais (`MAX_VARIABLES`, `MAX_TABLES`, `MAX_COLUMNS_PER_TABLE`, `MAX_ROWS_PER_TABLE`, `MAX_SUMMARIES`), coerência de `chart` (tabela e colunas existem) e formato de valores manuais.
  - `DependencyGraph`: constrói grafo DAG de nós `var:<slug>`, `col:<tableSlug>.<colSlug>` e `sum:<slug>`; executa ordenação topológica de Kahn; devolve ordem de avaliação e conjunto `cycleNodes`.
  - `FormulaEngine`: avalia AST com contador compartilhado de operações (`MAX_EVAL_OPS`) e deadline monotônico (`System.nanoTime()`, `MAX_EVAL_MS`). Implementa as 9 funções PT-BR + aliases EN (`SOMA`/`SUM`, `MEDIA`/`AVERAGE`/`AVG`, `MIN`, `MAX`, `CONTAR`/`COUNT`, `SE`/`IF`, `ARRED`/`ROUND`, `ABS`, `SEERRO`/`IFERROR`, além de `E`/`AND`, `OU`/`OR`, `NAO`/`NOT`).
  - `BoardEvaluator.evaluate(BoardDefinition) → EvaluationResult`: avalia na ordem topológica, aplica `binding.snapshot.value` → `fallbackValue` → `DISCONNECTED_BINDING` para variáveis `CONNECTED`, calcula `hasErrors`, `cycleNodes` e `hasOfficialIndicators`.

- [ ] **Step 1: Escrever os testes unitários:**

| Teste                                                                            | Afirma                                                                                                                                                                                                                                                  |
| -------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `BoardValidatorTest.rejectsDuplicateSlugsReservedWordsAndOverLimits`             | colisão variável/resumo, slug `e`/`se`, > 50 variáveis, > 5 tabelas, > 12 colunas, > 100 linhas, `chart` apontando coluna inexistente falham com código claro                                                                                           |
| `BoardEvaluatorTest.directAndIndirectCyclesReturnCycleErrorWithoutStackOverflow` | `a = b + 1`, `b = a + 1` e ciclo de 3 nós marcam todos com `CYCLE`, preenchem `cycleNodes`, e ainda avaliam uma variável independente `c = 10` normalmente                                                                                              |
| `BoardEvaluatorTest.ifErrorCatchesDivZeroButPropagatesCycleAndLimit`             | `SEERRO(10 / 0; 99)` retorna `99`; `SEERRO(ciclo; 0)` continua `CYCLE`; `SEERRO` sobre estouro de `MAX_EVAL_OPS` continua `LIMIT_EXCEEDED` (D4)                                                                                                         |
| `BoardEvaluatorTest.shortCircuitsIfAndOr`                                        | `SE(0 > 0; 1 / 0; 42)` retorna `42`; `FALSO E (1 / 0 = 1)` retorna `FALSO`; `VERDADEIRO OU (1 / 0 = 1)` retorna `VERDADEIRO`                                                                                                                            |
| `BoardEvaluatorTest.evaluatesTableRowFormulasAndAggregates`                      | coluna-fórmula usa outra coluna da mesma linha + variável do quadro; célula numérica vazia (`EmptyValue`) funciona como `0` em `material + mao_de_obra` mas é ignorada em `SOMA`/`MEDIA`/`MIN`/`MAX`/`CONTAR`; erros em célula se propagam para resumos |
| `BoardEvaluatorTest.rejectsExcessiveEvalOps`                                     | avaliador com orçamento reduzido aborta com `LIMIT_EXCEEDED` sem travar                                                                                                                                                                                 |

- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*builder.domain*'`. Expected: FAIL.
- [ ] **Step 3: Implementar** `BoardDefinition`, `BoardValidator`, `DependencyGraph`, `FormulaEngine`, `BoardEvaluator` e `EvaluationResult`.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(builder): add dag dependency graph, cycle detection and board evaluator`.

### Task 5: Os 5 modelos prontos (`BoardTemplates`) e a suíte compartilhada de paridade (`builder-parity.json`)

**Files:**

- Create: `api/src/main/java/br/com/liberdadefamilia/builder/domain/BoardTemplates.java`
- Create: `docs/fixtures/builder-parity.json`
- Test: `api/src/test/java/br/com/liberdadefamilia/builder/domain/BoardTemplatesTest.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/builder/domain/BuilderParityTest.java`

**Interfaces:**

- Consumes: `BoardDefinition`, `BoardValidator`, `BoardEvaluator` (Task 4).
- Produces:
  - `BoardTemplates`:
    - `record BoardTemplate(String slug, String title, String description, String category, boolean educationalNotice, BoardDefinition definition)`
    - Os 5 modelos exatos de §5.4 da spec: `rateio-despesas-casa`, `viagem-em-familia`, `reforma-ou-obra`, `festa-ou-evento`, `comparador-compras-financiamento` (`educationalNotice = true`).
    - `static List<BoardTemplate> all()`, `static Optional<BoardTemplate> find(String slug)`.
  - `docs/fixtures/builder-parity.json`: ≥ 40 casos de teste determinísticos em JSON simples (`id`, `description`, `definition`, `expectedVariables`, `expectedSummaries`, `expectedCells`, `expectedCycleNodes`), reutilizado integralmente pelo motor TS na `15.2`!

- [ ] **Step 1: Escrever `docs/fixtures/builder-parity.json` e os testes** `BoardTemplatesTest` e `BuilderParityTest`:
  - `BoardTemplatesTest`: afirma 5 modelos com slugs únicos `^[a-z0-9-]{1,64}$`, todos passam em `BoardValidator`, todos avaliam com `hasErrors == false`, e os valores numéricos esperados de cada modelo (ex.: `rateio-despesas-casa` soma total e parte igual/proporcional; `comparador-compras-financiamento` bate com Price).
  - `BuilderParityTest`: lê `../docs/fixtures/builder-parity.json` (com ≥ 40 casos cobrindo todas as funções PT-BR e aliases EN, `HALF_EVEN`, vírgula decimal PT-BR, potência negativa e fracionária, short-circuit, `SEERRO`, todos os `ErrorCode`, ciclos e os 5 modelos) e compara texto-a-texto cada valor e erro.
- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*BoardTemplatesTest' --tests '*BuilderParityTest'`. Expected: FAIL.
- [ ] **Step 3: Implementar `BoardTemplates`** (sem nomes comerciais, sem palavras de recomendação CVM, valores de exemplo claros e coerentes com §5.4).
- [ ] **Step 4: Rodar e ver passar + conferir JaCoCo ≥ 90% em `builder.domain`.** Run: `./gradlew test jacocoTestCoverageVerification --tests '*builder.domain*'`. Expected: PASS.
- [ ] **Step 5: Commit** `feat(builder): add 5 brazil-first templates and shared parity fixture`.

### Task 6: CRUD de quadros, limite freemium (`FREE` = 2 ativos), controle otimista e `RoleMatrixIT`

**Files:**

- Create: `api/src/main/java/br/com/liberdadefamilia/builder/BuilderBoardChanged.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/builder/BuilderBoardDeleted.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/builder/internal/BuilderBoardRepository.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/builder/internal/BuilderBoardService.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/builder/internal/BuilderController.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/builder/internal/BuilderViews.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/builder/internal/BuilderNotFoundException.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/builder/internal/BuilderRejectedException.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/builder/internal/BuilderLimitReachedException.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/builder/internal/BuilderConflictException.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/builder/BuilderBoardsIT.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/builder/BuilderAuthzIT.java`
- Modify: `api/src/test/java/br/com/liberdadefamilia/RoleMatrixIT.java`

**Interfaces:**

- Consumes: `BoardValidator`, `BoardEvaluator`, `BoardTemplates` (Tasks 4–5), `Plans`, `Modules`, `JsonMapper`.
- Produces:
  - Eventos públicos:
    - `record BuilderBoardChanged(UUID workspaceId, UUID boardId)`
    - `record BuilderBoardDeleted(UUID workspaceId, UUID boardId, UUID actorUserId)`
  - Rotas (todas `@RequiresModule(ModuleKey.BUILDER)`):
    - `GET /v1/workspaces/{ws}/builder/boards` (`OWNER`, `ADULT`, `VIEWER`) → `BoardsListView(List<BoardSummaryView> boards, int activeCount, int freeLimit, boolean limitReached, boolean connectedVariablesAvailable)`
    - `GET /v1/workspaces/{ws}/builder/templates` (`OWNER`, `ADULT`, `VIEWER`) → `TemplatesListView(List<TemplateView> templates)`
    - `POST /v1/workspaces/{ws}/builder/boards` (`OWNER`, `ADULT`) → `201 BoardDetailView`
    - `GET /v1/workspaces/{ws}/builder/boards/{id}` (`OWNER`, `ADULT`, `VIEWER`) → `200 BoardDetailView`
    - `PUT /v1/workspaces/{ws}/builder/boards/{id}` (`OWNER`, `ADULT`) → `200 BoardDetailView` (`409 builder.version-conflict` em conflito de `version`)
    - `POST /v1/workspaces/{ws}/builder/boards/{id}/duplicate` (`OWNER`, `ADULT`) → `201 BoardDetailView`
    - `POST /v1/workspaces/{ws}/builder/boards/{id}/archive` (`OWNER`, `ADULT`) → `200 BoardDetailView`
    - `POST /v1/workspaces/{ws}/builder/boards/{id}/unarchive` (`OWNER`, `ADULT`) → `200 BoardDetailView`
    - `DELETE /v1/workspaces/{ws}/builder/boards/{id}` (`OWNER`, `ADULT`) → `204`
    - `POST /v1/workspaces/{ws}/builder/evaluate` (`OWNER`, `ADULT`, `VIEWER`) → `200 EvaluationResult` (efêmero, não grava no banco)
  - Exceções (DomainException → RFC 9457):
    - `BuilderNotFoundException` (`404 builder.not-found`)
    - `BuilderRejectedException` (`422 builder.invalid`, `422 builder.too-many-boards`, `422 builder.binding-not-supported`)
    - `BuilderLimitReachedException` (`403 builder.limit-reached`, espelhando `GoalLimitReachedException`)
    - `BuilderConflictException` (`409 builder.version-conflict`)
  - Lock transacional: `select pg_advisory_xact_lock(hashtextextended('builder:' || :ws::text, 0))` antes de criar/duplicar/desarquivar (mesmo padrão de `GoalRepository.lockFamily`).

- [ ] **Step 1: Escrever os testes de integração:**

| Suite / Teste                                                                            | Afirma                                                                                                                                                                                          |
| ---------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `BuilderBoardsIT.createsFromTemplateUpdatesDuplicatesArchivesAndDeletes`                 | ciclo completo CRUD; `PUT` incrementa `version`; conflito de `version` devolve `409 builder.version-conflict`; `evaluate` não cria linhas                                                       |
| `BuilderBoardsIT.freePlanCapsAtTwoActiveBoardsWhenBillingOnAndAllowsUnrestrictedWhenOff` | com cobrança ligada + `FREE`: 1º e 2º quadros → `201`, 3º → `403 builder.limit-reached`; arquivar um libera vaga; desarquivar o 3º → `403`; no `FAMILY` (ou cobrança desligada) cria 3+ quadros |
| `BuilderBoardsIT.moduleOffBlocksEndpointsAndKeepsBoards`                                 | com `builder` desligado, endpoints retornam `403` (`module.disabled`); religar devolve os quadros intactos                                                                                      |
| `BuilderBoardsIT.rejectsOversizedDefinitionAndConnectedBindingIn151`                     | payload > 256 KB → `422`; `mode = CONNECTED` → `422 builder.binding-not-supported` na `15.1` (D6)                                                                                               |
| `BuilderAuthzIT.youthGets403OnAllBuilderEndpoints`                                       | `YOUTH` recebe `403` em `GET /boards`, `GET /templates`, `GET /boards/{id}`, `POST /evaluate`, `POST /boards`, `PUT`, `DELETE`                                                                  |
| `BuilderAuthzIT.viewerReadsAndEvaluatesButCannotMutate`                                  | `VIEWER` recebe `200` em `GET` e `POST /evaluate`, e `403` em `POST /boards`, `PUT`, `duplicate`, `archive`, `unarchive`, `DELETE`                                                              |
| `RoleMatrixIT`                                                                           | acrescentar entradas do Construtor na matriz global de papéis                                                                                                                                   |

- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*Builder*IT' --tests '*RoleMatrixIT'`. Expected: FAIL.
- [ ] **Step 3: Implementar** eventos, repository, service, controller, views e exceções.
- [ ] **Step 4: Rodar e ver passar.** Mesmo comando. Expected: PASS.
- [ ] **Step 5: Commit** `feat(builder): add board crud, templates endpoint, freemium cap and authz`.

### Task 7: Auditoria (`BOARD`) e sincronização ao vivo (`LiveRelay`, `NoYouth`)

**Files:**

- Modify: `api/src/main/java/br/com/liberdadefamilia/audit/internal/AuditListeners.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/live/internal/LiveRelay.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/audit/BuilderAuditIT.java`
- Test: `api/src/test/java/br/com/liberdadefamilia/live/BuilderLiveIT.java`

**Interfaces:**

- Consumes: `BuilderBoardChanged`, `BuilderBoardDeleted` (Task 6).
- Produces:
  - `AuditListeners.on(BuilderBoardDeleted)`: `record(event.workspaceId(), event.actorUserId(), "builder.board_deleted", "BOARD", event.boardId(), Map.of())` (D7).
  - `LiveRelay.on(BuilderBoardChanged)` e `LiveRelay.on(BuilderBoardDeleted)` (`AFTER_COMMIT`):
    `send(event.workspaceId(), "builder", event.boardId(), new NoYouth(), ModuleKey.BUILDER)`.

- [ ] **Step 1: Escrever os testes:**

| Teste                                                        | Afirma                                                                                                                                                                                                       |
| ------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `BuilderAuditIT.auditsBoardDeletionWithoutSensitiveMetadata` | `DELETE /builder/boards/{id}` grava `builder.board_deleted` (`target_type = "BOARD"`, `metadata = {}`); `POST`/`PUT` não gravam em `audit_events`                                                            |
| `BuilderLiveIT.builderLiveEventsNeverReachYouth`             | `BuilderBoardChanged` e `BuilderBoardDeleted` enviam `{"entity":"builder","id":"..."}` para `OWNER`, `ADULT` e `VIEWER` com `builder` ligado, **nunca** para `YOUTH`, e nada quando `builder` está desligado |

- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*BuilderAuditIT' --tests '*BuilderLiveIT'`. Expected: FAIL.
- [ ] **Step 3: Implementar** listeners em `AuditListeners` e `LiveRelay`.
- [ ] **Step 4: Rodar e ver passar.** Run: `./gradlew test --tests '*Audit*' --tests '*Live*'`. Expected: PASS.
- [ ] **Step 5: Commit** `feat(audit,live): audit board deletion and relay builder live updates without youth`.

### Task 8: Exportação LGPD (`FORMAT_VERSION` `16 → 17`) e Política de Privacidade (`.8`, `KEEPS_ACCEPTANCE`)

**Files:**

- Create: `api/src/main/java/br/com/liberdadefamilia/builder/ExportedBoard.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/builder/BuilderExport.java`
- Create: `api/src/main/java/br/com/liberdadefamilia/builder/internal/BuilderJdbcExport.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/privacy/internal/ExportService.java`
- Modify: `api/src/main/java/br/com/liberdadefamilia/privacy/internal/LegalDocuments.java`
- Create: `api/src/test/java/br/com/liberdadefamilia/privacy/BuilderExportIT.java`
- Modify: testes existentes em `api/src/test/java/br/com/liberdadefamilia/privacy/` que verificam `FORMAT_VERSION` (`16 → 17`: `ExportIT`, `ExportMarketsIT`, `ExportReceiptsIT`, `ExportShoppingListIT`, `ExportTemplatesIT`, `LearnExportIT`, `VentureExportIT`) e versão legal (`.7 → .8`: `DocumentsBillingIT`, `LegalCurrentIT`, `LegalDocumentsIT`)
- Create: `web/src/features/legal/texts/privacy-2026-11.8.ts`
- Create: `web/src/features/legal/texts/privacy-2026-12.8.ts`
- Modify: `web/src/features/legal/legalConfig.ts`, `web/src/features/legal/messages.pt-BR.ts`, `web/src/features/legal/legalTexts.test.ts` _(atualizar `latest.privacy` para `.8` tanto no teste `latestIsEmbedded` quanto no bloco `.7` → `.8`)_, `web/src/features/legal/PrivacyPolicyPage.test.tsx`, `web/src/features/legal/DocumentsGate.test.tsx`, `web/src/features/members/AcceptInvitationPage.test.tsx`, `web/src/mocks/data.ts` _(`PRIVACY` e `KEEPS_ACCEPTANCE`)_, `web/e2e/legal.spec.ts` _(`privacy-2026-12.8`)_

**Interfaces:**

- Produces:
  - `record ExportedBoard(UUID id, String title, @Nullable String description, @Nullable String templateSlug, int schemaVersion, Object definition, @Nullable Instant archivedAt, Instant createdAt, Instant updatedAt)`
  - `interface BuilderExport { List<ExportedBoard> boards(UUID workspaceId); List<ExportedBoard> boardsCreatedBy(UUID workspaceId, UUID membershipId); }` _(ignora se `builder` está ligado)_
  - `ExportService`:
    - `FORMAT_VERSION = 17` (de `16`).
    - `writeFamily`: `dados.json` ganha `builderBoards`; novo arquivo `construtor-quadros.csv` com cabeçalho `id;titulo;modelo;variaveis;tabelas;resumos;arquivado_em;criado_em;atualizado_em` via `CsvWriter` (BOM + `;` + `\r\n` + neutralização de fórmula).
    - `writeMine`: `dados.json` ganha `builderBoards` com `PersonalBoard(workspaceId, familyName, @JsonUnwrapped ExportedBoard)` (via `boardsCreatedBy`, filtrado por `if (!youth)` em `loadMine` para que mesmo um membro rebaixado para `YOUTH` não receba quadros do Construtor).
  - `LegalDocuments`:
    - `WITHOUT_BILLING` `PRIVACY` → `"privacy-2026-11.8"`; `WITH_BILLING` `PRIVACY` → `"privacy-2026-12.8"`.
    - `KEEPS_ACCEPTANCE`: `"privacy-2026-11.8" -> "privacy-2026-11.7"` e `"privacy-2026-12.8" -> "privacy-2026-12.7"` (D10).

- [ ] **Step 1: Escrever os testes:**

| Teste                                                                      | Afirma                                                                                                                                                                                           |
| -------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `BuilderExportIT.familyExportIncludesBuilderBoardsAndCsvEvenWhenModuleOff` | `writeFamily` devolve `formatVersion = 17`, `builderBoards` em `dados.json` (incluindo arquivados), `"builder"` em `modules` e `construtor-quadros.csv` com cabeçalho exato (UTF-8 BOM + `\r\n`) |
| `BuilderExportIT.exportNeutralizesFormulaPrefixedBoardTitleInCsv`          | quadro com título `"=SOMA(1;2)"` aparece neutralizado (`'=SOMA(1;2)`) em `construtor-quadros.csv` (D9)                                                                                           |
| `BuilderExportIT.youthPersonalExportOmitsBuilderBoards`                    | `writeMine` de `ADULT` criador traz `builderBoards`; `writeMine` de `YOUTH` devolve lista vazia                                                                                                  |
| `LegalCurrentIT` / `DocumentsBillingIT`                                    | versão `.8` ativa nos dois trilhos; quem aceitou `.7` recebe `acceptanceRequired = false` (`KEEPS_ACCEPTANCE`)                                                                                   |
| `legalTexts.test.ts`                                                       | `.8` presente nos dois trilhos, `latest.privacy = 'privacy-2026-12.8'`, menciona módulo Construtor, simulações em memória e variáveis conectadas                                                 |

- [ ] **Step 2: Rodar e ver falhar.** Run: `./gradlew test --tests '*BuilderExportIT' --tests '*LegalCurrentIT' --tests '*DocumentsBillingIT'` (em `api/`). Expected: FAIL.
- [ ] **Step 3: Implementar** `BuilderExport`, `BuilderJdbcExport`, `ExportService`, `LegalDocuments` e os textos em `web/src/features/legal/`.
- [ ] **Step 4: Rodar e ver passar.** Run: `./gradlew test --tests '*privacy*'` e `corepack pnpm --dir web test -- src/features/legal src/features/members/AcceptInvitationPage.test.tsx`. Expected: PASS.
- [ ] **Step 5: Commit** `feat(privacy): export builder boards v17 and update privacy policy to .8`.

### Task 9: `BuilderOpenApiConfig`, `openapi.json`, `schema.ts` e verificação final

**Files:**

- Create: `api/src/main/java/br/com/liberdadefamilia/builder/internal/BuilderOpenApiConfig.java`
- Modify: `api/openapi.json` _(regerado)_
- Modify: `web/src/shared/api/schema.ts` _(regerado)_

**Interfaces:**

- Produces:
  - `BuilderOpenApiConfig`: garante `allOf + nullable: true` (padrão de `LearnOpenApiConfig`) em referências nullable de `BoardDefinition` (`binding`, `snapshot`, `chart`) e `EvaluatedCell` (`error`).
  - `api/openapi.json` e `web/src/shared/api/schema.ts` sincronizados, incluindo `"builder"` em `ModuleKey` e `allowableValues` de `/v1/workspaces/{ws}/modules/{key}`.

- [ ] **Step 1: Implementar `BuilderOpenApiConfig`**.
- [ ] **Step 2: Regerar o contrato.** Run: `UPDATE_OPENAPI=true ./gradlew test --rerun --tests '*OpenApiDriftIT'` (em `api/`), depois `corepack pnpm --dir web gen:api`.
- [ ] **Step 3: Verificação completa.** Run:
  - `./gradlew build` (em `api/` — roda `ApplicationModulesTest`, todos os testes e JaCoCo `0.80` / `0.90`)
  - `corepack pnpm --dir web typecheck`
  - `corepack pnpm --dir web test -- src/features/legal`
    Expected: PASS em todos.
- [ ] **Step 4: Commit** `chore(builder): sync openapi contract and generated web types`.
