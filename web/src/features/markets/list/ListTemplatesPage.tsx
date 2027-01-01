import { useId, useState, type FormEvent } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'
import { Link } from 'react-router'
import { ApiError, useCurrentWorkspace } from '@/shared/api'
import type { ListTemplate } from '@/shared/api/markets'
import { PageTip } from '@/shared/help'
import { registerMessages } from '@/shared/i18n'
import { useDocumentTitle } from '@/shared/ui'
import { marketsMessages } from '../messages.pt-BR'
import { ProductPicker } from '../receipt/ProductPicker'
import { parseQuantity, showQuantity } from './quantity'
import {
  useApplyListTemplate,
  useCreateListTemplate,
  useDeleteListTemplate,
  useListTemplates,
  useUpdateListTemplate,
} from './useListTemplates'

registerMessages(marketsMessages)

const focus = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'
const field = 'min-h-12 rounded-field border border-text-muted bg-background px-3 text-base'
const outline = `flex min-h-12 items-center justify-center rounded-field border border-primary px-4 font-medium text-primary ${focus}`
const primary = `flex min-h-12 items-center justify-center rounded-field border border-primary bg-primary px-4 font-medium text-on-primary disabled:opacity-60 ${focus}`

type MarketMessageId = keyof typeof marketsMessages

const SERVER_ERRORS: Record<string, MarketMessageId> = {
  'template.name_invalid': 'markets.templates.error.nameInvalid',
  'template.name_taken': 'markets.templates.error.nameTaken',
  'template.limit_reached': 'markets.templates.error.limitReached',
  'template.too_many_items': 'markets.templates.error.tooManyItems',
  'template.items_invalid': 'markets.templates.error.itemsInvalid',
  'list.full': 'markets.templates.error.listFull',
}

interface DraftItem {
  productId: string
  name: string
  unit: string
  quantity: string
}

/** Manages reusable shopping list templates and applies them idempotently to the active list. */
export function ListTemplatesPage() {
  const intl = useIntl()
  useDocumentTitle(intl.formatMessage({ id: 'markets.templates.title' }))
  const workspace = useCurrentWorkspace()
  const ws = workspace?.id
  const canManage = workspace?.role === 'OWNER' || workspace?.role === 'ADULT'
  const canApply = canManage || workspace?.role === 'YOUTH'

  const templates = useListTemplates(ws)
  const create = useCreateListTemplate(ws ?? '')
  const update = useUpdateListTemplate(ws ?? '')
  const remove = useDeleteListTemplate(ws ?? '')
  const apply = useApplyListTemplate(ws ?? '')

  const [notice, setNotice] = useState<{ kind: 'status' | 'alert'; text: string } | null>(null)
  const [editing, setEditing] = useState<
    { kind: 'new' } | { kind: 'edit'; template: ListTemplate } | null
  >(null)
  const [confirmDeleteId, setConfirmDeleteId] = useState<string | null>(null)

  const handleApply = (templateId: string) => {
    setNotice(null)
    apply.mutate(templateId, {
      onSuccess: (result) => {
        setNotice({
          kind: 'status',
          text: intl.formatMessage(
            { id: 'markets.templates.applied' },
            { added: result.addedCount, skipped: result.skippedCount },
          ),
        })
      },
      onError: (err) => {
        const key =
          (err instanceof ApiError ? SERVER_ERRORS[err.code] : undefined) ??
          'markets.templates.error.applyFailed'
        setNotice({ kind: 'alert', text: intl.formatMessage({ id: key }) })
      },
    })
  }

  const handleDelete = (templateId: string) => {
    setNotice(null)
    remove.mutate(templateId, {
      onSuccess: () => setConfirmDeleteId(null),
      onError: () => {
        setConfirmDeleteId(null)
        setNotice({
          kind: 'alert',
          text: intl.formatMessage({ id: 'markets.templates.error.deleteFailed' }),
        })
      },
    })
  }

  return (
    <main className="mx-auto flex max-w-lg flex-col gap-4 p-6">
      <Link to="/mais/feira/lista" className={`${outline} self-start`}>
        <FormattedMessage id="markets.templates.back" />
      </Link>
      <h1 className="text-2xl font-semibold">
        <FormattedMessage id="markets.templates.title" />
      </h1>
      <PageTip id="list-templates" />

      {notice !== null && (
        <p
          role={notice.kind === 'alert' ? 'alert' : 'status'}
          className={notice.kind === 'alert' ? 'text-danger' : 'text-text'}
        >
          {notice.text}
        </p>
      )}

      {canManage && editing === null && (
        <button
          type="button"
          onClick={() => setEditing({ kind: 'new' })}
          className={`${primary} self-start`}
        >
          <FormattedMessage id="markets.templates.new" />
        </button>
      )}

      {canManage && editing !== null && ws !== undefined && (
        <TemplateEditor
          key={editing.kind === 'new' ? 'new' : editing.template.id}
          ws={ws}
          initial={editing.kind === 'edit' ? editing.template : null}
          saving={create.isPending || update.isPending}
          onCancel={() => setEditing(null)}
          onSubmit={(name, items, onError) => {
            if (editing.kind === 'new') {
              create.mutate(
                { name, items, fromCurrentList: false },
                {
                  onSuccess: () => {
                    setEditing(null)
                    setNotice({
                      kind: 'status',
                      text: intl.formatMessage({ id: 'markets.templates.saved' }),
                    })
                  },
                  onError,
                },
              )
            } else {
              update.mutate(
                { id: editing.template.id, body: { name, items } },
                {
                  onSuccess: () => {
                    setEditing(null)
                    setNotice({
                      kind: 'status',
                      text: intl.formatMessage({ id: 'markets.templates.saved' }),
                    })
                  },
                  onError,
                },
              )
            }
          }}
        />
      )}

      {templates.isError ? (
        <div className="flex flex-col items-start gap-3">
          <p role="alert">
            <FormattedMessage id="markets.templates.loadFailed" />
          </p>
          <button type="button" onClick={() => void templates.refetch()} className={outline}>
            <FormattedMessage id="common.retry" />
          </button>
        </div>
      ) : templates.data === undefined ? (
        <p role="status">
          <FormattedMessage id="common.loading" />
        </p>
      ) : templates.data.length === 0 ? (
        <p className="text-text-muted">
          <FormattedMessage id="markets.templates.empty" />
        </p>
      ) : (
        <ul className="flex flex-col gap-3">
          {templates.data.map((tpl) => (
            <li key={tpl.id} className="flex flex-col gap-3 rounded-card border border-border p-4">
              <div className="flex flex-col gap-1">
                <span className="text-lg font-medium">{tpl.name}</span>
                <span className="text-sm text-text-muted">
                  <FormattedMessage
                    id="markets.templates.itemCount"
                    values={{ count: tpl.items.length }}
                  />
                </span>
              </div>

              <div className="flex flex-wrap gap-2">
                {canApply && (
                  <button
                    type="button"
                    disabled={apply.isPending}
                    onClick={() => handleApply(tpl.id)}
                    className={primary}
                  >
                    <FormattedMessage
                      id={
                        apply.isPending ? 'markets.templates.applying' : 'markets.templates.apply'
                      }
                    />
                  </button>
                )}
                {canManage && (
                  <>
                    <button
                      type="button"
                      onClick={() => setEditing({ kind: 'edit', template: tpl })}
                      className={outline}
                    >
                      <FormattedMessage id="markets.templates.edit" />
                    </button>
                    <button
                      type="button"
                      onClick={() => setConfirmDeleteId(tpl.id)}
                      className={outline}
                    >
                      <FormattedMessage id="markets.templates.delete" />
                    </button>
                  </>
                )}
              </div>

              {canManage && confirmDeleteId === tpl.id && (
                <div
                  role="group"
                  className="flex flex-col gap-2 rounded-card border border-border p-3"
                >
                  <p>
                    <FormattedMessage
                      id="markets.templates.deleteAsk"
                      values={{ name: tpl.name }}
                    />
                  </p>
                  <div className="flex gap-2">
                    <button
                      type="button"
                      disabled={remove.isPending}
                      onClick={() => handleDelete(tpl.id)}
                      className={primary}
                    >
                      <FormattedMessage id="markets.templates.deleteConfirm" />
                    </button>
                    <button
                      type="button"
                      onClick={() => setConfirmDeleteId(null)}
                      className={outline}
                    >
                      <FormattedMessage id="markets.templates.cancel" />
                    </button>
                  </div>
                </div>
              )}
            </li>
          ))}
        </ul>
      )}
    </main>
  )
}

interface TemplateEditorProps {
  ws: string
  initial: ListTemplate | null
  saving: boolean
  onCancel: () => void
  onSubmit: (
    name: string,
    items: Array<{ productId: string; quantity: string }>,
    onError: (err: unknown) => void,
  ) => void
}

function TemplateEditor({ ws, initial, saving, onCancel, onSubmit }: TemplateEditorProps) {
  const intl = useIntl()
  const nameId = useId()
  const [name, setName] = useState(initial?.name ?? '')
  const [items, setItems] = useState<DraftItem[]>(
    () =>
      initial?.items.map((item) => ({
        productId: item.productId,
        name: item.name,
        unit: item.unit,
        quantity: showQuantity(item.quantity),
      })) ?? [],
  )
  const [search, setSearch] = useState('')
  const [errorId, setErrorId] = useState<MarketMessageId | null>(null)

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault()
    const cleanName = name.trim()
    if (cleanName.length === 0 || cleanName.length > 60) {
      setErrorId('markets.templates.error.nameInvalid')
      return
    }
    const parsedItems: Array<{ productId: string; quantity: string }> = []
    for (const item of items) {
      const parsed = parseQuantity(item.quantity)
      if (parsed === null) {
        setErrorId('markets.templates.error.quantityInvalid')
        return
      }
      parsedItems.push({ productId: item.productId, quantity: parsed })
    }
    setErrorId(null)
    onSubmit(cleanName, parsedItems, (err) => {
      setErrorId(
        (err instanceof ApiError ? SERVER_ERRORS[err.code] : undefined) ??
          'markets.templates.error.saveFailed',
      )
    })
  }

  return (
    <form
      onSubmit={handleSubmit}
      className="flex flex-col gap-4 rounded-card border border-border p-4"
    >
      <h2 className="text-lg font-medium">
        <FormattedMessage
          id={initial === null ? 'markets.templates.new' : 'markets.templates.editTitle'}
        />
      </h2>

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

      <div className="flex flex-col gap-2">
        <span className="font-medium">
          <FormattedMessage id="markets.templates.addProduct" />
        </span>
        <ProductPicker
          ws={ws}
          allowNew={false}
          value={null}
          text={search}
          onTextChange={setSearch}
          onChange={(choice) => {
            if (choice === null || choice.kind !== 'existing') return
            if (items.some((each) => each.productId === choice.id)) {
              setErrorId('markets.templates.error.duplicateProduct')
              return
            }
            if (items.length >= 100) {
              setErrorId('markets.templates.error.tooManyItems')
              return
            }
            setErrorId(null)
            setItems((prev) => [
              ...prev,
              {
                productId: choice.id,
                name: choice.name,
                unit: choice.unit ?? 'UN',
                quantity: '1',
              },
            ])
            setSearch('')
          }}
        />
      </div>

      {items.length > 0 && (
        <ul
          aria-label={intl.formatMessage({ id: 'markets.templates.items' })}
          className="flex flex-col gap-2"
        >
          {items.map((item) => (
            <li key={item.productId} className="flex items-center justify-between gap-2">
              <span className="min-w-0 flex-1 truncate">{item.name}</span>
              <input
                type="text"
                inputMode="decimal"
                aria-label={intl.formatMessage(
                  { id: 'markets.templates.quantity' },
                  { name: item.name },
                )}
                value={item.quantity}
                onChange={(event) =>
                  setItems((prev) =>
                    prev.map((each) =>
                      each.productId === item.productId
                        ? { ...each, quantity: event.target.value }
                        : each,
                    ),
                  )
                }
                className={`${field} w-20`}
              />
              <button
                type="button"
                aria-label={intl.formatMessage(
                  { id: 'markets.templates.removeItem' },
                  { name: item.name },
                )}
                onClick={() =>
                  setItems((prev) => prev.filter((each) => each.productId !== item.productId))
                }
                className={outline}
              >
                <FormattedMessage id="markets.list.remove" />
              </button>
            </li>
          ))}
        </ul>
      )}

      {errorId !== null && (
        <p role="alert" className="text-danger">
          <FormattedMessage id={errorId} />
        </p>
      )}

      <div className="flex gap-2">
        <button type="submit" disabled={saving} className={primary}>
          <FormattedMessage id={saving ? 'markets.templates.saving' : 'markets.templates.save'} />
        </button>
        <button type="button" onClick={onCancel} className={outline}>
          <FormattedMessage id="markets.templates.cancel" />
        </button>
      </div>
    </form>
  )
}
