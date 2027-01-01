import { useQuery } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { useIntl } from 'react-intl'
import { getFamilyProducts, marketsKeys } from '@/shared/api/markets'
import { registerMessages } from '@/shared/i18n'
import { formatMoney, parseCents } from '@/shared/money'
import { useOnline } from '@/shared/offline'
import { venturesMessages } from './messages.pt-BR'
import { formatFeiraPrice, fromFeira, type FeiraMapping } from './supplyUnits'

registerMessages(venturesMessages)

export const FEIRA_HINT_DELAY_MS = 400
const MIN_QUERY_LENGTH = 3

const focus = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'
const clearOfPanel = { scrollMarginBottom: '50vh' } as const

interface FeiraHintProps {
  workspaceId: string
  currency: string
  name: string
  onUse: (mapped: FeiraMapping) => void
}

function formatObservedDate(isoDate: string): string {
  const parts = isoDate.split('-')
  if (parts.length !== 3) return isoDate
  return `${parts[2]}/${parts[1]}/${parts[0]}`
}

/**
 * Quiet price suggestion from the family's Feira module (§5.6). If the module is disabled, the
 * plan refuses it (403), or nothing matches, it renders nothing with no error shown.
 */
export function FeiraHint({ workspaceId, currency, name, onUse }: FeiraHintProps) {
  const intl = useIntl()
  const online = useOnline()
  const trimmed = name.trim()
  const [settled, setSettled] = useState(trimmed)

  useEffect(() => {
    if (trimmed === settled) return
    const timer = setTimeout(() => setSettled(trimmed), FEIRA_HINT_DELAY_MS)
    return () => clearTimeout(timer)
  }, [trimmed, settled])

  const enabled = online && workspaceId !== '' && settled.length >= MIN_QUERY_LENGTH
  const query = useQuery({
    queryKey: marketsKeys.products(workspaceId, settled),
    queryFn: () => getFamilyProducts(workspaceId, settled),
    enabled,
    retry: false,
    meta: { persist: false },
  })

  if (!enabled || query.isError || !query.data) return null
  const match = query.data.find((product) => product.lastPrice !== null)
  if (!match || !match.lastPrice) return null

  const { lastPrice } = match
  const priceText = formatMoney(
    parseCents(formatFeiraPrice(lastPrice.unitPrice).replace(',', '.')),
    currency,
    intl.locale,
  )
  const market = lastPrice.marketName?.trim() || ''
  const date = lastPrice.observedOn ? formatObservedDate(lastPrice.observedOn) : ''

  const text =
    market && date
      ? intl.formatMessage({ id: 'ventures.feira.priceAtOn' }, { price: priceText, market, date })
      : market
        ? intl.formatMessage({ id: 'ventures.feira.priceAt' }, { price: priceText, market })
        : date
          ? intl.formatMessage({ id: 'ventures.feira.priceOn' }, { price: priceText, date })
          : intl.formatMessage({ id: 'ventures.feira.price' }, { price: priceText })

  return (
    <div className="flex flex-wrap items-center gap-2 text-sm text-text-muted">
      <span>{text}</span>
      <button
        type="button"
        onClick={() => onUse(fromFeira(lastPrice))}
        className={`min-h-10 rounded-field border border-primary px-3 font-medium text-primary ${focus}`}
        style={clearOfPanel}
      >
        {intl.formatMessage({ id: 'ventures.feira.use' })}
      </button>
    </div>
  )
}
