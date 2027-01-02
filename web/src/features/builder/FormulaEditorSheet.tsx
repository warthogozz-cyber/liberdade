import { useId, useMemo, useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'
import { Sheet } from '@/shared/ui/Sheet'
import { evaluateBoard } from './engine/evaluator'
import { formatDisplayValue } from './engine/format'
import type { BoardDefinition, ValueType } from './engine/types'
import { formatFormulaError } from './formatFormulaError'

const PT_BR_FUNCTIONS = [
  'SOMA',
  'MEDIA',
  'MIN',
  'MAX',
  'CONTAR',
  'SE',
  'ARRED',
  'ABS',
  'SEERRO',
] as const

interface FormulaEditorSheetProps {
  open: boolean
  initialFormula: string
  targetLabel: string
  targetFormat: ValueType
  definition: BoardDefinition
  availableNames: string[]
  currency: string
  onApply: (formula: string) => void
  onClose: () => void
}

const focus = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'

export function FormulaEditorSheet({
  open,
  initialFormula,
  targetLabel,
  targetFormat,
  definition,
  availableNames,
  currency,
  onApply,
  onClose,
}: FormulaEditorSheetProps) {
  const intl = useIntl()
  const [formula, setFormula] = useState(initialFormula)
  const inputId = useId()

  const preview = useMemo(() => {
    const previewSlug = '__preview_expr__'
    const testDef: BoardDefinition = {
      ...definition,
      summaries: [
        ...definition.summaries,
        { slug: previewSlug, label: targetLabel, format: targetFormat, formula },
      ],
    }
    return evaluateBoard(testDef).summaries[previewSlug]
  }, [definition, formula, targetFormat, targetLabel])

  function appendToken(token: string) {
    setFormula((prev) => (prev.trim() === '' ? token : `${prev} ${token}`))
  }

  return (
    <Sheet
      open={open}
      onOpenChange={(next) => {
        if (!next) onClose()
      }}
      title={`${intl.formatMessage({ id: 'builder.formula.title' })}: ${targetLabel}`}
    >
      <div className="flex flex-col gap-4">
        <div className="flex flex-col gap-1">
          <label htmlFor={inputId} className="text-sm font-medium">
            <FormattedMessage id="builder.formula.label" />
          </label>
          <textarea
            id={inputId}
            rows={3}
            value={formula}
            onChange={(event) => setFormula(event.target.value)}
            autoCorrect="off"
            autoCapitalize="none"
            spellCheck={false}
            className={`w-full rounded-field border border-text-muted/50 bg-surface p-3 font-mono text-base ${focus}`}
          />
        </div>

        <div
          role="status"
          aria-live="polite"
          className="rounded-field border border-text-muted/30 bg-surface p-3 text-sm"
        >
          <span className="font-medium text-text-muted">
            <FormattedMessage id="builder.formula.previewLabel" />:{' '}
          </span>
          {preview?.error ? (
            <span className="font-medium text-danger">
              {formatFormulaError(intl, preview.error)}
            </span>
          ) : (
            <span className="font-semibold tabular-nums">
              {formatDisplayValue(preview?.raw, targetFormat, currency)}
            </span>
          )}
        </div>

        {availableNames.length > 0 && (
          <div className="flex flex-col gap-2">
            <p className="text-xs font-semibold text-text-muted">
              <FormattedMessage id="builder.formula.namesHeading" />
            </p>
            <div className="flex flex-wrap gap-2">
              {availableNames.map((name) => (
                <button
                  key={name}
                  type="button"
                  onClick={() => appendToken(name)}
                  className={`min-h-12 rounded-field border border-text-muted/40 px-3 font-mono text-xs ${focus}`}
                >
                  {name}
                </button>
              ))}
            </div>
          </div>
        )}

        <div className="flex flex-col gap-2">
          <p className="text-xs font-semibold text-text-muted">
            <FormattedMessage id="builder.formula.functionsHeading" />
          </p>
          <div className="flex flex-wrap gap-2">
            {PT_BR_FUNCTIONS.map((fn) => (
              <button
                key={fn}
                type="button"
                onClick={() => appendToken(`${fn}(`)}
                className={`min-h-12 rounded-field border border-primary/50 px-3 font-mono text-xs font-medium text-primary ${focus}`}
              >
                {fn}
              </button>
            ))}
          </div>
        </div>

        <div className="flex flex-wrap gap-2 pt-2">
          <button
            type="button"
            onClick={() => {
              onApply(formula)
              onClose()
            }}
            className={`min-h-12 flex-1 rounded-field bg-primary px-4 text-sm font-medium text-on-primary ${focus}`}
          >
            <FormattedMessage id="builder.formula.apply" />
          </button>
          <button
            type="button"
            onClick={onClose}
            className={`min-h-12 rounded-field border border-text-muted/40 px-4 text-sm font-medium ${focus}`}
          >
            <FormattedMessage id="builder.formula.close" />
          </button>
        </div>
      </div>
    </Sheet>
  )
}
