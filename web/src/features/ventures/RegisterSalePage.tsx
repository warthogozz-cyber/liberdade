import { useId, useState, type FormEvent } from 'react'
import { useIntl } from 'react-intl'
import { Link, useNavigate, useParams } from 'react-router'
import { v7 } from 'uuid'
import {
  ApiError,
  useAccounts,
  useCategories,
  useCurrentWorkspace,
  useFormatMoney,
  useMe,
  type AccountView,
  type CategoryView,
  type MeWorkspace,
  type PaymentMethod,
} from '@/shared/api'
import { useVenture, type VentureView } from '@/shared/api/ventures'
import { localDate, registerMessages } from '@/shared/i18n'
import { centsToApi, parseCents, parseTypedAmount, typedAmount } from '@/shared/money'
import { enqueueTransaction } from '@/shared/offline'
import { useDocumentTitle, useToast } from '@/shared/ui'
import { venturesMessages } from './messages.pt-BR'
import { readLastSale, resolveSaleDefaults, writeLastSale } from './saleDefaults'

registerMessages(venturesMessages)

const MAX_QUANTITY = 100_000

const focus = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'
const field = `min-h-12 w-full rounded-field border border-primary bg-surface px-3 ${focus}`
const button = `min-h-12 rounded-field px-4 font-medium disabled:opacity-50 ${focus}`
const outline = `flex ${button} items-center justify-center border border-primary text-primary`

const PAYMENT_METHODS: readonly PaymentMethod[] = [
  'PIX',
  'CREDIT_CARD',
  'DEBIT_CARD',
  'BOLETO',
  'BANK_TRANSFER',
  'CASH',
]

function parseSaleQuantity(raw: string): number | undefined {
  const clean = raw.trim()
  if (!/^\d{1,6}$/.test(clean)) return undefined
  const value = Number(clean)
  return value >= 1 && value <= MAX_QUANTITY ? value : undefined
}

/**
 * Offline-ready screen to record a product sale as a normal INCOME transaction queued via the
 * outbox (Idempotency-Key + UUIDv7). Available for OWNER/ADULT in any status except CLOSED.
 */
export function RegisterSalePage() {
  const intl = useIntl()
  const { id = '' } = useParams()
  const workspace = useCurrentWorkspace()
  const userId = useMe().data?.user.id ?? ''
  const venture = useVenture(workspace?.id ?? '', id)
  const accounts = useAccounts(workspace?.id ?? '')
  const categories = useCategories(workspace?.id ?? '', 'INCOME')

  useDocumentTitle(intl.formatMessage({ id: 'ventures.sale.title' }))

  if (venture.error instanceof ApiError && venture.error.status === 404) {
    return (
      <main className="mx-auto flex max-w-lg flex-col gap-4 p-6">
        <p>{intl.formatMessage({ id: 'ventures.page.gone' })}</p>
        <Link to="/mais/projetos" className={`${outline} self-start`}>
          {intl.formatMessage({ id: 'ventures.page.back' })}
        </Link>
      </main>
    )
  }

  if (!workspace || !venture.data || !accounts.data || !categories.data) {
    return (
      <main className="mx-auto flex max-w-lg flex-col gap-4 p-6">
        {venture.isError || accounts.isError || categories.isError ? (
          <>
            <p>{intl.formatMessage({ id: 'common.error' })}</p>
            <button
              type="button"
              onClick={() => {
                void venture.refetch()
                void accounts.refetch()
                void categories.refetch()
              }}
              className={`${outline} self-start`}
            >
              {intl.formatMessage({ id: 'common.retry' })}
            </button>
          </>
        ) : (
          <div aria-busy="true" className="h-40 rounded-card bg-surface" />
        )}
      </main>
    )
  }

  const data = venture.data
  const canWrite = workspace.role === 'OWNER' || workspace.role === 'ADULT'

  if (!canWrite) {
    return (
      <main className="mx-auto flex max-w-lg flex-col gap-4 p-6">
        <h1 className="text-2xl font-semibold">
          {intl.formatMessage({ id: 'ventures.sale.title' })}
        </h1>
        <p>{intl.formatMessage({ id: 'ventures.sale.readOnly' })}</p>
        <Link to={`/mais/projetos/${data.id}`} className={`${outline} self-start`}>
          {intl.formatMessage({ id: 'ventures.sale.back' })}
        </Link>
      </main>
    )
  }

  if (data.status === 'CLOSED') {
    return (
      <main className="mx-auto flex max-w-lg flex-col gap-4 p-6">
        <h1 className="text-2xl font-semibold">
          {intl.formatMessage({ id: 'ventures.sale.title' })}
        </h1>
        <p>{intl.formatMessage({ id: 'ventures.sale.closed' })}</p>
        <Link to={`/mais/projetos/${data.id}`} className={`${outline} self-start`}>
          {intl.formatMessage({ id: 'ventures.sale.back' })}
        </Link>
      </main>
    )
  }

  if (data.products.length === 0) {
    return (
      <main className="mx-auto flex max-w-lg flex-col gap-4 p-6">
        <h1 className="text-2xl font-semibold">
          {intl.formatMessage({ id: 'ventures.sale.title' })}
        </h1>
        <p>{intl.formatMessage({ id: 'ventures.sale.emptyProducts' })}</p>
        <div className="flex flex-wrap gap-2">
          <Link to={`/mais/projetos/${data.id}/editar`} className={`${outline}`}>
            {intl.formatMessage({ id: 'ventures.sale.addProducts' })}
          </Link>
          <Link to={`/mais/projetos/${data.id}`} className={`${outline}`}>
            {intl.formatMessage({ id: 'ventures.sale.back' })}
          </Link>
        </div>
      </main>
    )
  }

  return (
    <RegisterSaleForm
      key={data.id}
      workspace={workspace}
      userId={userId}
      venture={data}
      accounts={accounts.data}
      categories={categories.data}
    />
  )
}

interface RegisterSaleFormProps {
  workspace: MeWorkspace
  userId: string
  venture: VentureView
  accounts: readonly AccountView[]
  categories: readonly CategoryView[]
}

function RegisterSaleForm({
  workspace,
  userId,
  venture,
  accounts,
  categories,
}: RegisterSaleFormProps) {
  const intl = useIntl()
  const formatMoney = useFormatMoney()
  const navigate = useNavigate()
  const toast = useToast()
  const uid = useId()
  const idOf = (part: string) => `${uid}-${part}`

  const firstProduct = venture.products[0]!
  const [defaults] = useState(() =>
    resolveSaleDefaults({
      stored: readLastSale(workspace.id, venture.id),
      accounts,
      incomeCategories: categories,
    }),
  )
  const activeAccounts = accounts.filter((account) => account.archivedAt === null)
  const activeCategories = categories.filter((category) => category.archivedAt === null)

  const [productId, setProductId] = useState(firstProduct.id)
  const [quantityText, setQuantityText] = useState('1')
  const [unitPriceText, setUnitPriceText] = useState(() =>
    typedAmount(parseCents(firstProduct.unitPrice.amount)),
  )
  const [occurredOn, setOccurredOn] = useState(() => localDate(new Date(), workspace.timezone))
  const [accountId, setAccountId] = useState(defaults.accountId)
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod | null>(defaults.paymentMethod)
  const [categoryId, setCategoryId] = useState(defaults.categoryId)
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [failure, setFailure] = useState<string>()
  const [saving, setSaving] = useState(false)

  const quantity = parseSaleQuantity(quantityText)
  const unitPriceCents = parseTypedAmount(unitPriceText)
  const totalCents =
    quantity !== undefined && unitPriceCents !== undefined && unitPriceCents > 0n
      ? BigInt(quantity) * unitPriceCents
      : undefined

  function handleProductChange(nextId: string) {
    setProductId(nextId)
    const found = venture.products.find((product) => product.id === nextId)
    if (found) {
      setUnitPriceText(typedAmount(parseCents(found.unitPrice.amount)))
    }
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const nextErrors: Record<string, string> = {}
    if (quantity === undefined) {
      nextErrors.quantity = intl.formatMessage({ id: 'ventures.sale.errorQuantity' })
    }
    if (unitPriceCents === undefined || unitPriceCents <= 0n) {
      nextErrors.unitPrice = intl.formatMessage({ id: 'ventures.sale.errorPrice' })
    }
    if (!accountId) {
      nextErrors.account = intl.formatMessage({ id: 'ventures.sale.errorAccount' })
    }
    if (!categoryId) {
      nextErrors.category = intl.formatMessage({ id: 'ventures.sale.errorCategory' })
    }
    setErrors(nextErrors)
    setFailure(undefined)
    if (Object.keys(nextErrors).length > 0 || totalCents === undefined || quantity === undefined) {
      return
    }

    setSaving(true)
    try {
      await enqueueTransaction({
        userId,
        workspaceId: workspace.id,
        payload: {
          id: v7(),
          kind: 'INCOME',
          amount: { amount: centsToApi(totalCents), currency: venture.currency },
          occurredOn,
          accountId,
          categoryId,
          paymentMethod,
          ventureId: venture.id,
          ventureProductId: productId,
          quantity,
        },
      })
      writeLastSale(workspace.id, venture.id, { accountId, paymentMethod, categoryId })
      toast.show({ message: intl.formatMessage({ id: 'ventures.sale.saved' }) })
      await navigate(`/mais/projetos/${venture.id}`)
    } catch {
      setFailure(intl.formatMessage({ id: 'ventures.sale.errorFailed' }))
    } finally {
      setSaving(false)
    }
  }

  return (
    <main className="mx-auto flex max-w-lg flex-col gap-4 p-6">
      <header className="flex flex-col gap-1">
        <Link to={`/mais/projetos/${venture.id}`} className="self-start text-primary">
          {venture.name}
        </Link>
        <h1 className="text-2xl font-semibold">
          {intl.formatMessage({ id: 'ventures.sale.title' })}
        </h1>
      </header>

      <form
        onSubmit={(event) => void handleSubmit(event)}
        noValidate
        className="flex flex-col gap-4"
      >
        <div className="flex flex-col gap-1">
          <label htmlFor={idOf('product')} className="font-medium">
            {intl.formatMessage({ id: 'ventures.sale.product' })}
          </label>
          <select
            id={idOf('product')}
            value={productId}
            onChange={(event) => handleProductChange(event.target.value)}
            className={field}
          >
            {venture.products.map((product) => (
              <option key={product.id} value={product.id}>
                {product.name}
              </option>
            ))}
          </select>
        </div>

        <div className="flex flex-col gap-1">
          <label htmlFor={idOf('quantity')} className="font-medium">
            {intl.formatMessage({ id: 'ventures.sale.quantity' })}
          </label>
          <input
            id={idOf('quantity')}
            type="text"
            inputMode="numeric"
            value={quantityText}
            onChange={(event) => setQuantityText(event.target.value)}
            aria-invalid={errors.quantity ? 'true' : undefined}
            aria-describedby={errors.quantity ? idOf('quantity-error') : undefined}
            className={`${field} tabular-nums`}
          />
          {errors.quantity && (
            <p id={idOf('quantity-error')} role="alert" className="text-sm text-negative">
              {errors.quantity}
            </p>
          )}
        </div>

        <div className="flex flex-col gap-1">
          <label htmlFor={idOf('unitPrice')} className="font-medium">
            {intl.formatMessage({ id: 'ventures.sale.unitPrice' })}
          </label>
          <input
            id={idOf('unitPrice')}
            type="text"
            inputMode="decimal"
            value={unitPriceText}
            onChange={(event) => setUnitPriceText(event.target.value)}
            aria-invalid={errors.unitPrice ? 'true' : undefined}
            aria-describedby={errors.unitPrice ? idOf('unitPrice-error') : undefined}
            className={`${field} tabular-nums`}
          />
          {errors.unitPrice && (
            <p id={idOf('unitPrice-error')} role="alert" className="text-sm text-negative">
              {errors.unitPrice}
            </p>
          )}
        </div>

        <div className="flex items-center justify-between rounded-card bg-surface px-4 py-3">
          <span className="font-medium">{intl.formatMessage({ id: 'ventures.sale.total' })}</span>
          <output aria-live="polite" className="text-lg font-semibold tabular-nums">
            {totalCents !== undefined ? formatMoney(totalCents) : '—'}
          </output>
        </div>

        <div className="flex flex-col gap-1">
          <label htmlFor={idOf('date')} className="font-medium">
            {intl.formatMessage({ id: 'ventures.sale.date' })}
          </label>
          <input
            id={idOf('date')}
            type="date"
            value={occurredOn}
            onChange={(event) => setOccurredOn(event.target.value)}
            className={field}
          />
        </div>

        <div className="flex flex-col gap-1">
          <label htmlFor={idOf('account')} className="font-medium">
            {intl.formatMessage({ id: 'ventures.sale.account' })}
          </label>
          <select
            id={idOf('account')}
            value={accountId}
            onChange={(event) => setAccountId(event.target.value)}
            aria-invalid={errors.account ? 'true' : undefined}
            aria-describedby={errors.account ? idOf('account-error') : undefined}
            className={field}
          >
            {activeAccounts.map((account) => (
              <option key={account.id} value={account.id}>
                {account.name}
              </option>
            ))}
          </select>
          {errors.account && (
            <p id={idOf('account-error')} role="alert" className="text-sm text-negative">
              {errors.account}
            </p>
          )}
        </div>

        <div className="flex flex-col gap-1">
          <label htmlFor={idOf('paymentMethod')} className="font-medium">
            {intl.formatMessage({ id: 'ventures.sale.paymentMethod' })}
          </label>
          <select
            id={idOf('paymentMethod')}
            value={paymentMethod ?? ''}
            onChange={(event) =>
              setPaymentMethod(
                event.target.value === '' ? null : (event.target.value as PaymentMethod),
              )
            }
            className={field}
          >
            <option value="">{intl.formatMessage({ id: 'ventures.sale.paymentNone' })}</option>
            {PAYMENT_METHODS.map((method) => (
              <option key={method} value={method}>
                {intl.formatMessage({ id: `payment.${method}` })}
              </option>
            ))}
          </select>
        </div>

        <div className="flex flex-col gap-1">
          <label htmlFor={idOf('category')} className="font-medium">
            {intl.formatMessage({ id: 'ventures.sale.category' })}
          </label>
          <select
            id={idOf('category')}
            value={categoryId}
            onChange={(event) => setCategoryId(event.target.value)}
            aria-invalid={errors.category ? 'true' : undefined}
            aria-describedby={errors.category ? idOf('category-error') : undefined}
            className={field}
          >
            {activeCategories.map((category) => (
              <option key={category.id} value={category.id}>
                {category.name}
              </option>
            ))}
          </select>
          {errors.category && (
            <p id={idOf('category-error')} role="alert" className="text-sm text-negative">
              {errors.category}
            </p>
          )}
        </div>

        {failure && (
          <p role="alert" className="text-sm text-negative">
            {failure}
          </p>
        )}

        <button type="submit" disabled={saving} className={`${button} bg-primary text-on-primary`}>
          {intl.formatMessage({ id: 'ventures.sale.save' })}
        </button>
      </form>
    </main>
  )
}
