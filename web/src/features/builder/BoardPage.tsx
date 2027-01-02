import { useId, useMemo, useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'
import { Link, useParams } from 'react-router'
import { ApiError, useCurrentWorkspace } from '@/shared/api'
import {
  useBuilderBoard,
  useRefreshBoardBindings,
  useUpdateBuilderBoard,
  type ApiBoardDefinition,
  type BindingSourceItem,
  type BoardDetailView,
} from '@/shared/api/builder'
import { PageTip } from '@/shared/help'
import { registerMessages } from '@/shared/i18n'
import { DEFAULT_CURRENCY } from '@/shared/money'
import { useOnline } from '@/shared/offline'
import { useDocumentTitle } from '@/shared/ui'
import { Disclaimer } from '@/shared/ui/Disclaimer'
import { BoardChartSection } from './BoardChartSection'
import { evaluateBoard } from './engine/evaluator'
import type {
  BindingSource,
  BoardDefinition,
  ColumnDef,
  SummaryDef,
  ValueType,
  VariableDef,
} from './engine/types'
import { FormulaEditorSheet } from './FormulaEditorSheet'
import { builderMessages } from './messages.pt-BR'
import { SummariesSection } from './SummariesSection'
import { TableSection } from './TableSection'
import { VariablesSection } from './VariablesSection'

registerMessages(builderMessages)

const focus = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'

type FormulaTarget =
  | { kind: 'summary'; slug: string; label: string; format: ValueType; formula: string }
  | { kind: 'variable'; slug: string; label: string; format: ValueType; formula: string }
  | {
      kind: 'column'
      tableSlug: string
      columnSlug: string
      label: string
      format: ValueType
      formula: string
    }

function toEngineDefinition(apiDef: ApiBoardDefinition, currency: string): BoardDefinition {
  return {
    schemaVersion: apiDef.schemaVersion,
    currency,
    variables: apiDef.variables.map((v) => ({
      slug: v.slug,
      label: v.label,
      type: v.type,
      mode: v.mode,
      value: v.value,
      formula: v.formula,
      binding: v.binding
        ? {
            source: v.binding.source,
            fallbackValue: v.binding.fallbackValue,
            snapshot: v.binding.snapshot
              ? {
                  value: v.binding.snapshot.value,
                  referenceDate: v.binding.snapshot.referenceDate,
                  sourceName: v.binding.snapshot.sourceName,
                  sourceUrl: v.binding.snapshot.sourceUrl,
                  stale: v.binding.snapshot.stale,
                  unavailable: v.binding.snapshot.unavailable,
                  updatedAt: v.binding.snapshot.updatedAt,
                }
              : null,
          }
        : null,
    })),
    tables: apiDef.tables.map((t) => ({
      slug: t.slug,
      title: t.title,
      columns: t.columns.map((c) => ({
        slug: c.slug,
        label: c.label,
        type: c.type,
        format: c.format,
        formula: c.formula,
      })),
      rows: t.rows.map((r) => {
        const clean: Record<string, string> = {}
        for (const [k, val] of Object.entries(r.cells)) {
          if (val !== null) clean[k] = val
        }
        return { id: r.id, cells: clean }
      }),
    })),
    summaries: apiDef.summaries.map((s) => ({
      slug: s.slug,
      label: s.label,
      format: s.format,
      formula: s.formula,
    })),
    chart: apiDef.chart
      ? {
          title: apiDef.chart.title,
          type: apiDef.chart.type,
          tableSlug: apiDef.chart.tableSlug,
          labelColumnSlug: apiDef.chart.labelColumnSlug,
          valueColumnSlug: apiDef.chart.valueColumnSlug,
        }
      : null,
  }
}

function toApiDefinition(def: BoardDefinition): ApiBoardDefinition {
  return {
    schemaVersion: def.schemaVersion,
    variables: def.variables.map((v) => ({
      slug: v.slug,
      label: v.label,
      type: v.type,
      mode: v.mode,
      value: v.value ?? null,
      formula: v.formula ?? null,
      binding: v.binding
        ? {
            source: v.binding.source ?? 'INDICATOR_SELIC_TARGET',
            fallbackValue: v.binding.fallbackValue ?? null,
            snapshot: v.binding.snapshot
              ? {
                  value: v.binding.snapshot.value ?? null,
                  referenceDate: v.binding.snapshot.referenceDate ?? null,
                  sourceName: v.binding.snapshot.sourceName ?? null,
                  sourceUrl: v.binding.snapshot.sourceUrl ?? null,
                  stale: v.binding.snapshot.stale,
                  unavailable: v.binding.snapshot.unavailable,
                  updatedAt: v.binding.snapshot.updatedAt ?? null,
                }
              : null,
          }
        : null,
    })),
    tables: def.tables.map((t) => ({
      slug: t.slug,
      title: t.title,
      columns: t.columns.map((c) => ({
        slug: c.slug,
        label: c.label,
        type: c.type,
        format: c.format ?? 'NUMBER',
        formula: c.formula ?? null,
      })),
      rows: t.rows.map((r) => {
        const clean: Record<string, string> = {}
        for (const [k, val] of Object.entries(r.cells)) {
          if (val !== null) clean[k] = val
        }
        return { id: r.id, cells: clean }
      }),
    })),
    summaries: def.summaries.map((s) => ({
      slug: s.slug,
      label: s.label,
      format: s.format,
      formula: s.formula,
    })),
    chart: def.chart
      ? {
          title: def.chart.title,
          type: def.chart.type,
          tableSlug: def.chart.tableSlug,
          labelColumnSlug: def.chart.labelColumnSlug,
          valueColumnSlug: def.chart.valueColumnSlug,
        }
      : null,
  }
}

interface BoardEditorProps {
  board: BoardDetailView
  ws: string
  currency: string
  canEdit: boolean
  onReload: () => void
}

function BoardEditor({ board, ws, currency, canEdit, onReload }: BoardEditorProps) {
  const intl = useIntl()
  const online = useOnline()
  const updateBoard = useUpdateBuilderBoard(ws, board.id)
  const refreshBindings = useRefreshBoardBindings(ws, board.id)

  const [title, setTitle] = useState(board.title)
  const [draft, setDraft] = useState<BoardDefinition>(() =>
    toEngineDefinition(board.definition, currency),
  )
  const [formulaTarget, setFormulaTarget] = useState<FormulaTarget | null>(null)
  const [statusKind, setStatusKind] = useState<'idle' | 'saved' | 'offline' | 'conflict' | 'error'>(
    'idle',
  )
  const titleInputId = useId()
  const tablesHeadingId = useId()

  useDocumentTitle(title)

  const evaluated = useMemo(() => evaluateBoard(draft), [draft])
  const hasConnectedVariables = draft.variables.some((v) => v.mode === 'CONNECTED')
  const hasOfficialIndicators = evaluated.hasOfficialIndicators
  const showDisclaimer =
    board.templateSlug === 'comparador-compras-financiamento' || hasOfficialIndicators

  const availableNames = useMemo(() => {
    const names: string[] = []
    for (const v of draft.variables) names.push(v.slug)
    for (const t of draft.tables) {
      for (const c of t.columns) names.push(`${t.slug}.${c.slug}`)
    }
    for (const s of draft.summaries) names.push(s.slug)
    return names
  }, [draft])

  function handleChangeVariableValue(slug: string, nextValue: string) {
    setStatusKind('idle')
    setDraft((prev) => ({
      ...prev,
      variables: prev.variables.map((v) => (v.slug === slug ? { ...v, value: nextValue } : v)),
    }))
  }

  function handleAddVariable() {
    setStatusKind('idle')
    const idx = draft.variables.length + 1
    const slug = `var_${idx}`
    setDraft((prev) => ({
      ...prev,
      variables: [
        ...prev.variables,
        { slug, label: `Variável ${idx}`, type: 'MONEY', mode: 'MANUAL', value: '0' },
      ],
    }))
  }

  function handleRemoveVariable(slug: string) {
    setStatusKind('idle')
    setDraft((prev) => ({
      ...prev,
      variables: prev.variables.filter((v) => v.slug !== slug),
    }))
  }

  function handleConnectVariable(
    slug: string,
    source: BindingSource,
    item: BindingSourceItem | undefined,
  ) {
    setStatusKind('idle')
    setDraft((prev) => ({
      ...prev,
      variables: prev.variables.map((v) =>
        v.slug !== slug
          ? v
          : {
              ...v,
              type: item?.type ?? v.type,
              mode: 'CONNECTED',
              value: null,
              formula: null,
              binding: {
                source,
                fallbackValue: v.binding?.fallbackValue ?? null,
                snapshot:
                  item && item.status === 'AVAILABLE'
                    ? {
                        value: item.value,
                        referenceDate: item.referenceDate,
                        sourceName: item.sourceName,
                        sourceUrl: item.sourceUrl,
                        updatedAt: item.updatedAt,
                        stale: item.stale,
                        unavailable: false,
                      }
                    : (v.binding?.snapshot ?? null),
              },
            },
      ),
    }))
  }

  function handleChangeFallback(slug: string, fallbackValue: string) {
    setStatusKind('idle')
    setDraft((prev) => ({
      ...prev,
      variables: prev.variables.map((v) =>
        v.slug !== slug || !v.binding
          ? v
          : { ...v, binding: { ...v.binding, fallbackValue: fallbackValue || null } },
      ),
    }))
  }

  function handleDisconnectVariable(slug: string) {
    setStatusKind('idle')
    setDraft((prev) => ({
      ...prev,
      variables: prev.variables.map((v) =>
        v.slug !== slug
          ? v
          : {
              ...v,
              mode: 'MANUAL',
              value: v.binding?.snapshot?.value ?? v.binding?.fallbackValue ?? '0',
              binding: null,
            },
      ),
    }))
  }

  async function handleRefreshBindings() {
    if (!canEdit || !online) return
    setStatusKind('idle')
    try {
      const updated = await refreshBindings.mutateAsync()
      setDraft(toEngineDefinition(updated.definition, currency))
      setStatusKind('saved')
    } catch {
      setStatusKind('error')
    }
  }

  function handleChangeCell(tableSlug: string, rowId: string, colSlug: string, value: string) {
    setStatusKind('idle')
    setDraft((prev) => ({
      ...prev,
      tables: prev.tables.map((t) =>
        t.slug !== tableSlug
          ? t
          : {
              ...t,
              rows: t.rows.map((r) =>
                r.id !== rowId ? r : { ...r, cells: { ...r.cells, [colSlug]: value } },
              ),
            },
      ),
    }))
  }

  function handleAddRow(tableSlug: string) {
    setStatusKind('idle')
    setDraft((prev) => ({
      ...prev,
      tables: prev.tables.map((t) => {
        if (t.slug !== tableSlug) return t
        const cells: Record<string, string | null> = {}
        for (const c of t.columns) {
          if (c.type !== 'FORMULA') cells[c.slug] = c.type === 'TEXT' ? '' : '0'
        }
        return { ...t, rows: [...t.rows, { id: crypto.randomUUID(), cells }] }
      }),
    }))
  }

  function handleRemoveRow(tableSlug: string, rowId: string) {
    setStatusKind('idle')
    setDraft((prev) => ({
      ...prev,
      tables: prev.tables.map((t) =>
        t.slug !== tableSlug ? t : { ...t, rows: t.rows.filter((r) => r.id !== rowId) },
      ),
    }))
  }

  function handleApplyFormula(nextFormula: string) {
    if (!formulaTarget) return
    setStatusKind('idle')
    if (formulaTarget.kind === 'summary') {
      setDraft((prev) => ({
        ...prev,
        summaries: prev.summaries.map((s) =>
          s.slug === formulaTarget.slug ? { ...s, formula: nextFormula } : s,
        ),
      }))
    } else if (formulaTarget.kind === 'variable') {
      setDraft((prev) => ({
        ...prev,
        variables: prev.variables.map((v) =>
          v.slug === formulaTarget.slug ? { ...v, formula: nextFormula } : v,
        ),
      }))
    } else {
      setDraft((prev) => ({
        ...prev,
        tables: prev.tables.map((t) =>
          t.slug !== formulaTarget.tableSlug
            ? t
            : {
                ...t,
                columns: t.columns.map((c) =>
                  c.slug === formulaTarget.columnSlug ? { ...c, formula: nextFormula } : c,
                ),
              },
        ),
      }))
    }
  }

  function handleResetWhatIf() {
    setTitle(board.title)
    setDraft(toEngineDefinition(board.definition, currency))
  }

  async function handleSave() {
    if (!canEdit) return
    if (!online) {
      setStatusKind('offline')
      return
    }
    setStatusKind('idle')
    try {
      await updateBoard.mutateAsync({
        title: title.trim() || board.title,
        description: board.description,
        definition: toApiDefinition(draft),
        version: board.version,
      })
      setStatusKind('saved')
    } catch (err) {
      if (err instanceof ApiError && err.status === 409) {
        setStatusKind('conflict')
      } else {
        setStatusKind('error')
      }
    }
  }

  return (
    <>
      {showDisclaimer && (
        <Disclaimer>
          {intl.formatMessage({
            id: hasOfficialIndicators ? 'builder.board.cvmDisclaimer' : 'builder.board.disclaimer',
          })}
        </Disclaimer>
      )}
      <PageTip id="builder-board" />
      <main className="mx-auto flex max-w-3xl flex-col gap-6 p-6">
        <header className="flex flex-col gap-3">
          <Link
            to="/mais/construtor"
            className={`self-start text-sm text-primary underline ${focus}`}
          >
            <FormattedMessage id="builder.board.back" />
          </Link>

          <h1 className="text-2xl font-semibold">{title}</h1>

          {canEdit && (
            <div className="flex flex-col gap-2 sm:flex-row sm:items-end">
              <div className="flex flex-1 flex-col gap-1">
                <label htmlFor={titleInputId} className="text-xs font-medium text-text-muted">
                  <FormattedMessage id="builder.board.titleLabel" />
                </label>
                <input
                  id={titleInputId}
                  type="text"
                  value={title}
                  onChange={(event) => {
                    setStatusKind('idle')
                    setTitle(event.target.value)
                  }}
                  className={`min-h-12 w-full rounded-field border border-text-muted/50 bg-surface px-3 text-base font-medium ${focus}`}
                />
              </div>
              <button
                type="button"
                disabled={updateBoard.isPending}
                onClick={() => void handleSave()}
                className={`min-h-12 rounded-field bg-primary px-6 text-sm font-medium text-on-primary disabled:opacity-50 ${focus}`}
              >
                <FormattedMessage
                  id={updateBoard.isPending ? 'builder.board.saving' : 'builder.board.save'}
                />
              </button>
            </div>
          )}

          {canEdit && hasConnectedVariables && (
            <div className="flex flex-col gap-1">
              <button
                type="button"
                disabled={!online || refreshBindings.isPending}
                onClick={() => void handleRefreshBindings()}
                className={`min-h-12 self-start rounded-field border border-primary px-4 text-sm font-medium text-primary disabled:opacity-50 ${focus}`}
              >
                <FormattedMessage
                  id={
                    refreshBindings.isPending
                      ? 'builder.binding.refreshing'
                      : 'builder.binding.refresh'
                  }
                />
              </button>
              {!online && (
                <p role="status" className="text-xs text-text-muted">
                  <FormattedMessage id="builder.binding.offlineRefreshDisabled" />
                </p>
              )}
            </div>
          )}
        </header>

        {!canEdit && (
          <div
            role="status"
            aria-live="polite"
            className="flex flex-col gap-3 rounded-field border border-primary/40 bg-surface p-4 text-sm"
          >
            <p>
              <FormattedMessage id="builder.board.whatIfBanner" />
            </p>
            <button
              type="button"
              onClick={handleResetWhatIf}
              className={`min-h-12 self-start rounded-field border border-primary px-4 font-medium text-primary ${focus}`}
            >
              <FormattedMessage id="builder.board.resetWhatIf" />
            </button>
          </div>
        )}

        {statusKind === 'saved' && (
          <p role="status" aria-live="polite" className="text-sm font-medium text-primary">
            <FormattedMessage id="builder.board.saved" />
          </p>
        )}

        {statusKind === 'offline' && (
          <div
            role="status"
            aria-live="polite"
            className="rounded-field border border-text-muted/40 bg-surface p-4 text-sm"
          >
            <FormattedMessage id="builder.board.offlineNotice" />
          </div>
        )}

        {statusKind === 'conflict' && (
          <div
            role="alert"
            aria-live="polite"
            className="flex flex-col gap-3 rounded-field border border-danger/50 bg-surface p-4 text-sm"
          >
            <p className="font-medium">
              <FormattedMessage id="builder.board.conflictNotice" />
            </p>
            <button
              type="button"
              onClick={() => {
                setStatusKind('idle')
                onReload()
              }}
              className={`min-h-12 self-start rounded-field border border-primary px-4 font-medium text-primary ${focus}`}
            >
              <FormattedMessage id="builder.board.reloadCurrent" />
            </button>
          </div>
        )}

        {statusKind === 'error' && (
          <p role="alert" aria-live="polite" className="text-sm text-danger">
            <FormattedMessage id="builder.board.saveFailed" />
          </p>
        )}

        <SummariesSection
          summaries={draft.summaries}
          evaluated={evaluated.summaries}
          currency={currency}
          canEditStructure={canEdit}
          onEditFormula={(s: SummaryDef) =>
            setFormulaTarget({
              kind: 'summary',
              slug: s.slug,
              label: s.label,
              format: s.format,
              formula: s.formula,
            })
          }
        />

        <VariablesSection
          ws={ws}
          online={online}
          variables={draft.variables}
          evaluated={evaluated.variables}
          currency={currency}
          canEditStructure={canEdit}
          onChangeValue={handleChangeVariableValue}
          onConnectVariable={handleConnectVariable}
          onChangeFallback={handleChangeFallback}
          onDisconnectVariable={handleDisconnectVariable}
          onEditFormula={(v: VariableDef) =>
            setFormulaTarget({
              kind: 'variable',
              slug: v.slug,
              label: v.label,
              format: v.type,
              formula: v.formula ?? '',
            })
          }
          onAddVariable={handleAddVariable}
          onRemoveVariable={handleRemoveVariable}
        />

        {draft.tables.length > 0 && (
          <section aria-labelledby={tablesHeadingId} className="flex flex-col gap-4">
            <h2 id={tablesHeadingId} className="text-lg font-semibold">
              <FormattedMessage id="builder.board.tablesHeading" />
            </h2>
            {draft.tables.map((table) => (
              <TableSection
                key={table.slug}
                table={table}
                evaluated={evaluated.tables[table.slug]}
                currency={currency}
                canEditStructure={canEdit}
                onChangeCell={handleChangeCell}
                onAddRow={handleAddRow}
                onRemoveRow={handleRemoveRow}
                onEditColumnFormula={(tableSlug: string, col: ColumnDef) =>
                  setFormulaTarget({
                    kind: 'column',
                    tableSlug,
                    columnSlug: col.slug,
                    label: col.label,
                    format: col.format ?? 'NUMBER',
                    formula: col.formula ?? '',
                  })
                }
              />
            ))}
          </section>
        )}

        {draft.tables.length > 0 && (
          <BoardChartSection
            chart={draft.chart}
            tables={draft.tables}
            evaluatedTables={evaluated.tables}
            currency={currency}
            canEditStructure={canEdit}
            onChangeChart={(nextChart) => {
              setStatusKind('idle')
              setDraft((prev) => ({ ...prev, chart: nextChart }))
            }}
          />
        )}
      </main>

      {formulaTarget && (
        <FormulaEditorSheet
          key={`${formulaTarget.kind}-${formulaTarget.label}-${formulaTarget.formula}`}
          open
          initialFormula={formulaTarget.formula}
          targetLabel={formulaTarget.label}
          targetFormat={formulaTarget.format}
          definition={draft}
          availableNames={availableNames}
          currency={currency}
          onApply={handleApplyFormula}
          onClose={() => setFormulaTarget(null)}
        />
      )}
    </>
  )
}

/** Reactive board screen (`/mais/construtor/:id`). */
export function BoardPage() {
  const { id = '' } = useParams()
  const workspace = useCurrentWorkspace()
  const ws = workspace?.id ?? ''
  const currency = workspace?.currency ?? DEFAULT_CURRENCY
  const canEdit = workspace?.role === 'OWNER' || workspace?.role === 'ADULT'
  const boardQuery = useBuilderBoard(ws, id)
  const [reloadNonce, setReloadNonce] = useState(0)

  if (boardQuery.isLoading) {
    return (
      <main className="mx-auto flex max-w-3xl flex-col gap-4 p-6">
        <p role="status">
          <FormattedMessage id="common.loading" />
        </p>
      </main>
    )
  }

  if (boardQuery.isError || !boardQuery.data) {
    return (
      <main className="mx-auto flex max-w-3xl flex-col gap-4 p-6">
        <Link
          to="/mais/construtor"
          className={`self-start text-sm text-primary underline ${focus}`}
        >
          <FormattedMessage id="builder.board.back" />
        </Link>
        <p role="alert" className="text-sm text-danger">
          <FormattedMessage id="builder.board.loadFailed" />
        </p>
      </main>
    )
  }

  return (
    <BoardEditor
      key={`${boardQuery.data.id}-${reloadNonce}`}
      board={boardQuery.data}
      ws={ws}
      currency={currency}
      canEdit={canEdit}
      onReload={() => {
        void boardQuery.refetch().then(() => setReloadNonce((n) => n + 1))
      }}
    />
  )
}
