import { useQuery } from '@tanstack/react-query'
import { useMemo, useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'
import { Link, useParams } from 'react-router'
import { useCurrentWorkspace } from '@/shared/api'
import {
  getProductHistory,
  marketsKeys,
  type ProductHistory,
  type ProductHistoryWindow,
} from '@/shared/api/markets'
import { useFormatMoney } from '@/shared/api/useFormatMoney'
import { PageTip } from '@/shared/help'
import { registerMessages } from '@/shared/i18n'
import { useReducedMotion } from '@/shared/motion'
import { useDocumentTitle } from '@/shared/ui'
import { EChart } from '@/shared/ui/EChart'
import { marketsMessages } from '../messages.pt-BR'
import { formatSignedPercent } from '../percent'
import { unitPriceToCents } from '../price'

registerMessages(marketsMessages)

const FAMILY_ZONE = 'America/Sao_Paulo'
const focus = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'
const outline = `flex min-h-12 items-center rounded-field border border-primary px-4 font-medium text-primary ${focus}`
const toggleBtn = (active: boolean) =>
  `min-h-12 rounded-field border px-4 text-sm font-medium ${focus} ${
    active ? 'border-primary bg-primary text-on-primary' : 'border-text-muted text-text'
  }`

const SERIES_STYLES = [
  { symbol: 'circle', marker: '●', color: '#1e3a5f', lineType: 'solid' },
  { symbol: 'rect', marker: '■', color: '#0f766e', lineType: 'dashed' },
  { symbol: 'triangle', marker: '▲', color: '#7c2d12', lineType: 'dotted' },
  { symbol: 'diamond', marker: '◆', color: '#4c1d95', lineType: 'solid' },
] as const

interface MarketSeries {
  ref: string
  name: string
  marker: string
  symbol: string
  color: string
  lineType: string
  byDate: Map<string, number>
}

function buildChartModel(
  history: ProductHistory,
  unknownMarketLabel: string,
  reducedMotion: boolean,
) {
  const dateSet = new Set<string>()
  const markets = new Map<string, MarketSeries>()

  for (const point of history.points) {
    if (point.normalizedUnitPrice === null) continue
    dateSet.add(point.observedOn)
    let entry = markets.get(point.marketRef)
    if (!entry) {
      const style = SERIES_STYLES[markets.size % SERIES_STYLES.length]!
      entry = {
        ref: point.marketRef,
        name: point.marketName ?? unknownMarketLabel,
        marker: style.marker,
        symbol: style.symbol,
        color: style.color,
        lineType: style.lineType,
        byDate: new Map(),
      }
      markets.set(point.marketRef, entry)
    }
    entry.byDate.set(point.observedOn, Number(point.normalizedUnitPrice))
  }

  const dates = [...dateSet].sort()
  const series = [...markets.values()]
  const option = {
    animation: !reducedMotion,
    grid: { left: 52, right: 16, top: 16, bottom: 28 },
    xAxis: { type: 'category', data: dates },
    yAxis: { type: 'value', scale: true },
    series: series.map((item) => ({
      name: item.name,
      type: 'line',
      symbol: item.symbol,
      symbolSize: 8,
      connectNulls: true,
      lineStyle: { color: item.color, type: item.lineType, width: 2 },
      itemStyle: { color: item.color },
      data: dates.map((date) => item.byDate.get(date) ?? null),
    })),
  }

  return { series, option, hasPoints: dates.length > 0 }
}

/** Chronological price history for one product, with SVG chart + HTML legend and accessible table toggle. */
export function ProductHistoryPage() {
  const intl = useIntl()
  const formatMoney = useFormatMoney()
  const reducedMotion = useReducedMotion()
  const { id = '' } = useParams()
  const ws = useCurrentWorkspace()?.id
  const [windowKey, setWindowKey] = useState<ProductHistoryWindow>('12m')
  const [view, setView] = useState<'chart' | 'table'>('chart')

  const query = useQuery({
    queryKey: marketsKeys.productHistory(ws ?? '', id, windowKey),
    queryFn: () => getProductHistory(ws!, id, windowKey),
    enabled: ws !== undefined && id !== '',
  })

  const data = query.data
  useDocumentTitle(data?.productName ?? intl.formatMessage({ id: 'markets.history.title' }))

  const formatDate = (day: string) =>
    intl.formatDate(`${day}T12:00:00Z`, {
      day: '2-digit',
      month: '2-digit',
      year: 'numeric',
      timeZone: FAMILY_ZONE,
    })

  const unitLabel = (unit: 'UN' | 'KG' | 'G' | 'L' | 'ML' | 'CX' | 'PCT' | 'DZ') =>
    intl.formatMessage({ id: `markets.unitShort.${unit}`, defaultMessage: unit })

  const unknownMarket = intl.formatMessage({ id: 'markets.left.unknown' })
  const chart = useMemo(
    () => (data ? buildChartModel(data, unknownMarket, reducedMotion) : null),
    [data, unknownMarket, reducedMotion],
  )

  return (
    <main className="mx-auto flex max-w-lg flex-col gap-4 p-6">
      <Link to="/mais/feira/produtos" className={`${outline} self-start`}>
        <FormattedMessage id="markets.history.back" />
      </Link>
      <h1 className="text-2xl font-semibold">
        {data?.productName ?? <FormattedMessage id="markets.history.title" />}
      </h1>
      <PageTip id="product-history" />

      <div
        className="flex flex-wrap gap-2"
        role="group"
        aria-label={intl.formatMessage({ id: 'markets.history.title' })}
      >
        {(['90d', '12m'] as const).map((option) => (
          <button
            key={option}
            type="button"
            aria-pressed={windowKey === option}
            onClick={() => setWindowKey(option)}
            className={toggleBtn(windowKey === option)}
          >
            <FormattedMessage id={`markets.history.window.${option}`} />
          </button>
        ))}
      </div>

      {query.isError ? (
        <div className="flex flex-col items-start gap-2">
          <p>
            <FormattedMessage id="markets.history.loadFailed" />
          </p>
          <button type="button" onClick={() => void query.refetch()} className={outline}>
            <FormattedMessage id="common.retry" />
          </button>
        </div>
      ) : data === undefined ? (
        <p role="status">
          <FormattedMessage id="common.loading" />
        </p>
      ) : data.points.length === 0 ? (
        <p className="text-text-muted">
          <FormattedMessage id="markets.history.empty" />
        </p>
      ) : (
        <>
          {data.summary !== null && (
            <dl className="grid grid-cols-2 gap-3 rounded-card bg-surface p-4 text-sm">
              <div>
                <dt className="text-text-muted">
                  <FormattedMessage id="markets.history.summary.first" />
                </dt>
                <dd className="font-medium">
                  {formatMoney(unitPriceToCents(data.summary.firstPrice))}/
                  {unitLabel(data.canonicalUnit)}
                </dd>
              </div>
              <div>
                <dt className="text-text-muted">
                  <FormattedMessage id="markets.history.summary.last" />
                </dt>
                <dd className="font-medium">
                  {formatMoney(unitPriceToCents(data.summary.lastPrice))}/
                  {unitLabel(data.canonicalUnit)}
                </dd>
              </div>
              <div>
                <dt className="text-text-muted">
                  <FormattedMessage id="markets.history.summary.min" />
                </dt>
                <dd className="font-medium">
                  {formatMoney(unitPriceToCents(data.summary.minPrice))}/
                  {unitLabel(data.canonicalUnit)}
                </dd>
              </div>
              <div>
                <dt className="text-text-muted">
                  <FormattedMessage id="markets.history.summary.max" />
                </dt>
                <dd className="font-medium">
                  {formatMoney(unitPriceToCents(data.summary.maxPrice))}/
                  {unitLabel(data.canonicalUnit)}
                </dd>
              </div>
              {data.summary.variationPercent !== null && (
                <div className="col-span-2">
                  <dt className="text-text-muted">
                    <FormattedMessage id="markets.history.summary.variation" />
                  </dt>
                  <dd className="text-lg font-semibold">
                    {formatSignedPercent(data.summary.variationPercent, intl)}
                  </dd>
                </div>
              )}
            </dl>
          )}

          {data.hasIncompatibleUnits && (
            <p className="rounded-card border border-text-muted p-3 text-sm text-text">
              <FormattedMessage id="markets.history.incompatibleUnits" />
            </p>
          )}

          <div className="flex flex-wrap gap-2" role="group">
            <button
              type="button"
              aria-pressed={view === 'chart'}
              onClick={() => setView('chart')}
              className={toggleBtn(view === 'chart')}
            >
              <FormattedMessage id="markets.history.view.chart" />
            </button>
            <button
              type="button"
              aria-pressed={view === 'table'}
              onClick={() => setView('table')}
              className={toggleBtn(view === 'table')}
            >
              <FormattedMessage id="markets.history.view.table" />
            </button>
          </div>

          {view === 'chart' && chart?.hasPoints === true && (
            <section className="flex flex-col gap-3 rounded-card bg-surface p-4">
              <EChart option={chart.option} height={240} />
              <ul
                aria-label={intl.formatMessage({ id: 'markets.history.legend.label' })}
                className="flex flex-wrap gap-x-4 gap-y-2 text-sm"
              >
                {chart.series.map((item) => (
                  <li key={item.ref} className="flex items-center gap-1.5">
                    <span aria-hidden="true" style={{ color: item.color }}>
                      {item.marker}
                    </span>
                    <span>{item.name}</span>
                  </li>
                ))}
              </ul>
            </section>
          )}

          {view === 'table' && (
            <div className="overflow-x-auto rounded-card bg-surface">
              <table className="w-full text-left text-sm">
                <thead>
                  <tr className="border-b border-border">
                    <th className="p-3 font-medium">
                      <FormattedMessage id="markets.history.col.date" />
                    </th>
                    <th className="p-3 font-medium">
                      <FormattedMessage id="markets.history.col.market" />
                    </th>
                    <th className="p-3 font-medium">
                      <FormattedMessage id="markets.history.col.source" />
                    </th>
                    <th className="p-3 font-medium">
                      <FormattedMessage id="markets.history.col.original" />
                    </th>
                    <th className="p-3 font-medium">
                      <FormattedMessage
                        id="markets.history.col.normalized"
                        values={{ unit: unitLabel(data.canonicalUnit) }}
                      />
                    </th>
                  </tr>
                </thead>
                <tbody>
                  {data.points.map((point, index) => (
                    <tr
                      key={`${point.observedOn}-${point.marketRef}-${index}`}
                      className="border-b border-border last:border-b-0"
                    >
                      <td className="p-3 whitespace-nowrap">{formatDate(point.observedOn)}</td>
                      <td className="p-3">{point.marketName ?? unknownMarket}</td>
                      <td className="p-3">
                        <FormattedMessage
                          id={
                            point.source === 'RECEIPT'
                              ? 'markets.history.source.RECEIPT'
                              : 'markets.history.source.QUICK'
                          }
                        />
                      </td>
                      <td className="p-3 whitespace-nowrap">
                        {formatMoney(unitPriceToCents(point.unitPrice))}/{unitLabel(point.unit)}
                      </td>
                      <td className="p-3 whitespace-nowrap">
                        {point.normalizedUnitPrice === null
                          ? '—'
                          : `${formatMoney(unitPriceToCents(point.normalizedUnitPrice))}/${unitLabel(point.normalizedUnit ?? data.canonicalUnit)}`}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </>
      )}
    </main>
  )
}
