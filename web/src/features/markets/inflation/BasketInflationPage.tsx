import { useQuery } from '@tanstack/react-query'
import { useMemo, useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'
import { Link } from 'react-router'
import { useCurrentWorkspace } from '@/shared/api'
import { getBasketInflation, marketsKeys, type BasketInflation } from '@/shared/api/markets'
import { useFormatMoney } from '@/shared/api/useFormatMoney'
import { PageTip } from '@/shared/help'
import { registerMessages } from '@/shared/i18n'
import { useReducedMotion } from '@/shared/motion'
import { useDocumentTitle } from '@/shared/ui'
import { EChart } from '@/shared/ui/EChart'
import { SourceStamp } from '@/shared/ui/SourceStamp'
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

function buildBarModel(
  data: BasketInflation,
  personalLabel: string,
  ipcaLabel: string,
  reducedMotion: boolean,
) {
  const entries: { label: string; value: number; color: string; marker: string }[] = []
  if (data.personalVariationPercent !== null) {
    entries.push({
      label: personalLabel,
      value: Number(data.personalVariationPercent),
      color: '#1e3a5f',
      marker: '■',
    })
  }
  if (data.ipca12m !== null) {
    entries.push({
      label: ipcaLabel,
      value: Number(data.ipca12m.value),
      color: '#64748b',
      marker: '◆',
    })
  }
  const option = {
    animation: !reducedMotion,
    grid: { left: 130, right: 24, top: 12, bottom: 28 },
    xAxis: { type: 'value' },
    yAxis: { type: 'category', data: entries.map((e) => e.label) },
    series: [
      {
        type: 'bar',
        barMaxWidth: 28,
        data: entries.map((e) => ({ value: e.value, itemStyle: { color: e.color } })),
      },
    ],
  }
  return { entries, option, hasBars: entries.length > 0 }
}

/** Family's 12-month personal basket variation compared calmly against official IPCA 12m. */
export function BasketInflationPage() {
  const intl = useIntl()
  useDocumentTitle(intl.formatMessage({ id: 'markets.inflation.title' }))
  const formatMoney = useFormatMoney()
  const reducedMotion = useReducedMotion()
  const ws = useCurrentWorkspace()?.id
  const [view, setView] = useState<'chart' | 'table'>('chart')

  const query = useQuery({
    queryKey: marketsKeys.inflation(ws ?? ''),
    queryFn: () => getBasketInflation(ws!),
    enabled: ws !== undefined,
  })

  const data = query.data
  const formatDate = (day: string) =>
    intl.formatDate(`${day}T12:00:00Z`, {
      day: '2-digit',
      month: '2-digit',
      year: 'numeric',
      timeZone: FAMILY_ZONE,
    })
  const unitLabel = (unit: 'UN' | 'KG' | 'G' | 'L' | 'ML' | 'CX' | 'PCT' | 'DZ') =>
    intl.formatMessage({ id: `markets.unitShort.${unit}`, defaultMessage: unit })

  const personalLabel = intl.formatMessage({ id: 'markets.inflation.personal' })
  const ipcaLabel = intl.formatMessage({ id: 'markets.inflation.ipca' })

  const chart = useMemo(
    () => (data ? buildBarModel(data, personalLabel, ipcaLabel, reducedMotion) : null),
    [data, personalLabel, ipcaLabel, reducedMotion],
  )

  return (
    <main className="mx-auto flex max-w-lg flex-col gap-4 p-6">
      <Link to="/mais/feira" className={`${outline} self-start`}>
        <FormattedMessage id="markets.inflation.back" />
      </Link>
      <h1 className="text-2xl font-semibold">
        <FormattedMessage id="markets.inflation.title" />
      </h1>
      <PageTip id="basket-inflation" />

      {query.isError ? (
        <div className="flex flex-col items-start gap-2">
          <p>
            <FormattedMessage id="markets.inflation.loadFailed" />
          </p>
          <button type="button" onClick={() => void query.refetch()} className={outline}>
            <FormattedMessage id="common.retry" />
          </button>
        </div>
      ) : data === undefined ? (
        <p role="status">
          <FormattedMessage id="common.loading" />
        </p>
      ) : (
        <>
          <p className="text-sm text-text-muted">
            <FormattedMessage
              id="markets.inflation.period"
              values={{ start: formatDate(data.periodStart), end: formatDate(data.periodEnd) }}
            />
          </p>

          <section className="grid grid-cols-1 gap-3 rounded-card bg-surface p-4 sm:grid-cols-2">
            <div>
              <p className="text-sm text-text-muted">
                <FormattedMessage id="markets.inflation.personal" />
              </p>
              {data.status === 'OK' && data.personalVariationPercent !== null ? (
                <p className="text-2xl font-semibold">
                  {formatSignedPercent(data.personalVariationPercent, intl)}
                </p>
              ) : (
                <p className="text-sm text-text">
                  <FormattedMessage
                    id="markets.inflation.insufficient"
                    values={{ count: data.comparableCount, required: data.requiredCount }}
                  />
                </p>
              )}
            </div>

            <div>
              <p className="text-sm text-text-muted">
                <FormattedMessage id="markets.inflation.ipca" />
              </p>
              {data.ipca12m !== null ? (
                <p className="text-2xl font-semibold">
                  {formatSignedPercent(data.ipca12m.value, intl)}
                </p>
              ) : data.ipcaStatus === 'MODULE_OFF' ? (
                <p className="text-sm text-text">
                  <FormattedMessage id="markets.inflation.moduleOff" />
                </p>
              ) : (
                <p className="text-sm text-text">
                  <FormattedMessage id="markets.inflation.unavailable" />
                </p>
              )}
            </div>
          </section>

          {data.ipca12m !== null && (
            <div className="flex flex-col gap-1">
              <SourceStamp
                source={data.ipca12m.sourceName}
                url={data.ipca12m.sourceUrl}
                updatedAt={data.ipca12m.updatedAt}
                stale={data.ipca12m.stale}
              />
              {data.ipcaStatus === 'STALE' && (
                <p className="text-sm text-text-muted">
                  <FormattedMessage id="markets.inflation.staleNote" />
                </p>
              )}
            </div>
          )}

          {data.excludedShortSpanCount > 0 && (
            <p className="text-sm text-text-muted">
              <FormattedMessage
                id="markets.inflation.excludedShort"
                values={{ count: data.excludedShortSpanCount }}
              />
            </p>
          )}
          {data.incompatibleProductCount > 0 && (
            <p className="text-sm text-text-muted">
              <FormattedMessage
                id="markets.inflation.excludedIncompatible"
                values={{ count: data.incompatibleProductCount }}
              />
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

          {view === 'chart' && chart?.hasBars === true && (
            <section className="flex flex-col gap-3 rounded-card bg-surface p-4">
              <EChart option={chart.option} height={180} />
              <ul className="flex flex-wrap gap-x-4 gap-y-2 text-sm">
                {chart.entries.map((entry) => (
                  <li key={entry.label} className="flex items-center gap-1.5">
                    <span aria-hidden="true" style={{ color: entry.color }}>
                      {entry.marker}
                    </span>
                    <span>
                      {entry.label}: {formatSignedPercent(String(entry.value), intl)}
                    </span>
                  </li>
                ))}
              </ul>
            </section>
          )}

          {view === 'table' && (
            <div className="overflow-x-auto rounded-card bg-surface">
              {data.products.length === 0 ? (
                <p className="p-4 text-sm text-text-muted">
                  <FormattedMessage id="markets.inflation.noProducts" />
                </p>
              ) : (
                <table className="w-full text-left text-sm">
                  <thead>
                    <tr className="border-b border-border">
                      <th className="p-3 font-medium">
                        <FormattedMessage id="markets.inflation.col.product" />
                      </th>
                      <th className="p-3 font-medium">
                        <FormattedMessage id="markets.inflation.col.first" />
                      </th>
                      <th className="p-3 font-medium">
                        <FormattedMessage id="markets.inflation.col.last" />
                      </th>
                      <th className="p-3 font-medium">
                        <FormattedMessage id="markets.inflation.col.span" />
                      </th>
                      <th className="p-3 font-medium">
                        <FormattedMessage id="markets.inflation.col.variation" />
                      </th>
                    </tr>
                  </thead>
                  <tbody>
                    {data.products.map((product) => (
                      <tr
                        key={product.productId}
                        className="border-b border-border last:border-b-0"
                      >
                        <td className="p-3">
                          <Link
                            to={`/mais/feira/produtos/${product.productId}/historico`}
                            className={`font-medium text-primary underline ${focus}`}
                          >
                            {product.productName}
                          </Link>
                        </td>
                        <td className="p-3 whitespace-nowrap">
                          {formatMoney(unitPriceToCents(product.firstPrice))}/
                          {unitLabel(product.canonicalUnit)}
                        </td>
                        <td className="p-3 whitespace-nowrap">
                          {formatMoney(unitPriceToCents(product.lastPrice))}/
                          {unitLabel(product.canonicalUnit)}
                        </td>
                        <td className="p-3 whitespace-nowrap">
                          <FormattedMessage
                            id="markets.inflation.spanDays"
                            values={{ days: product.spanDays }}
                          />
                        </td>
                        <td className="p-3 whitespace-nowrap font-medium">
                          {formatSignedPercent(product.variationPercent, intl)}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
            </div>
          )}

          <p className="rounded-card border border-border p-4 text-sm text-text-muted">
            <FormattedMessage id="markets.inflation.cvmNote" />
          </p>
        </>
      )}
    </main>
  )
}
