import { useId } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'
import { Link } from 'react-router'
import { useBuilderBindingSources, type BindingSourceItem } from '@/shared/api/builder'
import { registerMessages } from '@/shared/i18n'
import type { BindingSource, VariableBinding } from './engine/types'
import { builderMessages } from './messages.pt-BR'

registerMessages(builderMessages)

interface ConnectedVariablePickerProps {
  ws: string
  variableSlug: string
  currentBinding: VariableBinding | null | undefined
  onSelectSource: (source: BindingSource, item: BindingSourceItem | undefined) => void
  onChangeFallback: (fallbackValue: string) => void
  onDisconnect: () => void
}

const focus = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'

export function ConnectedVariablePicker({
  ws,
  variableSlug,
  currentBinding,
  onSelectSource,
  onChangeFallback,
  onDisconnect,
}: ConnectedVariablePickerProps) {
  const intl = useIntl()
  const sourcesQuery = useBuilderBindingSources(ws)
  const sourceSelectId = useId()
  const fallbackInputId = useId()

  const planAllowed = sourcesQuery.data?.planAllowed ?? false
  const sources = sourcesQuery.data?.sources ?? []

  function statusLabel(status: BindingSourceItem['status']): string {
    switch (status) {
      case 'AVAILABLE':
        return intl.formatMessage({ id: 'builder.binding.available' })
      case 'MODULE_OFF':
        return intl.formatMessage({ id: 'builder.binding.moduleOff' })
      case 'PLAN_REQUIRED':
        return intl.formatMessage({ id: 'builder.binding.planRequired' })
      case 'NO_DATA':
        return intl.formatMessage({ id: 'builder.binding.noData' })
    }
  }

  return (
    <div className="flex flex-col gap-3 rounded-field border border-text-muted/30 bg-surface p-3">
      {sourcesQuery.isLoading && (
        <p role="status" className="text-xs text-text-muted">
          <FormattedMessage id="common.loading" />
        </p>
      )}

      {!sourcesQuery.isLoading && !planAllowed && (
        <div role="status" className="flex flex-col gap-1 text-sm">
          <p className="font-medium">
            <FormattedMessage id="builder.binding.planRequired" />
          </p>
          <Link
            to="/mais/plano"
            className={`self-start font-medium text-primary underline ${focus}`}
          >
            <FormattedMessage id="builder.hub.seePlan" />
          </Link>
        </div>
      )}

      <div className="flex flex-col gap-1">
        <label htmlFor={sourceSelectId} className="text-xs font-medium text-text-muted">
          <FormattedMessage id="builder.binding.sourceLabel" />
        </label>
        <select
          id={sourceSelectId}
          name={`${variableSlug}-source`}
          disabled={!planAllowed || sourcesQuery.isLoading}
          value={currentBinding?.source ?? ''}
          onChange={(event) => {
            const selected = event.target.value as BindingSource
            if (!selected) return
            const item = sources.find((s) => s.source === selected)
            onSelectSource(selected, item)
          }}
          className={`min-h-12 w-full rounded-field border border-text-muted/50 bg-surface px-3 text-base disabled:opacity-50 ${focus}`}
        >
          <option value="">—</option>
          {sources.map((item) => {
            const labelId = `builder.binding.source.${item.source}` as const
            const label = intl.formatMessage({ id: labelId })
            return (
              <option key={item.source} value={item.source}>
                {label} ({statusLabel(item.status)})
              </option>
            )
          })}
        </select>
      </div>

      <div className="flex flex-col gap-1">
        <label htmlFor={fallbackInputId} className="text-xs font-medium text-text-muted">
          <FormattedMessage id="builder.binding.fallbackLabel" />
        </label>
        <input
          id={fallbackInputId}
          type="text"
          inputMode="decimal"
          value={currentBinding?.fallbackValue ?? ''}
          onChange={(event) => onChangeFallback(event.target.value)}
          className={`min-h-12 w-full rounded-field border border-text-muted/50 bg-surface px-3 text-base tabular-nums ${focus}`}
        />
      </div>

      <div className="flex">
        <button
          type="button"
          onClick={onDisconnect}
          className={`min-h-12 rounded-field border border-text-muted/40 px-3 text-xs font-medium text-text ${focus}`}
        >
          <FormattedMessage id="builder.binding.disconnect" />
        </button>
      </div>
    </div>
  )
}
