import { useId, useState, type FormEvent } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'
import { ApiError } from '@/shared/api'
import { registerMessages } from '@/shared/i18n'
import { useToast } from '@/shared/ui'
import { Sheet } from '@/shared/ui/Sheet'
import { marketsMessages } from '../messages.pt-BR'
import { useCreateListTemplate } from './useListTemplates'

registerMessages(marketsMessages)

const focus = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'
const field = 'min-h-12 rounded-field border border-text-muted bg-background px-3 text-base'
const primary = `flex min-h-12 items-center justify-center rounded-field border border-primary bg-primary px-4 font-medium text-on-primary disabled:opacity-60 ${focus}`
const outline = `flex min-h-12 items-center justify-center rounded-field border border-primary px-4 font-medium text-primary ${focus}`

type MarketMessageId = keyof typeof marketsMessages

const SERVER_ERRORS: Record<string, MarketMessageId> = {
  'template.name_invalid': 'markets.templates.error.nameInvalid',
  'template.name_taken': 'markets.templates.error.nameTaken',
  'template.limit_reached': 'markets.templates.error.limitReached',
  'template.too_many_items': 'markets.templates.error.tooManyItems',
  'template.items_invalid': 'markets.templates.error.itemsInvalid',
}

export interface SaveTemplateSheetProps {
  ws: string
  open: boolean
  onClose: () => void
}

/** Saves the active shopping list as a reusable template, asking only for its name. */
export function SaveTemplateSheet({ ws, open, onClose }: SaveTemplateSheetProps) {
  const intl = useIntl()
  const toast = useToast()
  const nameId = useId()
  const create = useCreateListTemplate(ws)
  const [name, setName] = useState('')
  const [errorId, setErrorId] = useState<MarketMessageId | null>(null)

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault()
    const clean = name.trim()
    if (clean.length === 0 || clean.length > 60) {
      setErrorId('markets.templates.error.nameInvalid')
      return
    }
    setErrorId(null)
    create.mutate(
      { name: clean, items: null, fromCurrentList: true },
      {
        onSuccess: () => {
          toast.show({ message: intl.formatMessage({ id: 'markets.templates.saved' }) })
          setName('')
          onClose()
        },
        onError: (err) => {
          setErrorId(
            (err instanceof ApiError ? SERVER_ERRORS[err.code] : undefined) ??
              'markets.templates.error.saveFailed',
          )
        },
      },
    )
  }

  return (
    <Sheet
      open={open}
      onOpenChange={(next) => {
        if (!next) onClose()
      }}
      title={intl.formatMessage({ id: 'markets.templates.saveCurrentTitle' })}
    >
      <form onSubmit={handleSubmit} className="flex flex-col gap-4">
        <div className="flex flex-col gap-1">
          <label htmlFor={nameId} className="font-medium">
            <FormattedMessage id="markets.templates.name" />
          </label>
          <input
            id={nameId}
            type="text"
            value={name}
            maxLength={60}
            onChange={(event) => setName(event.target.value)}
            className={field}
          />
        </div>
        {errorId !== null && (
          <p role="alert" className="text-danger">
            <FormattedMessage id={errorId} />
          </p>
        )}
        <div className="flex gap-2">
          <button type="submit" disabled={create.isPending} className={primary}>
            <FormattedMessage
              id={create.isPending ? 'markets.templates.saving' : 'markets.templates.save'}
            />
          </button>
          <button type="button" onClick={onClose} className={outline}>
            <FormattedMessage id="markets.templates.cancel" />
          </button>
        </div>
      </form>
    </Sheet>
  )
}
