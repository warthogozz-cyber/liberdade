import { useId } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'
import { formatDisplayValue, parsePtBrNumberInput } from './engine/format'
import type { EvaluatedCell, VariableDef } from './engine/types'
import { formatFormulaError } from './formatFormulaError'

interface VariablesSectionProps {
  variables: VariableDef[]
  evaluated: Record<string, EvaluatedCell>
  currency: string
  canEditStructure: boolean
  onChangeValue: (slug: string, nextValue: string) => void
  onEditFormula: (variable: VariableDef) => void
  onAddVariable: () => void
  onRemoveVariable: (slug: string) => void
}

const focus = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'

export function VariablesSection({
  variables,
  evaluated,
  currency,
  canEditStructure,
  onChangeValue,
  onEditFormula,
  onAddVariable,
  onRemoveVariable,
}: VariablesSectionProps) {
  const intl = useIntl()
  const headingId = useId()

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
                  <div className="flex gap-2">
                    {canEditStructure && variable.mode === 'FORMULA' && (
                      <button
                        type="button"
                        onClick={() => onEditFormula(variable)}
                        className={`min-h-12 rounded-field border border-text-muted/40 px-3 text-xs font-medium text-primary ${focus}`}
                      >
                        <FormattedMessage id="builder.board.editFormula" />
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
                  <p className="text-lg font-semibold tabular-nums">
                    {error ? (
                      <span role="status" className="text-sm font-medium text-danger">
                        {formatFormulaError(intl, error)}
                      </span>
                    ) : (
                      formatDisplayValue(cell?.raw, variable.type, currency)
                    )}
                  </p>
                )}

                {variable.mode === 'MANUAL' && error && (
                  <p role="status" aria-live="polite" className="text-xs font-medium text-danger">
                    {formatFormulaError(intl, error)}
                  </p>
                )}
              </div>
            )
          })}
        </div>
      )}
    </section>
  )
}
