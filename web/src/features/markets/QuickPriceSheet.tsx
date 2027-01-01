import { useState, type FormEvent } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'
import { Link } from 'react-router'
import { ApiError, useMe } from '@/shared/api'
import { useMarketHome } from '@/shared/api/markets'
import { registerMessages } from '@/shared/i18n'
import { useToast } from '@/shared/ui'
import { Sheet } from '@/shared/ui/Sheet'
import type { GeoPoint } from './geo'
import { readLocation, readRadiusKm } from './locationStore'
import { marketsMessages } from './messages.pt-BR'
import { ProductPicker, type ProductChoice } from './receipt/ProductPicker'
import { PRODUCT_UNITS, type ProductUnit } from './receipt/productUnits'
import { useMarketSearch } from './useMarkets'
import { useQuickPrice } from './useQuickPrice'

registerMessages(marketsMessages)

const FAMILY_ZONE = 'America/Sao_Paulo'
const focus = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'
const field = 'min-h-12 rounded-field border border-text-muted bg-background px-3 text-base'
const primary = `flex min-h-12 items-center justify-center rounded-field border border-primary bg-primary px-4 font-medium text-on-primary disabled:opacity-60 ${focus}`
const anchor = `font-medium text-primary underline ${focus}`

function todayInSaoPaulo(): string {
  return new Intl.DateTimeFormat('en-CA', {
    timeZone: FAMILY_ZONE,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).format(Date.now())
}

function quantityText(typed: string): string | null | undefined {
  const clean = typed.trim()
  if (clean === '') return undefined
  const match = /^(\d{1,15})(?:[.,](\d{1,4}))?$/.exec(clean)
  if (!match) return null
  const text = match[2] === undefined ? match[1]! : `${match[1]}.${match[2]}`
  return Number(text) > 0 ? text : null
}

function unitPriceText(typed: string): string | null {
  const clean = typed.trim().replace(/\s/g, '')
  const grouped = /^(\d{1,3}(?:\.\d{3})+),(\d{1,4})$/.exec(clean)
  const plain = /^(\d{1,15})(?:[.,](\d{1,4}))?$/.exec(clean)
  const match = grouped ?? plain
  if (!match) return null
  const whole = match[1]!.replace(/\./g, '')
  const fraction = (match[2] ?? '').padEnd(2, '0')
  if (whole.length > 15 || !/[1-9]/.test(whole + fraction)) return null
  return `${whole}.${fraction}`
}

export interface QuickPriceSheetProps {
  ws: string
  open: boolean
  onClose: () => void
  fixedMarket?: { ref: string; name: string | null }
  fixedProduct?: { id: string; name: string; unit: ProductUnit }
  knownMarkets?: ReadonlyArray<{ ref: string; name: string | null }>
}

/** Records a quick shelf or street-market price without an NFC-e receipt. */
export function QuickPriceSheet({
  ws,
  open,
  onClose,
  fixedMarket,
  fixedProduct,
  knownMarkets = [],
}: QuickPriceSheetProps) {
  const intl = useIntl()
  const toast = useToast()
  const userId = useMe().data?.user.id
  const mutation = useQuickPrice(ws)
  const today = todayInSaoPaulo()

  const location = userId !== undefined ? readLocation(userId) : null
  // Never calls navigator.geolocation: only uses already saved non-precise positions.
  const home = useMarketHome(ws, fixedMarket === undefined && location?.mode === 'home')
  const from: GeoPoint | null =
    fixedMarket !== undefined || location === null || location.mode === 'precise'
      ? null
      : location.mode === 'home'
        ? home.data
          ? { lat: Number(home.data.lat), lon: Number(home.data.lon) }
          : null
        : location.point
          ? { lat: Number(location.point.lat), lon: Number(location.point.lon) }
          : null
  const nearby = useMarketSearch(
    fixedMarket === undefined ? ws : undefined,
    from,
    readRadiusKm(location),
  )

  const [marketRef, setMarketRef] = useState(fixedMarket?.ref ?? '')
  const [product, setProduct] = useState<ProductChoice | null>(
    fixedProduct
      ? { kind: 'existing', id: fixedProduct.id, name: fixedProduct.name, unit: fixedProduct.unit }
      : null,
  )
  const [productSearch, setProductSearch] = useState('')
  const [unit, setUnit] = useState<ProductUnit>(fixedProduct?.unit ?? 'UN')
  const [price, setPrice] = useState('')
  const [quantity, setQuantity] = useState('')
  const [observedOn, setObservedOn] = useState(today)
  const [validationError, setValidationError] = useState<string | null>(null)

  const marketsMap = new Map<string, string>()
  const unknown = intl.formatMessage({ id: 'markets.left.unknown' })
  for (const market of knownMarkets) {
    marketsMap.set(market.ref, market.name ?? unknown)
  }
  for (const market of nearby.data?.family ?? []) {
    if (!marketsMap.has(market.ref)) marketsMap.set(market.ref, market.name)
  }
  for (const market of nearby.data?.osm ?? []) {
    const key = market.familyId ?? market.ref
    if (!marketsMap.has(key)) marketsMap.set(key, market.name ?? unknown)
  }
  const marketOptions = [...marketsMap.entries()]

  const handleProductChange = (choice: ProductChoice | null) => {
    setProduct(choice)
    if (choice?.kind === 'existing' && choice.unit !== null) {
      setUnit(choice.unit)
    }
  }

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault()
    setValidationError(null)
    const chosenMarket = fixedMarket?.ref ?? marketRef
    if (chosenMarket === '') {
      setValidationError(intl.formatMessage({ id: 'markets.quickPrice.errorMarket' }))
      return
    }
    if (product === null) {
      setValidationError(intl.formatMessage({ id: 'markets.quickPrice.errorProduct' }))
      return
    }
    const parsedPrice = unitPriceText(price)
    if (parsedPrice === null) {
      setValidationError(intl.formatMessage({ id: 'markets.quickPrice.errorPrice' }))
      return
    }
    const parsedQty = quantityText(quantity)
    if (parsedQty === null) {
      setValidationError(intl.formatMessage({ id: 'markets.quickPrice.errorQuantity' }))
      return
    }
    if (!observedOn || observedOn > today) {
      setValidationError(intl.formatMessage({ id: 'markets.quickPrice.errorDate' }))
      return
    }

    mutation.mutate(
      {
        marketRef: chosenMarket,
        productId: product.kind === 'existing' ? product.id : null,
        newProductName: product.kind === 'new' ? product.name : null,
        unit,
        quantity: parsedQty ?? null,
        unitPrice: parsedPrice,
        observedOn,
      },
      {
        onSuccess: () => {
          toast.show({ message: intl.formatMessage({ id: 'markets.quickPrice.done' }) })
          onClose()
        },
      },
    )
  }

  const serverError = mutation.isError
    ? mutation.error instanceof ApiError && mutation.error.detail
      ? mutation.error.detail
      : intl.formatMessage({ id: 'markets.quickPrice.saveFailed' })
    : null
  const alertMessage = validationError ?? serverError

  return (
    <Sheet
      open={open}
      onOpenChange={(next) => {
        if (!next) onClose()
      }}
      title={<FormattedMessage id="markets.quickPrice.title" />}
    >
      <form className="flex flex-col gap-4" onSubmit={handleSubmit} noValidate>
        {fixedMarket !== undefined ? (
          <p className="text-sm font-medium">{fixedMarket.name ?? unknown}</p>
        ) : (
          <div className="flex flex-col gap-2">
            <label className="flex flex-col gap-1 text-sm font-medium">
              <FormattedMessage id="markets.quickPrice.market" />
              <select
                value={marketRef}
                onChange={(event) => setMarketRef(event.target.value)}
                className={`${field} font-normal ${focus}`}
              >
                <option value="">
                  {intl.formatMessage({ id: 'markets.quickPrice.marketChoose' })}
                </option>
                {marketOptions.map(([ref, name]) => (
                  <option key={ref} value={ref}>
                    {name}
                  </option>
                ))}
              </select>
            </label>
            {marketOptions.length === 0 && (
              <p className="text-sm text-text-muted">
                <FormattedMessage id="markets.quickPrice.noMarkets" />
              </p>
            )}
            <Link to="/mais/feira" className={`${anchor} self-start text-sm`}>
              <FormattedMessage id="markets.quickPrice.goToFeira" />
            </Link>
          </div>
        )}

        {fixedProduct !== undefined ? (
          <p className="text-sm font-medium">{fixedProduct.name}</p>
        ) : (
          <ProductPicker
            ws={ws}
            value={product}
            text={productSearch}
            onTextChange={setProductSearch}
            onChange={handleProductChange}
          />
        )}

        <label className="flex flex-col gap-1 text-sm font-medium">
          <FormattedMessage id="markets.quickPrice.unit" />
          <select
            value={unit}
            onChange={(event) => setUnit(event.target.value as ProductUnit)}
            className={`${field} font-normal ${focus}`}
          >
            {PRODUCT_UNITS.map((each) => (
              <option key={each} value={each}>
                {intl.formatMessage({ id: `markets.receipt.unit.${each}` })}
              </option>
            ))}
          </select>
        </label>

        <label className="flex flex-col gap-1 text-sm font-medium">
          <FormattedMessage id="markets.quickPrice.price" />
          <input
            type="text"
            inputMode="decimal"
            autoComplete="off"
            value={price}
            onChange={(event) => setPrice(event.target.value)}
            className={`${field} font-normal ${focus}`}
          />
        </label>

        <label className="flex flex-col gap-1 text-sm font-medium">
          <FormattedMessage id="markets.quickPrice.quantity" />
          <input
            type="text"
            inputMode="decimal"
            autoComplete="off"
            value={quantity}
            onChange={(event) => setQuantity(event.target.value)}
            className={`${field} font-normal ${focus}`}
          />
        </label>

        <label className="flex flex-col gap-1 text-sm font-medium">
          <FormattedMessage id="markets.quickPrice.date" />
          <input
            type="date"
            max={today}
            value={observedOn}
            onChange={(event) => setObservedOn(event.target.value)}
            className={`${field} font-normal ${focus}`}
          />
        </label>

        {alertMessage !== null && (
          <p role="alert" className="text-danger">
            {alertMessage}
          </p>
        )}

        <button type="submit" disabled={mutation.isPending} className={primary}>
          <FormattedMessage
            id={mutation.isPending ? 'markets.quickPrice.saving' : 'markets.quickPrice.save'}
          />
        </button>
      </form>
    </Sheet>
  )
}
