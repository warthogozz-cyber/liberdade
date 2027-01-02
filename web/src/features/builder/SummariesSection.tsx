import { useId } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'
import { formatDisplayValue } from './engine/format'
import type { EvaluatedCell, FormulaError, SummaryDef } from './engine/types'

interface SummariesSectionProps {
  summaries: SummaryDef[]
  evaluated: Record<string, EvaluatedCell>
  currency: string
  canEditStructure: boolean
  onEditFormula: (summary: SummaryDef) => void
}

const focus = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'

export function formatFormulaError(
  intl: ReturnType<typeof useIntl>,
  error: FormulaError,
): string {
  const key = `builder.error.${error.code}` as const
  return intl.formatMessage({ id: key })
}

export function SummariesSection({
  summaries,
  evaluated,
  currency,
  canEditStructure,
  onEditFormula,
}: SummariesSectionProps) {
  const intl = useIntl()
  const headingId = useId()

  return (
    <section aria-labelledby={headingId} className="flex flex-col gap-3">
      <h2 id={headingId} className="text-lg font-semibold">
        <FormattedMessage id="builder.board.summariesHeading" />
      </h2>

      {summaries.length === 0 ? (
        <p className="text-sm text-text-muted">
          <FormattedMessage id="builder.board.emptySummaries" />
        </p>
      ) : (
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
          {summaries.map((summary) => {
            const cell = evaluated[summary.slug]
            const error = cell?.error ?? null
            return (
              <div
                key={summary.slug}
                className="flex flex-col gap-2 rounded-field border border-text-muted/30 bg-surface p-4"
              >
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <p className="text-sm font-medium text-text-muted">{summary.label}</p>
                    <p className="text-xs text-text-muted/80">{summary.slug}</p>
                  </div>
                  {canEditStructure && (
                    <button
                      type="button"
                      onClick={() => onEditFormula(summary)}
                      className={`min-h-12 rounded-field border border-text-muted/40 px-3 text-xs font-medium text-primary ${focus}`}
                    >
                      <FormattedMessage id="builder.board.editFormula" />
                    </button>
                  )}
                </div>
                {error ? (
                  <p role="status" aria-live="polite" className="text-sm font-medium text-danger">
                    {formatFormulaError(intl, error)}
                  </p>
                ) : (
                  <p className="text-2xl font-semibold tabular-nums">
                    {formatDisplayValue(cell?.raw, summary.format, currency)}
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
