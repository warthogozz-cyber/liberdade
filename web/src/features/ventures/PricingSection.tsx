import { useIntl } from 'react-intl'
import { registerMessages } from '@/shared/i18n'
import { venturesMessages } from './messages.pt-BR'

registerMessages(venturesMessages)

const focus = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'
const clearOfPanel = { scrollMarginBottom: '50vh' } as const
const field = `min-h-12 w-full rounded-field border border-primary bg-surface px-3 ${focus}`

interface PricingSectionProps {
  hourlyRate: string
  cardFeePercent: string
  targetMarginPercent: string
  onChange: (
    patch: Partial<{ hourlyRate: string; cardFeePercent: string; targetMarginPercent: string }>,
  ) => void
  errors: Record<string, string>
  idOf: (...parts: string[]) => string
}

/** Project-level pricing inputs: hourly labour rate, card fee, and target margin (Plan 12.1 §5.3). */
export function PricingSection({
  hourlyRate,
  cardFeePercent,
  targetMarginPercent,
  onChange,
  errors,
  idOf,
}: PricingSectionProps) {
  const intl = useIntl()
  const items = [
    {
      key: 'hourlyRate',
      id: idOf('pricing', 'hourlyRate'),
      label: intl.formatMessage({ id: 'ventures.form.hourlyRate' }),
      value: hourlyRate,
    },
    {
      key: 'cardFeePercent',
      id: idOf('pricing', 'cardFeePercent'),
      label: intl.formatMessage({ id: 'ventures.form.cardFee' }),
      value: cardFeePercent,
    },
    {
      key: 'targetMarginPercent',
      id: idOf('pricing', 'targetMarginPercent'),
      label: intl.formatMessage({ id: 'ventures.form.targetMargin' }),
      value: targetMarginPercent,
    },
  ] as const

  return (
    <section className="flex flex-col gap-3" aria-labelledby={idOf('pricing', 'title')}>
      <h2 id={idOf('pricing', 'title')} className="text-lg font-semibold">
        {intl.formatMessage({ id: 'ventures.form.pricing' })}
      </h2>
      <div className="grid gap-3 sm:grid-cols-3">
        {items.map((item) => {
          const error = errors[item.id]
          return (
            <div key={item.key} className="flex flex-col gap-1">
              <label htmlFor={item.id} className="font-medium">
                {item.label}
              </label>
              <input
                id={item.id}
                value={item.value}
                autoComplete="off"
                inputMode="decimal"
                aria-invalid={error !== undefined}
                aria-describedby={error ? `${item.id}-error` : undefined}
                onChange={(event) => onChange({ [item.key]: event.target.value })}
                className={field}
                style={clearOfPanel}
              />
              {error && (
                <p id={`${item.id}-error`} className="text-sm">
                  {error}
                </p>
              )}
            </div>
          )
        })}
      </div>
    </section>
  )
}
