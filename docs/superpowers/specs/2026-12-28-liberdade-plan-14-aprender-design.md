# Plano 14: Central "Aprender" (design)

> **Status:** Em revisão · **Data:** 2026-12-28

**Base:** [PRD](../../prd.md) (RF-05, RF-06, RF-10, US-10, US-11 / S2, US-34, §7.6, §10),
[roadmap](../../roadmap.md) (fase 3 — trilhas e guias; fase 4 — referências),
[spec do Plano 8](2026-11-24-liberdade-plan-8-indicators-gamification-design.md) (`indicators`, `gamification`, `SourceStamp`),
[spec do Plano 9](2026-11-24-liberdade-plan-9-extra-income-tracks-design.md) (`ventures` e trilha de investimentos),
[spec de ajuda e dicas](2026-11-27-liberdade-help-and-tips-design.md) (`/mais/como-funciona`, `shared/help`, cobertura de rotas),
[spec do Plano 12](2026-11-29-liberdade-plan-12-ficha-tecnica-design.md) (estrutura e numeração de migrações),
[ADR-0006](../../adr/0006-money-representation.md),
[ADR-0016](../../adr/0016-live-sync-sse-in-process.md).

## 1. Intenção e porquê

Hoje o app já ajuda a família a registrar gastos, planejar o orçamento, acompanhar indicadores oficiais e simular projetos de renda extra, mas o conhecimento financeiro ainda está espalhado em pedaços pequenos:

- `/mais/como-funciona` ([`HowItWorksPage.tsx`](../../../web/src/features/help/HowItWorksPage.tsx)) explica **como usar o app** (telas, papéis, offline, ao vivo e 7 palavras básicas), não educação financeira estruturada;
- `/mais/projetos/investimentos` ([`InvestmentsPage.tsx`](../../../web/src/features/ventures/investments/InvestmentsPage.tsx)) traz um panorama de 5 tipos de aplicação e um simulador de juros compostos ([`InvestmentSimulatorPage.tsx`](../../../web/src/features/ventures/investments/InvestmentSimulatorPage.tsx)), mas fica escondido dentro do módulo `ventures` (que não aparece para `YOUTH` e depende de a família ligar Projetos);
- não existem trilhas guiadas por tema, checklist prático de lições, simuladores do dia a dia (à vista × parcelado, quitar dívida × guardar, planejador de reserva), curadoria de fontes oficiais nem glossário pesquisável ampliado.

A **Central "Aprender"** reúne educação financeira prática, calma e independente em um módulo opcional próprio (`learn`), totalmente gratuito e aberto a todos os papéis da família — inclusive Jovem e Leitor. **Sucesso:** qualquer membro abre `/mais/aprender`, conclui trilhas no próprio ritmo, simula decisões comuns com contas transparentes vindas do servidor e consulta fontes oficiais e definições simples, sem nunca ver recomendação de produto ou vazar dados dos adultos ao Jovem.

## 2. Objetivos, não-objetivos e antiobjetivos

**Objetivos**

1. Criar o módulo opcional `learn` (`ModuleKey.LEARN`, wire `"learn"`, rota `/mais/aprender/*`), **desligado por padrão** em famílias novas (S2), **100% Grátis** (sem `@RequiresPlan`) e acessível aos quatro papéis (`OWNER`, `ADULT`, `YOUTH`, `VIEWER`).
2. Entregar **5 trilhas estruturadas** (RF-05 e RF-06) em catálogo estático tipado (4–5 lições curtas e práticas com checklist por trilha), com progresso individual salvo por participação (`membership_id`).
3. Entregar **4 simuladores educativos** com cálculo puro no servidor em `BigDecimal` (`HALF_EVEN`, ≥90% de cobertura JaCoCo em `learn/domain`): juros compostos e tempo, à vista com desconto × parcelado, quitar dívida × guardar e planejador de reserva.
4. Oferecer **pré-preenchimento opcional e seguro** (`GET /v1/workspaces/{ws}/learn/prefill`) respeitando `AccountScope` / papel (Jovem nunca recebe reserva, orçamento ou custo mensal dos adultos; inflação percentual de preços da Feira segue a mesma regra dos Planos 10 e 13, pois não revela saldo nem orçamento). _(Decisão do desenho.)_
5. Publicar **curadoria de referências oficiais** (RF-10) com `SourceStamp` / data de revisão e **glossário ampliado pesquisável** (28 termos em linguagem simples, alinhado com `HowItWorksPage` e `ventures/investments/texts.ts`).
6. Adicionar **2 conquistas éticas** (`FIRST_LESSON` e `FIRST_TRACK_COMPLETED`) em `AchievementKey`, integradas via evento `AFTER_COMMIT`, e portabilidade LGPD (`aprender-progresso.csv` + JSON na exportação pessoal + exclusão em cascata).
7. Preservar `/mais/como-funciona` como ajuda de interface do app e `/mais/projetos/investimentos` intacto dentro de `ventures`.

**Não-objetivos**

- Vídeos, podcasts, quiz com nota, fórum, comentários, certificados ou IA generativa / chat (RF-11 fica fora).
- CMS, editor de conteúdo livre ou textos de lições armazenados no banco de dados.
- Recomendação personalizada de investimentos, carteiras modelo, ranking de bancos (RF-07) ou catálogo detalhado de ativos/cripto (RF-08).
- Transformar simulações em lançamentos, metas ou alterações automáticas no orçamento.
- Mover ou alterar os arquivos de `web/src/features/ventures/investments/`.
- Notificações push ou e-mail de lembrete de estudo.

**Antiobjetivos (falha mesmo que funcione)**

- Citar nome de banco, corretora, plataforma comercial, ativo, fundo, ticker ou produto específico; usar palavras de recomendação ("recomendamos", "melhor opção", "ideal para você", "indicamos", "garantido" fora do nome oficial do FGC).
- Prometer retorno esperado, sugerir "quanto deveria render" ou omitir o `Disclaimer` obrigatório em trilhas de investimento, simuladores e referências.
- Gamificação punitiva: sequências de estudo (streaks), perda de pontos, contagem regressiva, alertas de urgência ou frases de culpa.
- Vazar para `YOUTH` qualquer dado financeiro dos adultos (saldo da reserva, custo mensal médio ou orçamento).
- Quebrar o orçamento do pacote inicial (`check:chunks` < 200 KB gzip) ou violar fronteiras de módulos (Spring Modulith / `web/eslint/boundaries.js`).

## 3. Restrições

- **Conformidade CVM (inegociável):** todo conteúdo é estritamente educativo, sem recomendação nem promessa de rentabilidade. O componente [`Disclaimer`](../../../web/src/shared/ui/Disclaimer.tsx) ("Conteúdo educativo. Não é recomendação de investimento.") permanece fixo no topo da Central, da trilha `renda-fixa-basico`, de todos os simuladores e das referências oficiais. Antes do go-live, quem mantém confere a aderência às normas vigentes da CVM (Resoluções CVM 19 e 20/2021).
- **Papéis e proteção ao Jovem (US-10):** `OWNER`, `ADULT`, `YOUTH` e `VIEWER` leem todo o conteúdo, rodam simulações e salvam **o próprio** progresso de lições (salvar progresso de leitura nunca altera dinheiro da família, por isso `VIEWER` também grava o próprio progresso). Em `prefill`, `YOUTH` nunca recebe `reserve` (saldo da reserva ou custo mensal dos adultos), recebendo taxas públicas do Banco Central quando `indicators` está ligado — e, após a integração com o Plano 13.2, a variação percentual de preços da Feira quando permitida pelo plano Família. _(Decisão do desenho.)_
- **Módulo e plano (US-11 / S2):** `ModuleKey.LEARN` começa desligado para famílias novas; ligar/desligar continua restrito a `OWNER` e `ADULT` em `/mais/modulos`. Desligar oculta entradas e rotas sem apagar `learning_lesson_progress`. Nenhum endpoint de `learn` usa `@RequiresPlan`.
- **Matemática financeira no servidor:** cálculos dos 4 simuladores rodam em `learn/domain` com `BigDecimal`, `MathContext(20, RoundingMode.HALF_EVEN)` nas contas intermediárias e arredondamento final explícito (`HALF_EVEN`, 2 casas para dinheiro/percentual, 1 casa truncada para meses cobertos na reserva — igual a [`ReserveView.java`](../../../api/src/main/java/br/com/liberdadefamilia/planning/internal/ReserveView.java)).
- **Cobertura e qualidade:** JaCoCo exige mínimo `0.80` no bundle e `0.90` em `br.com.liberdadefamilia.*.domain*` ([`api/build.gradle.kts`](../../../api/build.gradle.kts#L142-L158)). `ApplicationModulesTest` deve passar sem ciclos.
- **Bundle inicial e carregamento sob demanda:** todas as rotas `/mais/aprender/*`, textos e gráficos (`echarts`, já presente em [`web/package.json`](../../../web/package.json)) carregam via `lazy`. Apenas `web/src/features/learn/register.ts` (5 linhas) entra no grafo de [`routes.tsx`](../../../web/src/app/routes.tsx). `check:chunks` deve passar.
- **Ajuda e copy:** respeitar [`helpCoverage.test.ts`](../../../web/src/app/helpCoverage.test.ts), [`messages.test.ts`](../../../web/src/shared/help/messages.test.ts) (dicas e passos de tour ≤140 caracteres, ≤2 frases, sem palavras de `LOSS`) e [`copyRules.ts`](../../../web/src/shared/help/testing/copyRules.ts). Linguagem PT-BR calma e neutra em gênero em toda a interface e prosa; identificadores de código, SQL, classes, endpoints e migrações em inglês.
- **Acessibilidade:** WCAG 2.2 AA, validação axe nos dois temas; todo gráfico tem tabela HTML equivalente acessível (`aria-hidden="true"` no contêiner do gráfico, seguindo [`EChart.tsx`](../../../web/src/features/dashboard/EChart.tsx)).
- **LGPD:** progresso educacional é dado pessoal de cada participação (exportado em JSON e CSV, removido em cascata na saída do membro ou exclusão da conta/família). Simulações são efêmeras (não gravadas no servidor nem em logs).
- **Offline:** leitura das trilhas, referências e glossário funciona sem rede depois que o chunk está em cache pelo service worker; simulações (cálculo no servidor) e alternância de conclusão de lição mostram aviso claro quando offline (sem fila offline).

## 4. Abordagens consideradas

| Abordagem                                                | Como funciona                                                                                                                                                                                                              | Prós                                                                                                                                                                                                           | Contras                                                                                                                                                                  | Decisão       |
| -------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------- |
| **Novo módulo opcional `learn` independente**            | `ModuleKey.LEARN`, `/mais/aprender/*`, pacote `br.com.liberdadefamilia.learn`, 100% Grátis, todos os papéis (incl. `YOUTH`). Mantém `/mais/como-funciona` como ajuda de UI e `/mais/projetos/investimentos` em `ventures`. | Separa ajuda de interface de alfabetização financeira; preserva S2 (liga/desliga sem apagar dados); libera conteúdo educativo para `YOUTH` sem abrir Projetos; isola o bundle; não quebra famílias existentes. | Mais uma entrada em `ModuleKey`, `OPTIONAL_MODULES`, `boundaries.js` e `V60`.                                                                                            | **Escolhida** |
| **Expandir `/mais/como-funciona`**                       | Adicionar trilhas, simuladores, referências e glossário gigante dentro de `features/help`.                                                                                                                                 | Sem novo `ModuleKey` nem migração de `workspace_modules`.                                                                                                                                                      | Mistura ajuda de navegação do app com educação financeira; perde a chave liga/desliga (S2); incha a tela de ajuda para quem só quer entender "como lançar um gasto".     | Descartada    |
| **Mover `ventures/investments` para fora de `ventures`** | Extrair os arquivos de [`web/src/features/ventures/investments/`](../../../web/src/features/ventures/investments/) para `learn` e remover de `ventures`.                                                                   | Evita sobreposição temática entre o resumo de investimentos de Projetos e a trilha de renda fixa.                                                                                                              | Quebra famílias que usam Projetos com Aprender desligado; mistura escopo do Plano 14 com refatoração do Plano 9; exige migrar rotas e testes existentes sem necessidade. | Descartada    |

A abordagem escolhida mantém `ventures/investments` intacto e alinha o vocabulário e os limites do FGC (com data de revisão explícita) entre os dois lugares.

## 5. Desenho decidido

### 5.1 Módulo, plano e papéis (US-10, US-11 / S2)

- **Chave:** `ModuleKey.LEARN` em [`ModuleKey.java`](../../../api/src/main/java/br/com/liberdadefamilia/workspace/ModuleKey.java), wire `"learn"`. Atualizar também o `@Schema(allowableValues = ...)` de [`ModuleController.java`](../../../api/src/main/java/br/com/liberdadefamilia/workspace/internal/ModuleController.java#L53-L59) para incluir `"learn"`.
- **Padrão:** desligado para famílias novas (nenhuma linha em `workspace_modules` significa desligado, conforme [`Modules.java`](../../../api/src/main/java/br/com/liberdadefamilia/workspace/Modules.java)).
- **Ativação:** `OWNER` e `ADULT` ligam/desligam em `/mais/modulos`. Desligar esconde o link em `/mais`, bloqueia `/mais/aprender/*` via `<ModuleRoute module="learn">` e faz endpoints responderem `404`/`403` via `@RequiresModule(ModuleKey.LEARN)`, sem apagar `learning_lesson_progress`.
- **Plano:** **100% Grátis** — zero anotações `@RequiresPlan` nos controladores de `learn`.
- **Matriz de permissões:**

| Ação                                                                                | `OWNER` | `ADULT` | `YOUTH` | `VIEWER` |
| ----------------------------------------------------------------------------------- | :-----: | :-----: | :-----: | :------: |
| Ler trilhas, referências e glossário                                                |    ✓    |    ✓    |    ✓    |    ✓     |
| Marcar/desmarcar **próprias** lições                                                |    ✓    |    ✓    |    ✓    |    ✓     |
| Rodar os 4 simuladores                                                              |    ✓    |    ✓    |    ✓    |    ✓     |
| `prefill`: taxas públicas BCB (`indicators` ON)                                     |    ✓    |    ✓    |    ✓    |    ✓     |
| `prefill`: reserva e custo mensal (`planning` ON)                                   |    ✓    |    ✓    |    —    |    ✓     |
| `prefill`: inflação pessoal (`markets` ON + plano `FAMILY`/cobrança OFF, após 13.2) |    ✓    |    ✓    |    ✓    |    ✓     |
| Ligar/desligar módulo `learn`                                                       |    ✓    |    ✓    |    —    |    —     |

O `VIEWER` pode salvar seu progresso pessoal porque `learning_lesson_progress` pertence exclusivamente ao próprio `membership_id` e não altera nenhum registro financeiro da família.

### 5.2 Arquitetura, Spring Modulith e fronteiras no frontend

**Backend (novo módulo `br.com.liberdadefamilia.learn`)**

Na entrega **14.1** (para ficar independente do Plano 13.2), `learn` declara:

```java
@ApplicationModule(allowedDependencies = {"workspace", "indicators", "planning", "shared"})
package br.com.liberdadefamilia.learn;
```

Quando o Plano 13.2 já estiver na `main`, uma integração curta adiciona `"markets"` às `allowedDependencies` de `learn` para conectar `personalInflation` sem duplicar código. _(Decisão do desenho.)_

```mermaid
flowchart LR
    privacy["privacy"] --> learn["learn"]
    gamification["gamification"] --> learn
    live["live"] --> learn
    learn --> workspace["workspace"]
    learn --> indicators["indicators"]
    learn --> planning["planning"]
    learn -. "após 13.2" .-> markets["markets"]
    learn --> shared["shared"]
```

- **Sem ciclos:** nenhum dos módulos em `allowedDependencies` (`workspace`, `indicators`, `planning`, `markets`, `shared`) depende de `learn`, `privacy`, `gamification` ou `live`. `audit` não depende de `learn` (ver decisão em §5.3).
- **Dependências cruzadas a atualizar:**
  - [`gamification/package-info.java`](../../../api/src/main/java/br/com/liberdadefamilia/gamification/package-info.java): adicionar `"learn"` em `allowedDependencies`.
  - [`privacy/package-info.java`](../../../api/src/main/java/br/com/liberdadefamilia/privacy/package-info.java): adicionar `"learn"` em `allowedDependencies`.
  - [`live/package-info.java`](../../../api/src/main/java/br/com/liberdadefamilia/live/package-info.java): adicionar `"learn"` em `allowedDependencies`.
- **Contratos públicos mínimos (somente leitura) consumidos por `learn`:**
  - **`indicators` (reuso direto do Plano 13):** hoje [`indicators/`](../../../api/src/main/java/br/com/liberdadefamilia/indicators/) ainda não expõe interfaces públicas na raiz do pacote. **Não duplicar contrato de inflação:** quem mesclar primeiro (`13.2` ou `14.1`) publica `InflationReference.latestIpca12m()` → `Optional<InflationSnapshot(String code, String value, LocalDate referenceDate, String sourceName, String sourceRef, @Nullable String sourceUrl, @Nullable Instant updatedAt, boolean stale)>` conforme a [spec do Plano 13](2026-12-28-liberdade-plan-13-feira-v2-design.md). Para pré-preencher `SELIC_TARGET` e `CDI` nos simuladores, `indicators` adiciona uma interface pública mínima complementar (ex.: `IndicatorRates` com `Optional<RateSnapshot> latest(String code)` restrita a códigos públicos de taxa).
  - **`planning`:** hoje [`PlanningFacts.java`](../../../api/src/main/java/br/com/liberdadefamilia/planning/PlanningFacts.java) expõe apenas `reserveMonths(...)` e fatos de conquistas. Adicionar uma interface mínima `ReserveSnapshotProvider` (ou `ReservePrefill`) em `br.com.liberdadefamilia.planning` retornando `Optional<ReserveSnapshot(BigDecimal balance, @Nullable BigDecimal averageMonthlyCost, String costSource, int targetMonths, String currency)>`, reutilizando [`ReserveService.view(member)`](../../../api/src/main/java/br/com/liberdadefamilia/planning/internal/ReserveService.java#L45-L47) internamente. **Guarda dupla:** se `member.role() == Role.YOUTH`, tanto `planning` quanto `learn` devolvem `Optional.empty()` sem consultar saldos.
  - **`markets` (ligação após entrega 13.2):** interface mínima somente leitura (ex.: `PersonalInflationReference` em `br.com.liberdadefamilia.markets`) expondo a variação da cesta familiar calculada pelo Plano 13 (`EQUAL_WEIGHT_MEAN`, ≥3 produtos elegíveis com ≥30 dias de intervalo, conforme [spec do Plano 13](2026-12-28-liberdade-plan-13-feira-v2-design.md)). **Portão de plano:** como `markets` depende de `billing`, a implementação em `markets` verifica se a cobrança está desligada ou se o plano é `FAMILY` (`Plans.isFamilyOpen(workspaceId)` ou equivalente); no plano `FREE` com cobrança ligada, ou com `markets` desligado, ou em `status = INSUFFICIENT_DATA`, devolve `Optional.empty()`. Enquanto o Plano 13.2 não estiver na `main`, `LearnPrefillService` devolve `personalInflation = null`. _(Decisão do desenho.)_
  - **Degradação graciosa:** toda leitura opcional em `PrefillService` verifica `modules.isEnabled(workspaceId, targetModule)` antes de chamar a interface e devolve campos `null` quando desligado, sem dados ou não autorizado. Os 4 simuladores funcionam integralmente mesmo com `indicators`, `planning` e `markets` desligados.
- **Reuso de cálculo mensal:** [`ventures/domain/MonthlyRoot.java`](../../../api/src/main/java/br/com/liberdadefamilia/ventures/domain/MonthlyRoot.java) já implementa `(1 + a/100)^(1/12) - 1` via Newton (`MathContext(20, HALF_EVEN)`, tolerância `1E-19`). Como `learn` não depende de `ventures` (e não devemos alterar `ventures`), `learn/domain` inclui um helper puro `MonthlyRate` com o mesmo algoritmo (ver §6 para nota opcional sobre promoção futura a `shared`).
- **Eventos públicos publicados por `learn` (raiz `br.com.liberdadefamilia.learn`):**
  - `LearnLessonCompleted(UUID workspaceId, UUID membershipId, String trackSlug, String lessonSlug)` — publicado **somente** quando um registro novo é inserido (idempotência de `PUT`).
  - `LearnProgressChanged(UUID workspaceId, UUID membershipId)` — publicado quando uma lição é marcada ou desmarcada (efetivamente inserida/removida), consumido por `live`.
- **Interface de exportação pública (`br.com.liberdadefamilia.learn`):**
  - `LearnExport` com `List<ExportedLessonProgress> of(UUID workspaceId, UUID membershipId)` (sem olhar se `learn` está ligado, pois é dado pessoal armazenado — **mesmo padrão de privacidade de [`AchievementJdbcExport.java`](../../../api/src/main/java/br/com/liberdadefamilia/gamification/internal/AchievementJdbcExport.java)**), onde `ExportedLessonProgress(String trackSlug, String lessonSlug, Instant completedAt)`. Exportação da família (`writeFamily`) **não** inclui progresso individual de outros membros para preservar a privacidade de estudo de cada pessoa (`ADULT`, `YOUTH`, `VIEWER`). _(Decisão do desenho.)_
- **Organização interna de `learn`:**
  - `learn/domain`: `LearningCatalog` (slugs canônicos das 5 trilhas e lições), `MonthlyRate`, `CompoundSimulator`, `CashVsInstallmentsSimulator`, `DebtVsSaveSimulator`, `ReservePlannerSimulator` + records de entrada/saída.
  - `learn/internal`: `LearnController`, `LearnProgressRepository`, `LearnProgressService`, `LearnPrefillService`, `LearnMemberListener` (`@EventListener` em `MemberRemoved`), `LearnJdbcExport`, `LearnOpenApiConfig`, exceções (`LearnNotFoundException`, `LearnRejectedException`).

**Frontend (`web/src/features/learn`)**

- Adicionar `'learn'` em `OPTIONAL` em [`web/eslint/boundaries.js`](../../../web/eslint/boundaries.js#L20-L27) e atualizar [`web/eslint/boundaries.test.js`](../../../web/eslint/boundaries.test.js). `features/learn` só pode importar `@/shared` e a si mesmo.
- **Atenção ao `EChart` (fronteira!):** hoje [`EChart.tsx`](../../../web/src/features/dashboard/EChart.tsx) mora em `features/dashboard` (`CORE`), portanto `features/learn` (`OPTIONAL`) **não pode** importá-lo. No PR `14.3`, extrair o wrapper mínimo para `web/src/shared/ui/EChart.tsx` (sem reexportar no barrel `shared/ui/index.ts`, para manter `echarts` fora do bundle inicial!) ou criar um wrapper local lazy dentro de `features/learn` reusando `echarts` já instalado. Preferir extração para `shared/ui/EChart.tsx` para evitar dois wrappers idênticos (atualizando `features/dashboard` para importá-lo).
- Cliente HTTP lazy em `web/src/shared/api/learn.ts` (não reexportar no barrel `shared/api/index.ts`, seguindo [`web/src/shared/api/gamification.ts`](../../../web/src/shared/api/gamification.ts)).
- Registro mínimo em `web/src/features/learn/register.ts` (padrão de [`ventures/register.ts`](../../../web/src/features/ventures/register.ts)): `registerModule({ key: 'learn', available: true })`, importado por [`web/src/app/routes.tsx`](../../../web/src/app/routes.tsx).
- Adicionar `'learn'` em `OPTIONAL_MODULES` ([`web/src/features/modules/moduleCatalog.ts`](../../../web/src/features/modules/moduleCatalog.ts)), chaves `modules.learn` / `modules.learn.description` em `web/src/features/modules/messages.pt-BR.ts`, item `/mais/aprender` em [`MorePage.tsx`](../../../web/src/app/MorePage.tsx) (visível para os 4 papéis quando `learnOn === true`).
- **Listas de lazy-only em [`web/scripts/check-chunks.mjs`](../../../web/scripts/check-chunks.mjs):** incluir as telas, simuladores, `echarts` e `src/shared/api/learn.ts` na verificação `lazyOnly`.

### 5.3 Modelo de dados (`V60__learn.sql`)

> Nota: como o Flyway opera com `out-of-order = false` (padrão), usar `V60__learn.sql` **somente depois que `V44`–`V46` (Plano 12) e `V50` (Plano 13) estiverem na `main`**, ou usar o próximo número sequencial livre na `main` no momento de abrir o PR `14.1` (nunca pulando versões em produção). _(Decisão do desenho.)_

```sql
-- Central "Aprender" (Plano 14): módulo opcional e progresso individual de lições.

CREATE TABLE learning_lesson_progress (
    workspace_id  uuid        NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    membership_id uuid        NOT NULL,
    track_slug    text        NOT NULL CHECK (track_slug ~ '^[a-z0-9-]{1,64}$'),
    lesson_slug   text        NOT NULL CHECK (lesson_slug ~ '^[a-z0-9-]{1,64}$'),
    completed_at  timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (workspace_id, membership_id, track_slug, lesson_slug),
    FOREIGN KEY (workspace_id, membership_id)
        REFERENCES memberships (workspace_id, id) ON DELETE CASCADE
);

-- Facilita exportação e limpeza por membro/família.
CREATE INDEX learning_lesson_progress_by_workspace
    ON learning_lesson_progress (workspace_id, completed_at);

-- Permite ligar e desligar o módulo learn.
ALTER TABLE workspace_modules DROP CONSTRAINT workspace_modules_module_key_check;
ALTER TABLE workspace_modules ADD CONSTRAINT workspace_modules_module_key_check
    CHECK (module_key IN ('planning', 'indicators', 'gamification', 'ventures', 'markets', 'learn'));
```

- **Sem conteúdo livre no banco:** nenhum título, parágrafo, link ou resultado de simulação vai para o Postgres. A API valida `(track_slug, lesson_slug)` contra `LearningCatalog` antes de gravar ou apagar.
- **Remoção imediata de membro:** além da FK composta `ON DELETE CASCADE`, `LearnMemberListener` escuta `MemberRemoved` na mesma transação (`@EventListener`, igual a [`AchievementListeners.java`](../../../api/src/main/java/br/com/liberdadefamilia/gamification/internal/AchievementListeners.java#L112-L115)) para remover as linhas mesmo quando a participação é encerrada antes da exclusão física.
- **Decisão explícita sobre `audit_events` — não auditar progresso de lições:**
  - `audit_events` existe para ações sensíveis de segurança, acesso, LGPD e mudanças financeiras/estruturais (conforme [`audit/package-info.java`](../../../api/src/main/java/br/com/liberdadefamilia/audit/package-info.java) e [`V40__markets.sql`](../../../api/src/main/resources/db/migration/V40__markets.sql#L83-L86)).
  - Marcar ou desmarcar uma lição educativa não movimenta dinheiro, não altera permissões, não expõe dados de terceiros e não configura evento sensível — além disso, auditar cada clique em checklist geraria ruído em `/mais/privacidade/atividade` (que limita a 100 itens recentes em [`AuditTrail.java`](../../../api/src/main/java/br/com/liberdadefamilia/audit/AuditTrail.java#L12-L16)), ofuscando eventos realmente importantes como login, convite e exclusão.
  - Por isso, `audit_events_target_type_check` **não** é alterado nesta migração e `audit` não depende de `learn`. Já ligar/desligar o módulo `learn` continua auditado automaticamente pelo evento `ModuleToggled` (`target_type = 'MODULE'`).

### 5.4 Rotas, catálogo de ajuda e tela principal

Todas as rotas ficam sob `/mais/aprender/*` (roteador interno `LearnRoutes.tsx`, exportando `learnRoutePaths`, seguindo [`VenturesRoutes.tsx`](../../../web/src/features/ventures/VenturesRoutes.tsx)), envoltas em `<ModuleRoute module="learn">` (sem guarda de Jovem).

| Rota                               | Tela                                                                                                                                           | Ajuda em `routeHelp`          | `Disclaimer` fixo?                                       |
| ---------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------- | -------------------------------------------------------- |
| `/mais/aprender`                   | Hub: resumo de progresso, trilhas (com `mesada-e-jovens` em destaque primeiro para `YOUTH`), atalhos para simuladores, referências e glossário | `{ tour: 'learn' }`           | Sim                                                      |
| `/mais/aprender/trilhas/:slug`     | Trilha com lições curtas, checklist prático e botão "Marcar como feita"                                                                        | `{ tip: 'learn-track' }`      | Sim em `renda-fixa-basico` (rodapé educativo nas demais) |
| `/mais/aprender/simuladores`       | Escolha entre os 4 simuladores                                                                                                                 | `{ tip: 'learn-simulators' }` | Sim                                                      |
| `/mais/aprender/simuladores/:kind` | Formulário + resultado + tabela/gráfico acessível (`compound`, `cash-vs-installments`, `debt-vs-save`, `reserve-planner`)                      | `{ tip: 'learn-simulator' }`  | Sim                                                      |
| `/mais/aprender/referencias`       | Curadoria de fontes oficiais com `SourceStamp` / data de revisão                                                                               | `{ tip: 'learn-references' }` | Sim                                                      |
| `/mais/aprender/glossario`         | Glossário pesquisável (28 termos, filtro instantâneo no cliente)                                                                               | `{ tip: 'learn-glossary' }`   | Não (definições neutras; nota educativa no rodapé)       |

**Catálogo de ajuda ([`web/src/shared/help/catalog.ts`](../../../web/src/shared/help/catalog.ts) e [`messages.pt-BR.ts`](../../../web/src/shared/help/messages.pt-BR.ts)):**

- Nenhuma tela tem `<PageTip>` e `<PageTour>` ao mesmo tempo (`noScreenWithTipAndTour` preservado).
- Atualizar `innerPaths` em [`helpCoverage.test.ts`](../../../web/src/app/helpCoverage.test.ts#L13-L16) com `'/mais/aprender': learnRoutePaths`.
- **Tour `learn` (3 passos, ≤140 car., ≤2 frases, sem `LOSS`):**
  1. `learn-tracks` (`tips.tour.learn.tracks`): `"Escolha uma trilha curta para aprender no seu ritmo, passo a passo."`
  2. `learn-simulators` (`tips.tour.learn.simulators`): `"Use os simuladores para testar cenários com juros, parcelas ou reserva."`
  3. `learn-references` (`tips.tour.learn.references`): `"Consulte o glossário e as fontes oficiais sempre que quiser revisar um termo."`
- **Dicas de tela das subtelas (≤140 car., ≤2 frases, sem `LOSS`):**
  - `learn-track`: `"Leia cada lição e marque como feita para salvar o seu progresso."`
  - `learn-simulators`: `"Escolha uma conta educativa para testar cenários. Nenhum valor vira lançamento."`
  - `learn-simulator`: `"Os números servem só para simular e entender a conta, não como conselho."`
  - `learn-references`: `"Links públicos e gratuitos de órgãos oficiais, com a data em que foram revisados."`
  - `learn-glossary`: `"Digite uma palavra para achar o significado em linguagem simples."`
- **`moduleHelp` e `/mais/como-funciona`:** adicionar entrada `{ module: 'learn', tour: 'learn', path: '/mais/aprender', titleId: 'help.module.learn.title', hiddenForYouth: false }`, com texto `"Trilhas curtas, simuladores educativos, glossário e fontes oficiais, no seu ritmo."`. Quando `learn` estiver ligado, a seção "Palavras" do `HowItWorksPage` ganha também um link discreto para `/mais/aprender/glossario` (mantendo o glossário compacto de 7 termos em `HowItWorksPage` para quem não ligou o módulo).
- **Ordem na tela inicial para `YOUTH`:** quando `workspace.role === 'YOUTH'`, `mesada-e-jovens` aparece como primeiro cartão em destaque; para os demais papéis, aparece na posição 5 (ainda acessível para mães, pais e responsáveis lerem junto).

### 5.5 As 5 trilhas de aprendizagem (RF-05 e RF-06)

Os textos completos ficam em módulos TypeScript tipados e sob demanda em `web/src/features/learn/tracks/` (seguindo o padrão de [`web/src/features/ventures/investments/texts.ts`](../../../web/src/features/ventures/investments/texts.ts), validados por teste automatizado CVM/tom/comprimento). O backend mantém apenas os slugs canônicos em `LearningCatalog.java` (um teste verifica paridade entre as duas listas). Cada trilha tem **5 lições curtas** com leitura ≤2 min e 1 item de ação prática (checklist mental ou link interno para o módulo correspondente, quando ligado).

| #   | `trackSlug`             | Título                             | Lições (`lessonSlug`)                                                                                                              | Atalho interno (se módulo ON)                |
| --- | ----------------------- | ---------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------- |
| 1   | `organizar-o-mes`       | _Organizar o mês sem aperto_       | `olhar-entradas-e-saidas`, `separar-fixos-e-variaveis`, `definir-limites-simples`, `prever-contas-do-ano`, `revisao-de-10-minutos` | `/planejar/orcamento` (adultos/Leitor)       |
| 2   | `reserva-de-emergencia` | _Montar sua reserva de emergência_ | `para-que-serve`, `calcular-custo-essencial`, `definir-meta-de-meses`, `onde-guardar-conceitos`, `separar-e-manter`                | `/mais/aprender/simuladores/reserve-planner` |
| 3   | `economizar-na-feira`   | _Economizar na feira e no mercado_ | `lista-antes-de-sair`, `preco-por-unidade`, `trocas-e-sazonalidade`, `comparar-sem-pressa`, `acompanhar-sua-inflacao`              | `/mais/feira` (se `markets` ON)              |
| 4   | `renda-fixa-basico`     | _Primeiros passos em renda fixa_   | `o-que-e-emprestar-dinheiro`, `prefixado-selic-cdi-ipca`, `liquidez-e-prazo`, `imposto-regressivo-e-taxas`, `protecao-do-fgc`      | `/mais/aprender/simuladores/compound`        |
| 5   | `mesada-e-jovens`       | _Mesada e meu primeiro dinheiro_   | `combinar-a-mesada`, `querer-vs-precisar`, `anotar-no-seu-ritmo`, `objetivo-pequeno`, `primeira-conversa-sobre-juros`              | `/planejar/metas` (se `planning` ON)         |

- **Alinhamento CVM em `renda-fixa-basico`:** explica apenas conceitos (CDB, LCI/LCA, Tesouro Direto, liquidez, vencimento, IR regressivo, custódia e regras do FGC com data de revisão — espelhando os fatos de `ventures/investments/texts.ts`, sem citar bancos, corretoras ou produtos e sem alterar `ventures`).
- **Tom em `mesada-e-jovens`:** frases curtas, respeitosas e adequadas para adolescentes e responsáveis (zero linguagem infantilizada demais, zero culpa, foco em autonomia e escolhas conscientes).
- **Contratos de API de progresso** (todos `@RequiresModule(ModuleKey.LEARN)`, `@WorkspaceScoped(allow = {OWNER, ADULT, YOUTH, VIEWER})`, sem `@RequiresPlan`):
  - `GET /v1/workspaces/{ws}/learn/progress` → `200`:
    ```json
    {
      "totalLessons": 25,
      "totalCompleted": 3,
      "tracks": [
        {
          "trackSlug": "organizar-o-mes",
          "totalLessons": 5,
          "completedCount": 3,
          "completed": true,
          "lessons": [
            {
              "lessonSlug": "olhar-entradas-e-saidas",
              "completedAt": "2026-12-28T18:00:00Z"
            }
          ]
        }
      ]
    }
    ```
  - `PUT /v1/workspaces/{ws}/learn/tracks/{trackSlug}/lessons/{lessonSlug}` → `200` com `{ trackSlug, lessonSlug, completedAt }`. Valida slugs em `LearningCatalog` (`404 learn.not-found` se inválido). Idempotente (`INSERT ... ON CONFLICT DO NOTHING`); se já existia, devolve o `completedAt` original sem republicar eventos.
  - `DELETE /v1/workspaces/{ws}/learn/tracks/{trackSlug}/lessons/{lessonSlug}` → `204 No Content`. Valida slugs (`404 learn.not-found`). Idempotente; publica `LearnProgressChanged` apenas se alguma linha foi apagada.

### 5.6 Os 4 simuladores educativos

**Endpoints:**

- `GET /v1/workspaces/{ws}/learn/prefill` (`@RequiresModule(ModuleKey.LEARN)`, `@WorkspaceScoped(allow = {OWNER, ADULT, YOUTH, VIEWER})`) — devolve apenas os campos permitidos para o papel e módulos ativos; campos indisponíveis chegam `null`:
  ```json
  {
    "rates": {
      "selicTarget": {
        "value": "11.25",
        "referenceDate": "2026-12-23",
        "sourceName": "Banco Central do Brasil",
        "sourceUrl": "https://...",
        "updatedAt": "2026-12-26T22:30:00Z",
        "stale": false
      },
      "cdi": {
        "value": "11.15",
        "referenceDate": "2026-12-23",
        "sourceName": "Banco Central do Brasil",
        "sourceUrl": "https://...",
        "updatedAt": "2026-12-26T22:30:00Z",
        "stale": false
      },
      "ipca12m": {
        "value": "4.50",
        "referenceDate": "2026-11-01",
        "sourceName": "Banco Central do Brasil",
        "sourceUrl": "https://...",
        "updatedAt": "2026-12-26T22:30:00Z",
        "stale": false
      }
    },
    "reserve": {
      "monthlyEssentialCost": "4500.00",
      "costSource": "HISTORY",
      "currentReserve": "12000.00",
      "targetMonths": 6,
      "currency": "BRL"
    },
    "personalInflation": {
      "percent": "6.10",
      "windowLabel": "12m",
      "sampleSize": 18
    }
  }
  ```
  - **Regra rígida de isolamento (`YOUTH`):** para `member.role() == Role.YOUTH`, `reserve` é **sempre `null`**, mesmo que `planning` esteja ligado. `rates` vem preenchido apenas se `indicators` estiver ligado (dado público do Banco Central). `personalInflation` (conectado após a entrega 13.2) segue a mesma regra dos Planos 10 e 13 — fica disponível a todos os papéis quando `markets` está ligado e o plano Família está aberto (ou cobrança desligada), pois mede apenas variação percentual de preços. _(Decisão do desenho.)_
  - Na tela, qualquer campo pré-preenchido exibe [`SourceStamp`](../../../web/src/shared/ui/SourceStamp.tsx) (para taxas BCB) ou indicação clara de origem ("Valor vindo do seu Planejamento" / "Inflação da feira nos últimos 12 meses"); assim que a pessoa digita um número próprio, o selo muda para "valor informado por você" (mesmo padrão de [`InvestmentSimulatorPage.tsx`](../../../web/src/features/ventures/investments/InvestmentSimulatorPage.tsx#L286-L297)).
- `POST /v1/workspaces/{ws}/learn/simulations/{kind}` (`kind` ∈ `{compound, cash-vs-installments, debt-vs-save, reserve-planner}`, `404 learn.simulation-not-found` para outro valor, `422` com Problem Details para violação de faixa/regra). `@RequiresModule(ModuleKey.LEARN)`, `@WorkspaceScoped(allow = {OWNER, ADULT, YOUTH, VIEWER})`. Não grava nada no banco e não registra valores em logs.

**Convenções numéricas comuns (`learn/domain`):**

- `MathContext(20, RoundingMode.HALF_EVEN)` em todas as operações intermediárias.
- Dinheiro na saída: `BigDecimal` com escala `2` (`RoundingMode.HALF_EVEN`), serializado como texto decimal em JSON (ex.: `"1234.56"`), seguindo ADR-0006. Percentuais na saída: escala `2` (`HALF_EVEN`).
- Conversão de taxa efetiva anual (`r_a`, em % a.a.) para mensal (`i_m`):
  $$i_m = \left(1 + \frac{r_a}{100}\right)^{1/12} - 1$$
  calculada por Newton (`MonthlyRate`, tolerância `1E-19`, máx. 100 iterações; `r_a = 0` → `0` exato; aceita `r_a > -100`).

#### Simulador 1 — `compound` (Juros compostos e tempo)

- **Entradas:**
  - `initialAmount`: `0.00` a `999999999.99` (máx. 2 casas).
  - `monthlyContribution`: `0.00` a `999999999.99` (máx. 2 casas).
  - `annualRatePercent`: `0.00` a `100.00` (máx. 2 casas; pré-preenchimento opcional de `SELIC_TARGET` ou `CDI`).
  - `years`: inteiro de `1` a `50`.
  - `annualInflationPercent`: opcional (`null`), `-5.00` a `100.00` (máx. 2 casas; faixa alinhada à validação de sanidade do BCB em `indicators`; pré-preenchimento opcional de `IPCA_12M`, ou inflação pessoal da Feira apenas para adultos/Leitor).
- **Fórmula (aporte ao fim de cada mês, igual a [`InvestmentSimulator.java`](../../../api/src/main/java/br/com/liberdadefamilia/ventures/domain/InvestmentSimulator.java)):**
  - Inicial: `balance = initialAmount`, `contributed = initialAmount`.
  - Para `m = 1` até `years × 12`:
    - `balance = balance × (1 + i_m) + monthlyContribution`
    - `contributed = contributed + monthlyContribution`
    - Ao fechar cada ano `y = m / 12` (`m % 12 == 0`):
      - `grossBalance(y) = round2(balance)`
      - `totalContributed(y) = round2(contributed)`
      - `interestEarned(y) = round2(balance − contributed)`
      - Se `annualInflationPercent != null`:
        $$\text{realBalance}(y) = \text{round2}\left(\frac{\text{balance}}{(1 + \pi_a / 100)^y}\right)$$
  - Taxa real anual (quando `annualInflationPercent != null`, mesma fórmula do PRD §7.6):
    $$r_{\text{real}} = \left(\frac{1 + r_a / 100}{1 + \pi_a / 100} - 1\right) \times 100$$
    Exemplo do PRD: `10%` e `4%` → `5,77%`.
- **Saída:** `grossTotal`, `totalContributed`, `interestEarned`, `realTotal` (nullable), `annualRealRatePercent` (nullable), `yearlyRows` (`year`, `grossBalance`, `totalContributed`, `interestEarned`, `realBalance`).
- **Casos de borda:**
  - `initialAmount = 0` e `monthlyContribution = 0`: devolve tudo `0.00` sem erro.
  - `annualRatePercent = 0`: `interestEarned = 0.00`, `grossTotal = totalContributed`.
  - `annualInflationPercent = 0`: `realTotal = grossTotal`, `annualRealRatePercent = annualRatePercent`.
  - `annualRatePercent < annualInflationPercent`: `annualRealRatePercent < 0`, exibido como "abaixo da inflação", sem alarme.
  - Nota fixa na tela: simulação bruta com taxa constante, sem imposto de renda (IR), IOF ou taxas; não é promessa de rendimento.
- **Visualização:** gráfico SVG `echarts` (linhas: total aportado, saldo bruto e, se informado, poder de compra real) com `aria-hidden="true"` + tabela anual acessível logo abaixo.

#### Simulador 2 — `cash-vs-installments` (À vista com desconto vs. parcelado)

- **Entradas:**
  - `fullPrice`: `0.01` a `999999999.99` (máx. 2 casas).
  - `cashDiscountPercent`: `0.00` a `90.00` (máx. 2 casas).
  - `installments`: inteiro de `2` a `48` (parcelas iguais, sem juros embutidos informados).
  - `annualYieldPercent`: `0.00` a `100.00` (máx. 2 casas; pré-preenchimento opcional de `CDI`).
  - `firstInstallmentToday`: booleano (padrão `false`: 1ª parcela em 30 dias, ciclo padrão de cartão; `true`: entrada + `n − 1` parcelas).
- **Fórmula:**
  - `cashPrice = fullPrice × (1 − cashDiscountPercent / 100)`
  - `installmentAmount = fullPrice / installments`
  - Valor presente das parcelas `VP`:
    - `firstInstallmentToday = false` (`t = 1..n`):
      $$VP = \begin{cases} \text{fullPrice} & \text{se } i_m = 0 \\ P \cdot \frac{1 - (1 + i_m)^{-n}}{i_m} & \text{se } i_m > 0 \end{cases}$$
    - `firstInstallmentToday = true` (`t = 0..n−1`): $VP = VP_{1..n} \cdot (1 + i_m)$.
  - `pvDifference = VP − cashPrice` (`> 0`: à vista sai menor em valor presente; `< 0`: parcelado sai menor em valor presente, antes de impostos).
  - Equivalência de "guardar o valor à vista e pagar as parcelas do saldo": parte de `balance = cashPrice` e desconta cada parcela no vencimento (com rendimento `i_m` mensal entre vencimentos). O saldo final `endingBalance` ao quitar a última parcela mostra o ganho/diferença residual em reais do fim do prazo.
  - Desconto de equilíbrio:
    $$\text{breakEvenDiscountPercent} = \left(1 - \frac{VP}{\text{fullPrice}}\right) \times 100$$
- **Saída:** `cashPrice`, `installmentAmount`, `installmentsPresentValue`, `pvDifference`, `endingBalance`, `breakEvenDiscountPercent`, `comparison` (`CASH_LOWER_PV`, `INSTALLMENTS_LOWER_PV`, `TIE`), `schedule` (fluxo mês a mês para a tabela acessível).
- **Casos de borda:**
  - `cashDiscountPercent = 0` e `annualYieldPercent = 0` → `TIE` (`0.00`).
  - `cashDiscountPercent = 0` e `annualYieldPercent > 0` → `INSTALLMENTS_LOWER_PV`.
  - `annualYieldPercent = 0` e `cashDiscountPercent > 0` → `CASH_LOWER_PV`.
- **Nota educativa fixa:** o rendimento real de manter o dinheiro aplicado costuma sofrer desconto de Imposto de Renda (e IOF abaixo de 30 dias), e o cálculo considera parcelas sem acréscimo. A tela nunca usa palavras de recomendação.
- **Visualização:** barras comparativas (`cashPrice` × `installmentsPresentValue`) + tabela de comparação e fluxo das parcelas.

#### Simulador 3 — `debt-vs-save` (Quitar dívida vs. guardar)

- **Entradas:**
  - `debtBalance`: `0.01` a `999999999.99` (máx. 2 casas).
  - `monthlyDebtInterestPercent`: `0.00` a `50.00` (% a.m., máx. 2 casas; cobre até cenários de rotativo/cheque especial).
  - `monthlyBudgetAvailable`: `0.01` a `999999999.99` (pagamento base mensal já direcionado à dívida).
  - `optionalExtraPayment`: `0.00` a `999999999.99` (valor extra mensal opcional a direcionar para acelerar a dívida ou guardar; padrão `0.00`).
  - `referenceAnnualYieldPercent`: `0.00` a `100.00` (% a.a., máx. 2 casas; pré-preenchimento opcional de `CDI`).
- **Comparação justa (mesmo desembolso mensal total `T = monthlyBudgetAvailable + optionalExtraPayment`):**
  - Se `optionalExtraPayment == 0`: simula apenas a quitação com `monthlyBudgetAvailable`, devolve `comparison = NO_EXTRA_PAYMENT` e orienta a preencher um valor extra para comparar os dois caminhos.
  - Se `optionalExtraPayment > 0`, simula mês a mês até `MAX_MONTHS = 600` (50 anos):
    - **Cenário A (Quitar primeiro):** aplica `T` na dívida (juros `debt × j_m`, depois pagamento até zerar; sobra no mês de quitação vai para poupança). Depois da quitação, aplica `T` por mês na poupança a `i_m`.
    - **Cenário B (Pagar base e guardar o extra):** aplica `monthlyBudgetAvailable` na dívida e `optionalExtraPayment` na poupança a `i_m`. Quando/se a dívida zerar, aplica `T` por mês na poupança.
    - **Horizonte comum `H`:** `max(payoffMonthsA, payoffMonthsB)` quando ambos quitam em até `600` meses. Se apenas A quita (ou se nenhum quita), `H = payoffMonthsA` (ou `60` meses quando nenhum quita) para que `netPosition = endingSavings − endingDebt` seja sempre comparável na mesma data!
- **Taxa anual equivalente da dívida (educativa):**
  $$r_{\text{dívida, a.a.}} = \left((1 + j_m)^{12} - 1\right) \times 100$$
  (ex.: `10% a.m.` → `213,84% a.a.`, tornando visual a diferença entre juros de dívida e rendimento de referência).
- **Saída:** `equivalentAnnualDebtPercent`, `horizonMonths`, `payoffFirst` e `payBaseAndSave` (cada um com `payoffMonths` nullable, `payoffExceedsLimit`, `debtGrowsWarning`, `totalInterestPaid`, `endingSavings`, `endingDebt`, `netPosition`), `netDifference` (`A − B`), `comparison` (`PAYOFF_HIGHER_NET`, `SAVE_HIGHER_NET`, `TIE`, `NO_EXTRA_PAYMENT`), `series` (amostra mensal/anual para gráfico e tabela).
- **Casos de borda:**
  - `pagamento ≤ debtBalance × j_m`: `debtGrowsWarning = true`, `payoffExceedsLimit = true`, `payoffMonths = null` — **nunca** entra em loop infinito; exibe aviso calmo explicando que a dívida cresce acima do pagamento informado.
  - `monthlyDebtInterestPercent = 0`: juros totais `0.00`, quitação linear.
  - `referenceAnnualYieldPercent = 0`: poupança acumula sem juros.
- **Conformidade CVM:** cálculo puramente matemático; nota informa que dívidas reais costumam ter CET (IOF, taxas, seguro) e rendimentos podem ter imposto de renda; nunca indica banco, empréstimo ou renegociação comercial.
- **Visualização:** gráfico SVG `echarts` de posição líquida (`poupança − dívida`) ao longo do tempo nos dois cenários + tabela resumo acessível.

#### Simulador 4 — `reserve-planner` (Planejador de reserva)

- **Entradas:**
  - `monthlyEssentialCost`: `0.01` a `999999999.99` (máx. 2 casas; pré-preenchimento opcional via `planning` apenas para `OWNER`, `ADULT`, `VIEWER`).
  - `targetMonths`: inteiro de `1` a `24` (mesma faixa de [`ReserveService.java`](../../../api/src/main/java/br/com/liberdadefamilia/planning/internal/ReserveService.java#L57)).
  - `currentReserve`: `0.00` a `999999999.99` (máx. 2 casas; pré-preenchimento opcional via `planning` apenas para `OWNER`, `ADULT`, `VIEWER`).
  - `monthlyDeposit`: `0.00` a `999999999.99` (máx. 2 casas).
  - `annualRealReturnPercent`: opcional (`null`), `-5.00` a `30.00` (% a.a. acima da inflação, máx. 2 casas — sensibilidade opcional).
- **Fórmula:**
  - `targetAmount = monthlyEssentialCost × targetMonths`
  - `remainingGap = max(0, targetAmount − currentReserve)`
  - `alreadyReached = currentReserve ≥ targetAmount`
  - `currentMonthsCovered = floor1(currentReserve / monthlyEssentialCost)` (escala 1, `RoundingMode.DOWN`, igual a [`ReserveView.java`](../../../api/src/main/java/br/com/liberdadefamilia/planning/internal/ReserveView.java#L9)).
  - `monthsWithoutReturn`:
    - `0` se `alreadyReached`;
    - `null` (`noDeposit = true`) se `monthlyDeposit == 0`;
    - `null` (`exceedsHorizon = true`) se `remainingGap / monthlyDeposit > 600`;
    - caso contrário `ceil(remainingGap / monthlyDeposit)`.
  - `monthsWithRealReturn` (quando `annualRealReturnPercent != null`):
    - `0` se `alreadyReached`;
    - caso contrário simula `m = 1..600` com `balance = balance × (1 + i_real_m) + monthlyDeposit`; retorna o primeiro `m` com `balance ≥ targetAmount` (ou `null` + `realReturnExceedsHorizon = true` se não atingir em 600 meses).
- **Saída:** `targetAmount`, `remainingGap`, `alreadyReached`, `currentMonthsCovered`, `monthsWithoutReturn` (nullable), `exceedsHorizon`, `monthsWithRealReturn` (nullable), `realReturnExceedsHorizon`, `series` (evolução até a meta, limitada a `min(prazo, 600)` pontos — agrupada por ano se `> 36` meses).
- **Casos de borda:**
  - Reserva já atingida (`alreadyReached = true`): `remainingGap = 0.00`, prazos `0` mesmo com `monthlyDeposit = 0`.
  - `monthlyDeposit = 0` e reserva não atingida: `monthsWithoutReturn = null`; se `currentReserve > 0` e `annualRealReturnPercent > 0`, `monthsWithRealReturn` ainda pode convergir.
  - `annualRealReturnPercent < 0`: `MonthlyRate` aceita valores em `(-100, ∞)`; sensibilidade pode demorar mais ou nunca atingir em 600 meses (`realReturnExceedsHorizon = true`).
- **Visualização:** barra/linha de progresso até `targetAmount` (e linha comparativa com retorno real quando preenchida) + tabela acessível.

### 5.7 Referências oficiais (RF-10)

Catálogo estático em `web/src/features/learn/references/catalog.ts`, revisado com data explícita (`REFERENCES_REVIEWED_ON = '2026-12-28'`). Apenas portais públicos/oficiais brasileiros, sem bancos, corretoras ou links de afiliado. Todos os links usam `https://`, `target="_blank"` e `rel="noopener noreferrer"`, acompanhados de [`SourceStamp`](../../../web/src/shared/ui/SourceStamp.tsx) (com `stale={false}` e data de revisão, ou nota "Revisado em dd/mm/aaaa").

| Fonte                                            | Categoria            | URL pública (`https://`)                                                | O que a pessoa encontra                                       |
| ------------------------------------------------ | -------------------- | ----------------------------------------------------------------------- | ------------------------------------------------------------- |
| Banco Central do Brasil — Cidadania Financeira   | Orçamento e crédito  | `https://www.bcb.gov.br/cidadaniafinanceira`                            | Caderno de Educação Financeira e materiais gratuitos do BCB   |
| Banco Central do Brasil — Calculadora do Cidadão | Simuladores oficiais | `https://www3.bcb.gov.br/CALCIDADAO/`                                   | Ferramenta pública para conferir juros, parcelas e correção   |
| Tesouro Direto — Aprenda a investir              | Renda fixa pública   | `https://www.tesourodireto.com.br/como-investir/aprenda-a-investir.htm` | Conceitos e trilhas oficiais sobre títulos públicos federais  |
| CVM — Portal do Investidor                       | Proteção e educação  | `https://www.gov.br/investidor/pt-br`                                   | Guias independentes e alertas sobre golpes e produtos         |
| FGC — Fundo Garantidor de Créditos               | Garantias            | `https://www.fgc.org.br/`                                               | Regras, limites e cobertura atualizados da garantia           |
| Consumidor.gov.br                                | Direitos e tarifas   | `https://www.consumidor.gov.br/`                                        | Serviço público para orientação e reclamações sobre cobranças |
| Receita Federal — Meu Imposto de Renda           | Impostos             | `https://www.gov.br/receitafederal/pt-br/assuntos/meu-imposto-de-renda` | Regras oficiais de tributação e declaração de pessoa física   |

_(No PR `14.2`, quem constrói valida que cada URL responde HTTP 200 sem redirecionamento estranho e atualiza `REFERENCES_REVIEWED_ON` se necessário.)_

### 5.8 Glossário ampliado pesquisável (28 termos)

Catálogo estático em `web/src/features/learn/glossary/catalog.ts`, com filtro instantâneo no cliente (busca sem acento e sem diferenciar maiúsculas no termo e na definição, estado de "nenhum termo encontrado" amigável e `<dl>` semântico).

Os 7 termos compartilhados com [`HowItWorksPage`](../../../web/src/features/help/messages.pt-BR.ts#L28-L45) (`passkey`, `cdb`, `lciLca`, `cdi`, `ipca`, `selic`, `fgc`) e as definições de [`ventures/investments/texts.ts`](../../../web/src/features/ventures/investments/texts.ts) mantêm o mesmo sentido e regras (gênero neutro, CVM-safe, sem palavras de `LOSS`, sem nomes comerciais fora da lista permitida). O termo `fgc` cita explicitamente o limite e a data de revisão.

| #   | Termo                           | Definição em linguagem simples (rascunho base CVM-safe)                                                                                                                      |
| --- | ------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1   | **Passkey**                     | Entrar com a digital, o rosto ou o PIN do aparelho, sem senha.                                                                                                               |
| 2   | **Selic**                       | A taxa básica de juros do país, definida pelo Banco Central.                                                                                                                 |
| 3   | **CDI**                         | Taxa que os bancos usam entre si. Muitos investimentos rendem uma porcentagem dela.                                                                                          |
| 4   | **IPCA**                        | Índice oficial da inflação: mostra quanto os preços subiram no período.                                                                                                      |
| 5   | **CDB**                         | Certificado de Depósito Bancário: você aplica dinheiro no banco e recebe juros conforme o combinado.                                                                         |
| 6   | **LCI e LCA**                   | Letras de Crédito Imobiliário e do Agronegócio: parecidas com o CDB, sem Imposto de Renda para pessoa física.                                                                |
| 7   | **FGC**                         | Fundo Garantidor de Créditos: protege até R$ 250 mil por pessoa e instituição ou conglomerado, com teto global de R$ 1 milhão a cada 4 anos (limite em vigor em 25/11/2026). |
| 8   | **Tesouro Direto**              | Programa do governo federal para pessoa física comprar títulos públicos pela internet.                                                                                       |
| 9   | **Juros compostos**             | Juros calculados sobre o valor inicial somado aos juros já acumulados nos meses anteriores.                                                                                  |
| 10  | **Inflação pessoal**            | Quanto os preços que a própria família costuma comprar subiram, diferente da média nacional do IPCA.                                                                         |
| 11  | **Rotativo do cartão**          | Crédito automático cobrado quando a fatura do cartão não é paga no valor total até o vencimento.                                                                             |
| 12  | **Cheque especial**             | Limite de crédito ligado à conta corrente, usado quando o saldo fica negativo, geralmente com juros altos.                                                                   |
| 13  | **CET**                         | Custo Efetivo Total: junta juros, tarifas, seguros e impostos de um empréstimo para comparar o custo real.                                                                   |
| 14  | **Reserva de emergência**       | Dinheiro guardado e fácil de sacar para imprevistos, como consertos ou um mês sem renda.                                                                                     |
| 15  | **Gasto fixo e gasto variável** | Fixos se repetem todo mês, como o aluguel. Variáveis mudam conforme o uso, como o mercado.                                                                                   |
| 16  | **Margem**                      | O que sobra de cada venda depois de descontar os custos ligados àquela unidade.                                                                                              |
| 17  | **Ponto de equilíbrio**         | Quantas unidades precisam ser vendidas para cobrir todos os custos, sem prejuízo.                                                                                            |
| 18  | **Payback (Retorno)**           | Em quanto tempo o dinheiro investido em um projeto volta pelos resultados dele.                                                                                              |
| 19  | **ROI**                         | Retorno sobre o investimento: compara o resultado obtido com o total colocado no projeto.                                                                                    |
| 20  | **Patrimônio líquido**          | Tudo o que a família tem (saldos e bens informados) menos o que deve.                                                                                                        |
| 21  | **Liquidez**                    | A facilidade e a velocidade para transformar uma aplicação em dinheiro disponível na conta.                                                                                  |
| 22  | **Imposto regressivo**          | Regra em que a porcentagem de Imposto de Renda sobre o rendimento diminui quanto mais tempo o dinheiro fica aplicado.                                                        |
| 23  | **Parcelamento**                | Divisão de uma compra em vários pagamentos mensais, com ou sem juros embutidos.                                                                                              |
| 24  | **Orçamento**                   | Plano mensal de limites por categoria para acompanhar quanto entra e quanto sai da família.                                                                                  |
| 25  | **MEI**                         | Microempreendedor Individual: formato simplificado de CNPJ para quem trabalha por conta própria dentro do limite anual legal.                                                |
| 26  | **Transferência (TED)**         | Envio de dinheiro entre contas de bancos diferentes pelos canais tradicionais do sistema bancário.                                                                           |
| 27  | **Tag (Etiqueta)**              | Etiqueta livre usada para agrupar e achar gastos parecidos depois nos filtros.                                                                                               |
| 28  | **Risco**                       | Possibilidade de o valor oscilar ou ficar abaixo do aplicado, variando conforme o tipo de aplicação.                                                                         |

### 5.9 Gamificação ética

Adicionar **2 chaves** em [`AchievementKey.java`](../../../api/src/main/java/br/com/liberdadefamilia/gamification/domain/AchievementKey.java) (e no cliente TS [`gamification.ts`](../../../web/src/shared/api/gamification.ts) via `gen:api`, mais textos em `web/src/features/gamification/messages.pt-BR.ts`):

| Chave                   | Nome                      | Papéis                              | Módulo            | Critério                                          |
| ----------------------- | ------------------------- | ----------------------------------- | ----------------- | ------------------------------------------------- |
| `FIRST_LESSON`          | Primeira lição            | `OWNER`, `ADULT`, `YOUTH`, `VIEWER` | `ModuleKey.LEARN` | Pelo menos 1 lição concluída pela participação    |
| `FIRST_TRACK_COMPLETED` | Primeira trilha concluída | `OWNER`, `ADULT`, `YOUTH`, `VIEWER` | `ModuleKey.LEARN` | Todas as lições de pelo menos 1 trilha concluídas |

- **Avaliação:**
  - `LearnFacts` (ou método em `LearnExport` / pequena interface de fatos em `br.com.liberdadefamilia.learn`): `completedLessonsCount(ws, membershipId)` e `completedTrackCount(ws, membershipId)` (comparando `learning_lesson_progress` com os conjuntos canônicos de `LearningCatalog`).
  - [`AchievementListeners.java`](../../../api/src/main/java/br/com/liberdadefamilia/gamification/internal/AchievementListeners.java): novo `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` em `LearnLessonCompleted` chamando `service.evaluate(event.workspaceId(), event.membershipId(), false)` em transação `REQUIRES_NEW` (mesmo padrão de `VentureActivated` — ação local celebra se `gamification` estiver ligado).
  - Em `AchievementListeners.on(ModuleToggled)`: incluir `event.key() == ModuleKey.LEARN` na condição (avaliando com `silent = true`, igual a `ModuleKey.PLANNING`).
  - `AchievementService.qualifies(...)`: tratar `FIRST_LESSON` e `FIRST_TRACK_COMPLETED`. Quando `learn` ou `gamification` estiver desligado, nada novo é concedido; conquistas **não ganhas** ficam ocultas e conquistas **já ganhas** permanecem visíveis (mesmo padrão de [`GamificationController.java`](../../../api/src/main/java/br/com/liberdadefamilia/gamification/internal/GamificationController.java#L67-L70)). _(Decisão do desenho.)_
- **Ética:** zero streaks de leitura, zero metas diárias de estudo, zero penalidades, zero perda, zero notificação push.

### 5.10 Tempo real, LGPD, exportação e retenção

- **Ao vivo ([`LiveRelay.java`](../../../api/src/main/java/br/com/liberdadefamilia/live/internal/LiveRelay.java)):**
  - Escuta `LearnProgressChanged` (`AFTER_COMMIT`) e envia `{"entity":"learn-progress"}` com audiência `new Member(event.membershipId())` e módulo `ModuleKey.LEARN`.
  - Atualiza abas/aparelhos da própria pessoa sem disparar a dica de evento `live` (que continua exclusiva de lançamentos vindos de outro aparelho).
- **Portabilidade LGPD ([`ExportService.java`](../../../api/src/main/java/br/com/liberdadefamilia/privacy/internal/ExportService.java#L88)):**
  - Incrementar `FORMAT_VERSION` em **+1** sobre o valor atual de `main` no momento da implementação (hoje `FORMAT_VERSION = 11` → `12`), atualizando os testes em `api/src/test/java/br/com/liberdadefamilia/privacy/` que verificam a versão.
  - **Exportação pessoal (`writeMine`):**
    - JSON (`dados.json`): nova chave `learningProgress` com `{ trackSlug, lessonSlug, completedAt }`.
    - CSV (`aprender-progresso.csv`): cabeçalho `familia;trilha;licao;concluida_em` (UTF-8 com BOM, `;`, `\r\n`, via [`CsvWriter.java`](../../../api/src/main/java/br/com/liberdadefamilia/privacy/internal/CsvWriter.java) com neutralização de fórmula).
  - **Exportação da família (`writeFamily`, `Dono`):**
    - **Não** inclui o progresso individual de lições dos outros membros (segue exatamente o precedente de privacidade de `achievements` em [`AchievementJdbcExport.java`](../../../api/src/main/java/br/com/liberdadefamilia/gamification/internal/AchievementJdbcExport.java); o mapa `modules` já inclui `"learn"` automaticamente por iterar `ModuleKey.values()` em [`ExportService.java`](../../../api/src/main/java/br/com/liberdadefamilia/privacy/internal/ExportService.java#L449)). _(Decisão do desenho.)_
  - Referências oficiais, textos das trilhas, glossário e simulações não entram na exportação (são conteúdo estático público ou cálculos efêmeros).
- **Exclusão e retenção:**
  - Sair da família: `LearnMemberListener` (`MemberRemoved`) e FK `ON DELETE CASCADE` apagam o progresso daquela participação.
  - Excluir conta ou família: cascata em `workspaces` / `memberships` remove tudo após o prazo padrão de 30 dias.
  - **Política de privacidade:** nova versão nos dois trilhos (`WITHOUT_BILLING` e `WITH_BILLING`) em [`LegalDocuments.java`](../../../api/src/main/java/br/com/liberdadefamilia/privacy/internal/LegalDocuments.java) e `web/src/features/legal/legalConfig.ts`, encadeada em **`LegalDocuments.KEEPS_ACCEPTANCE`** (aviso passivo, sem bloquear famílias existentes com `DocumentsGate` — mesmo padrão dos módulos opcionais `11.1–11.4` e `12.1–12.4`), explicando em linguagem simples que o progresso das lições do módulo Aprender é guardado por membro, incluído na exportação pessoal e apagado ao sair ou excluir a conta, e que os simuladores não guardam os valores digitados. _(Decisão do desenho.)_

## 6. O que fica com quem constrói

- **Nomes exatos de classes DTO, OpenAPI tags e componentes React** (respeitando o padrão de `gamification`, `indicators` e `markets`).
- **Decisões tomadas na revisão do desenho (`*(Decisão do desenho)*`):**
  - **`YOUTH` e inflação pessoal:** alinhado aos Planos 10 e 13 (`YOUTH` pode ver `personalInflation` percentual quando `markets` estiver ligado e aberto; `reserve` permanece estritamente `null`).
  - **Portão do plano Família em `prefill`:** `markets.PersonalInflationReference` verifica cobrança desligada ou plano `FAMILY` sem criar dependência `learn → billing`.
  - **Independência de `14.1` frente a `13.2`:** na `14.1`, `learn` depende apenas de `{"workspace", "indicators", "planning", "shared"}` e devolve `personalInflation = null`. A ligação `learn → markets` entra em commit/PR curto após `13.2` estar na `main`.
  - **Privacidade na exportação:** `learningProgress` entra apenas em `writeMine` (mesmo precedente de `achievements`), nunca em `writeFamily`.
  - **Política de privacidade sem re-aceite bloqueante:** atualiza os dois trilhos usando `LegalDocuments.KEEPS_ACCEPTANCE`.
  - **Conquistas de `learn` desligado:** oculta apenas não ganhas, mantendo já ganhas visíveis (`GamificationController`).
  - **Flyway sequencial:** `out-of-order = false`; usar `V60__learn.sql` somente após `V44–V46`/`V50` ou o próximo número sequencial livre na `main`.
- **Coordenação com o Plano 13 (ponto de atenção #1):** a [spec do Plano 13](2026-12-28-liberdade-plan-13-feira-v2-design.md) define `InflationReference.latestIpca12m()` / `InflationSnapshot` em `br.com.liberdadefamilia.indicators`. Quem mesclar primeiro (`13.2` ou `14.1`) publica `InflationReference`; o outro reutiliza sem duplicar. A `14.1` acrescenta `IndicatorRates` (para `SELIC_TARGET` e `CDI`), e a integração pós-`13.2` adiciona `PersonalInflationReference` em `markets`.
- **Numeração real da migração (ponto de atenção #2):** confirmar o próximo número sequencial livre na `main` ao abrir o PR `14.1` e garantir `ALTER TABLE workspace_modules` com **todos** os valores existentes + `'learn'`.
- **`FORMAT_VERSION` real (ponto de atenção #3):** hoje `ExportService.java` está em `11`; aplicar `+1` sobre o valor de `main` no momento do PR `14.1` (se o Plano 12 ou 13 já tiver subido para `12`/`13`, usar o próximo inteiro).
- **Extração de `EChart` (ponto de atenção #4):** tanto o Plano 13 quanto o Plano 14 precisam de `EChart` fora de `features/dashboard`. Quem mesclar primeiro extrai `web/src/shared/ui/EChart.tsx` (sem export no barrel `shared/ui/index.ts`, preservando `check:chunks` e `boundaries.js` e mantendo o allowlist atual de 6 módulos); o outro apenas reutiliza.
- **Reuso de `MonthlyRate` vs. `ventures/domain/MonthlyRoot` (ponto de atenção #5):** manter `MonthlyRate` em `learn/domain` evita tocar `ventures` (escopo do Plano 14); se no futuro surgir um terceiro consumidor, promover para `shared`.
- **Checagem HTTP das URLs oficiais (ponto de atenção #6):** confirmar HTTP 200 dos 7 links da §5.7 ao implementar o PR `14.2`, ajustando caminhos profundos se algum portal público mudou de URL.
- **Formatação de saldos extremos no `compound` (ponto de atenção #7):** `initialAmount = 999999999.99`, `100% a.a.`, `50 anos` produz valores da ordem de `10^24` (que cabem em `BigDecimal`, mas o formatador de centavos do cliente precisa aceitar ou formatar strings decimais grandes sem estouro de precisão / notação científica).
- **Paridade de slugs backend ↔ frontend:** escolher o mecanismo mais simples (ex.: teste em `web` lendo `api/openapi.json` com `enum` de `trackSlug`/`lessonSlug`, ou fixture JSON compartilhada de teste).
- **Microcópia final das 25 lições e checklists:** em PT-BR curto, gênero neutro, CVM-safe, validada por teste automatizado no CI.

## 7. Testes

**Backend (`api`):**

- **Unitários (`learn/domain`, JaCoCo ≥90%):**
  - `MonthlyRate`: `0%`, `10%`, `12%`, `100%`, taxa negativa (`-5%`), reconversão `(1 + i_m)^12 - 1 ≈ r_a`.
  - `CompoundSimulator`: caso do PRD (`10%` e `4%` → `5,77%` real), `0%` juros, `0%` inflação, inflação acima da taxa (real negativo), ambos os aportes `0`, 50 anos, comparação com o mesmo resultado bruto de `InvestmentSimulator` para a mesma entrada.
  - `CashVsInstallmentsSimulator`: `TIE` (0% desconto, 0% rendimento), `CASH_LOWER_PV`, `INSTALLMENTS_LOWER_PV`, `firstInstallmentToday` `false` vs `true`, `breakEvenDiscountPercent`, parcelas `2` e `48`.
  - `DebtVsSaveSimulator`: dívida `0%`, `optionalExtraPayment = 0` (`NO_EXTRA_PAYMENT`), cenário A vs B com mesmo desembolso mensal, dívida que cresce (`pagamento ≤ juros` → `debtGrowsWarning`, sem loop), quitação acima de 600 meses, taxa anual equivalente (`10% a.m.` → `213,84% a.a.`).
  - `ReservePlannerSimulator`: já atingida (`0` meses), `monthlyDeposit = 0`, `> 600` meses (`exceedsHorizon`), arredondamento `floor` 1 casa em `currentMonthsCovered`, sensibilidade com retorno real positivo e negativo.
  - `LearningCatalog`: slugs únicos em `^[a-z0-9-]{1,64}$`, 5 trilhas com 5 lições cada.
- **Integração e segurança:**
  - `ApplicationModulesTest`: zero violações e zero ciclos no Spring Modulith.
  - `LearnSchemaIT`: migração `V60` (ou sequencial), `CHECK` de `workspace_modules` aceitando `'learn'` e rejeitando inválidos, `CHECK` de slugs, FK composta e cascata em remoção/exclusão.
  - `LearnProgressIT`: `PUT` idempotente (2ª chamada não republica `LearnLessonCompleted`), `DELETE` idempotente, slug desconhecido → `404`, progresso isolado por membro (membro A nunca vê nem altera progresso de B), módulo `learn` desligado → recusado e dados preservados ao religar.
  - `LearnPrefillIT` e `RoleMatrixIT`: os 4 papéis acessam `progress` e `simulations/*` mesmo no plano Grátis; **teste obrigatório de isolamento do Jovem**: com `indicators` e `planning` ligados, `YOUTH` recebe `rates` mas recebe `reserve = null`. `OWNER`/`ADULT`/`VIEWER` recebem ambos quando ligados e `null` quando desligados. Na integração pós-`13.2`, testar também que `personalInflation` vem preenchida apenas com `markets` ligado e plano `FAMILY` (ou cobrança desligada), e `null` no plano `FREE` com cobrança ligada.
  - `LearnAchievementsIT`: `FIRST_LESSON` e `FIRST_TRACK_COMPLETED` concedidas via `AFTER_COMMIT`, não concedidas com `gamification` ou `learn` desligado, concedidas com `silent = true` ao religar `learn` ou `gamification`, ocultando não ganhas e mantendo visíveis as já ganhas quando `learn` é desligado.
  - `LearnExportIT`: `aprender-progresso.csv` e chave `learningProgress` no `dados.json` **apenas em `writeMine`** (ausente em `writeFamily`), `FORMAT_VERSION` incrementado, limpeza após `MemberRemoved`.
  - `LegalDocumentsIT` / `DocumentsBillingIT`: nova versão da política nos dois trilhos mantém `KEEPS_ACCEPTANCE` (sem bloquear famílias existentes).
  - `OpenApiContractIT` e `OpenApiDriftIT`: contrato atualizado (`api/openapi.json` e `gen:api`), incluindo `"learn"` em `allowableValues` de `/modules/{key}`.

**Frontend (`web`) e E2E:**

- `eslint` / `boundaries.test.js`: `'learn'` em `OPTIONAL` (bloqueia import de `ventures`, `dashboard`, `planning`, etc.).
- `helpCoverage.test.ts`, `catalog.test.ts`, `shared/help/messages.test.ts`, `features/help/messages.test.ts`: todas as rotas `/mais/aprender/*` cobertas, zero tela com dica e tour, limites de 140/280 chars e zero `LOSS`.
- `learnTexts.test.ts` (espelhando [`ventures/investments/texts.test.ts`](../../../web/src/features/ventures/investments/texts.test.ts)): zero palavras de recomendação, zero `LOSS`, zero nomes próprios fora da lista oficial permitida, siglas explicadas na 1ª ocorrência, data do FGC citada, todas as referências com `https://`, glossário com ≥25 termos e paridade de slugs com o catálogo.
- Testes de componente: busca no glossário (sem acento, vazio), destaque de `mesada-e-jovens` para `YOUTH`, alternância de lição (online/offline), formulários e `SourceStamp` / `"valor informado por você"` nos 4 simuladores, presença de `Disclaimer` em todas as telas exigidas, tabela acessível equivalente aos gráficos.
- `npm run check:chunks`: pacote inicial permanece abaixo de 200 KB gzip e módulos `learn` / `echarts` ficam fora do bundle inicial.
- **E2E (Playwright) e acessibilidade:** ligar `learn` em `/mais/modulos`, abrir `/mais/aprender` (tour de 3 passos), concluir lição em trilha (ver conquista `FIRST_LESSON` se `gamification` ON), filtrar glossário, rodar os 4 simuladores (inclusive com `YOUTH` confirmando ausência de pré-preenchimento de reserva) e rodar `axe-core` WCAG 2.2 AA nos dois temas (claro e escuro).

## 8. Entrega

Três PRs verticais e independentes, cada um passando verde sozinho (mais um commit/PR fino de ligação `learn → markets` depois que `13.2` entrar na `main`):

1. **14.1 — Backend `learn`:** `V60__learn.sql` (ou próximo número sequencial livre na `main`), `ModuleKey.LEARN`, `ModuleController` (`allowableValues`), pacote `learn` (`domain`, catálogo, 4 simuladores, `progress` e `prefill` com isolamento de `YOUTH` e reuso de `InflationReference` + `IndicatorRates`, deixando `personalInflation = null` até `13.2`), eventos `LearnLessonCompleted` e `LearnProgressChanged`, conquistas `FIRST_LESSON` e `FIRST_TRACK_COMPLETED`, aviso `live`, exportação LGPD pessoal (`aprender-progresso.csv` + `FORMAT_VERSION` +1), política de privacidade `KEEPS_ACCEPTANCE`, OpenAPI (`api/openapi.json`) e testes de unidade/integração/Modulith.
2. **14.2 — Central "Aprender" (conteúdo):** `features/learn` (`register`, hub, 5 trilhas com 5 lições e checklist, referências oficiais, glossário pesquisável de 28 termos), `OPTIONAL` em `boundaries.js`, `moduleCatalog`, `MorePage`, `routes.tsx`, `shared/api/learn.ts`, `shared/help/catalog.ts` (tour `learn` + dicas de subtelas), `helpCoverage`, testes CVM/copy e `check:chunks`.
3. **14.3 — Simuladores UI, gráficos acessíveis e E2E:** extração/wrapper de `EChart` em `web/src/shared/ui/EChart.tsx` (fora do barrel, respeitando `boundaries.js`), UI dos 4 simuladores com pré-preenchimento, `SourceStamp`, tabelas acessíveis, validação offline, testes E2E (incluindo cenário `YOUTH`) e auditoria `axe` WCAG 2.2 AA nos dois temas.
