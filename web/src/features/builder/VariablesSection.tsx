import { useId, useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'
import type { BindingSourceItem } from '@/shared/api/builder'
import { SourceStamp } from '@/shared/ui/SourceStamp'
import { ConnectedVariablePicker } from './ConnectedVariablePicker'
import { formatDisplayValue, parsePtBrNumberInput } from './engine/format'
import {
  isOfficialIndicatorSource,
  type BindingSource,
  type EvaluatedCell,
  type VariableDef,
} from './engine/types'
import { formatFormulaError } from './formatFormulaError'

interface VariablesSectionProps {
  ws: string
  online: boolean
  variables: VariableDef[]
  evaluated: Record<string, EvaluatedCell>
  currency: string
  canEditStructure: boolean
  onChangeValue: (slug: string, nextValue: string) => void
  onConnectVariable: (
    slug: string,
    source: BindingSource,
    item: BindingSourceItem | undefined,
  ) => void
  onChangeFallback: (slug: string, fallbackValue: string) => void
  onDisconnectVariable: (slug: string) => void
  onEditFormula: (variable: VariableDef) => void
  onAddVariable: () => void
  onRemoveVariable: (slug: string) => void
}

const focus = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'

function formatSnapshotDate(
  intl: ReturnType<typeof useIntl>,
  iso: string | null | undefined,
): string {
  if (!iso) return ''
  const parsed = Date.parse(iso)
  if (Number.isNaN(parsed)) return ''
  return intl.formatDate(parsed, { day: '2-digit', month: '2-digit', year: 'numeric' })
}

export function VariablesSection({
  ws,
  online,
  variables,
  evaluated,
  currency,
  canEditStructure,
  onChangeValue,
  onConnectVariable,
  onChangeFallback,
  onDisconnectVariable,
  onEditFormula,
  onAddVariable,
  onRemoveVariable,
}: VariablesSectionProps) {
  const intl = useIntl()
  const headingId = useId()
  const [openPickerSlug, setOpenPickerSlug] = useState<string | null>(null)

  return (
    <section aria-labelledby={headingId} className="flex flex-col gap-3">
      <div className="flex items-center justify-between gap-2">
        <h2 id={headingId} className="text-lg font-semibold">
          <FormattedMessage id="builder.board.variablesHeading" />
        </h2>
        {canEditStructure && (
          <button
            type="button"
            onClick={onAddVariable}
            className={`min-h-12 rounded-field border border-primary px-3 text-sm font-medium text-primary ${focus}`}
          >
            <FormattedMessage id="builder.board.addVariable" />
          </button>
        )}
      </div>

      {variables.length === 0 ? (
        <p className="text-sm text-text-muted">
          <FormattedMessage id="builder.board.emptyVariables" />
        </p>
      ) : (
        <div className="flex flex-col gap-3">
          {variables.map((variable) => {
            const cell = evaluated[variable.slug]
            const error = cell?.error ?? null
            const inputId = `builder-var-${variable.slug}`
            const isConnected = variable.mode === 'CONNECTED'
            const snapshot = variable.binding?.snapshot ?? null
            const isOfficial = isConnected && isOfficialIndicatorSource(variable.binding?.source)
            const savedDate = formatSnapshotDate(
              intl,
              snapshot?.updatedAt ?? snapshot?.referenceDate,
            )
            const pickerOpen = openPickerSlug === variable.slug

            return (
              <div
                key={variable.slug}
                className="flex flex-col gap-2 rounded-field border border-text-muted/30 bg-surface p-4"
              >
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <label htmlFor={inputId} className="text-sm font-medium">
                    {variable.label}{' '}
                    <span className="font-mono text-xs text-text-muted">({variable.slug})</span>
                  </label>
                  <div className="flex flex-wrap gap-2">
                    {canEditStructure && variable.mode === 'FORMULA' && (
                      <button
                        type="button"
                        onClick={() => onEditFormula(variable)}
                        className={`min-h-12 rounded-field border border-text-muted/40 px-3 text-xs font-medium text-primary ${focus}`}
                      >
                        <FormattedMessage id="builder.board.editFormula" />
                      </button>
                    )}
                    {canEditStructure && variable.mode !== 'FORMULA' && (
                      <button
                        type="button"
                        aria-expanded={pickerOpen}
                        onClick={() => setOpenPickerSlug(pickerOpen ? null : variable.slug)}
                        className={`min-h-12 rounded-field border border-text-muted/40 px-3 text-xs font-medium text-primary ${focus}`}
                      >
                        <FormattedMessage id="builder.binding.connect" />
                      </button>
                    )}
                    {canEditStructure && (
                      <button
                        type="button"
                        aria-label={`${intl.formatMessage({ id: 'builder.board.removeVariable' })}: ${variable.label}`}
                        onClick={() => onRemoveVariable(variable.slug)}
                        className={`min-h-12 rounded-field border border-danger/40 px-3 text-xs font-medium text-danger ${focus}`}
                      >
                        <FormattedMessage id="builder.board.removeVariable" />
                      </button>
                    )}
                  </div>
                </div>

                {variable.mode === 'MANUAL' ? (
                  <input
                    id={inputId}
                    name={variable.slug}
                    type="text"
                    inputMode={variable.type === 'TEXT' ? 'text' : 'decimal'}
                    value={variable.value ?? ''}
                    onChange={(event) => {
                      const raw = event.target.value
                      if (variable.type === 'TEXT') {
                        onChangeValue(variable.slug, raw)
                      } else {
                        const parsed = parsePtBrNumberInput(raw)
                        onChangeValue(variable.slug, parsed !== null ? raw : raw)
                      }
                    }}
                    className={`min-h-12 w-full rounded-field border border-text-muted/50 bg-surface px-3 text-base tabular-nums ${focus}`}
                  />
                ) : (
                  <div className="flex flex-col gap-1">
                    <p className="text-lg font-semibold tabular-nums">
                      {error ? (
                        <span role="status" className="text-sm font-medium text-danger">
                          {formatFormulaError(intl, error)}
                        </span>
                      ) : (
                        formatDisplayValue(cell?.raw, variable.type, currency)
                      )}
                    </p>

                    {isOfficial && snapshot?.sourceName && (
                      <SourceStamp
                        source={snapshot.sourceName}
                        url={snapshot.sourceUrl}
                        updatedAt={snapshot.updatedAt}
                        stale={snapshot.stale}
                      />
                    )}

                    {isConnected && savedDate && (!isOfficial || !online) && (
                      <p className="text-xs text-text-muted">
                        <FormattedMessage
                          id="builder.binding.savedSnapshot"
                          values={{ date: savedDate }}
                        />
                      </p>
                    )}

                    {isConnected && snapshot?.unavailable && (
                      <p role="status" className="text-xs text-text-muted">
                        <FormattedMessage id="builder.binding.unavailableNotice" />
                      </p>
                    )}
                  </div>
                )}

                {variable.mode === 'MANUAL' && error && (
                  <p role="status" aria-live="polite" className="text-xs font-medium text-danger">
                    {formatFormulaError(intl, error)}
                  </p>
                )}

                {canEditStructure && pickerOpen && (
                  <ConnectedVariablePicker
                    ws={ws}
                    variableSlug={variable.slug}
                    currentBinding={variable.binding}
                    onSelectSource={(source, item) =>
                      onConnectVariable(variable.slug, source, item)
                    }
                    onChangeFallback={(val) => onChangeFallback(variable.slug, val)}
                    onDisconnect={() => {
                      onDisconnectVariable(variable.slug)
                      setOpenPickerSlug(null)
                    }}
                  />
                )}
              </div>
            )
          })}
        </div>
      )}
    </section>
  )
}
