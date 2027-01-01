import { keepPreviousData, useQueries } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { useIntl } from 'react-intl'
import { simulateVenture, venturesKeys, type SimulationRequest } from '@/shared/api/ventures'
import { registerMessages } from '@/shared/i18n'
import { formatMoney, parseCents } from '@/shared/money'
import { useOnline } from '@/shared/offline'
import { venturesMessages } from './messages.pt-BR'
import {
  buildSimulationRequest,
  MAX_PLANNED_UNITS,
  SIMULATION_DELAY_MS,
  type VentureDraft,
} from './useVentureSimulation'

registerMessages(venturesMessages)

const FACTORS = [
  { key: '50', label: '50%', factor: 0.5 },
  { key: '100', label: '100%', factor: 1.0 },
  { key: '150', label: '150%', factor: 1.5 },
] as const

interface SeasonScenariosPanelProps {
  workspaceId: string
  draft: VentureDraft
  currency: string
}

function scaleRequest(base: SimulationRequest, factor: number): SimulationRequest {
  return {
    ...base,
    periodKind: 'SEASON',
    products: base.products.map((product) => {
      const units = product.plannedUnits ?? product.plannedUnitsMonth ?? 0
      const scaled = Math.min(MAX_PLANNED_UNITS, Math.round(units * factor))
      return {
        ...product,
        plannedUnits: scaled,
        plannedUnitsMonth: undefined as unknown as null,
      }
    }),
  }
}

/**
 * Compares 50%, 100% and 150% of the planned season sales using the server simulation endpoint (D8).
 * No financial calculation runs in the browser; only the unit counts are scaled and sent.
 */
export function SeasonScenariosPanel({ workspaceId, draft, currency }: SeasonScenariosPanelProps) {
  const intl = useIntl()
  const online = useOnline()
  const baseRequest = buildSimulationRequest({ ...draft, periodKind: 'SEASON' })
  const baseKey = JSON.stringify(baseRequest)
  const [settled, setSettled] = useState({ key: baseKey, request: baseRequest })

  useEffect(() => {
    if (baseKey === settled.key) return
    const timer = setTimeout(
      () => setSettled({ key: baseKey, request: JSON.parse(baseKey) as SimulationRequest }),
      SIMULATION_DELAY_MS,
    )
    return () => clearTimeout(timer)
  }, [baseKey, settled.key])

  const hasProducts = settled.request.products.some((product) => (product.plannedUnits ?? 0) > 0)
  const enabled = online && workspaceId !== '' && hasProducts

  const queries = useQueries({
    queries: FACTORS.map(({ factor }) => {
      const request = scaleRequest(settled.request, factor)
      return {
        queryKey: venturesKeys.simulation(workspaceId, request),
        queryFn: () => simulateVenture(workspaceId, request),
        enabled,
        placeholderData: keepPreviousData,
        meta: { persist: false },
      }
    }),
  })

  const showLabour =
    parseCents(settled.request.hourlyRate ?? '0.00') > 0n ||
    queries.some(
      (query) =>
        query.data?.profitPayingLabour !== null && query.data?.profitPayingLabour !== undefined,
    )
  const money = (amount: string) => formatMoney(parseCents(amount), currency, intl.locale)
  const hasError = queries.some((query) => query.isError)

  return (
    <section
      aria-label={intl.formatMessage({ id: 'ventures.scenarios.title' })}
      className="flex flex-col gap-2 rounded-card bg-surface p-4 text-sm"
    >
      <h2 className="font-semibold">{intl.formatMessage({ id: 'ventures.scenarios.title' })}</h2>
      <p className="text-text-muted">{intl.formatMessage({ id: 'ventures.scenarios.subtitle' })}</p>
      {!online ? (
        <p className="text-text-muted">
          {intl.formatMessage({ id: 'ventures.scenarios.offline' })}
        </p>
      ) : !hasProducts ? (
        <p className="text-text-muted">{intl.formatMessage({ id: 'ventures.scenarios.empty' })}</p>
      ) : (
        <>
          {hasError && (
            <p className="text-text-muted">
              {intl.formatMessage({ id: 'ventures.scenarios.error' })}
            </p>
          )}
          <div className="overflow-x-auto">
            <table className="w-full border-collapse text-sm">
              <thead>
                <tr className="border-b border-text-muted/30">
                  <th scope="col" className="py-2 pr-2 text-left font-medium">
                    %
                  </th>
                  <th scope="col" className="px-2 py-2 text-right font-medium">
                    {intl.formatMessage({ id: 'ventures.scenarios.units' })}
                  </th>
                  <th scope="col" className="px-2 py-2 text-right font-medium">
                    {intl.formatMessage({ id: 'ventures.scenarios.revenue' })}
                  </th>
                  <th scope="col" className="px-2 py-2 text-right font-medium">
                    {intl.formatMessage({ id: 'ventures.scenarios.profit' })}
                  </th>
                  {showLabour && (
                    <th scope="col" className="py-2 pl-2 text-right font-medium">
                      {intl.formatMessage({ id: 'ventures.scenarios.profitLabour' })}
                    </th>
                  )}
                </tr>
              </thead>
              <tbody>
                {FACTORS.map(({ key, label, factor }, index) => {
                  const data = queries[index]?.data
                  const scaledUnits = scaleRequest(settled.request, factor).products.reduce(
                    (sum, product) => sum + (product.plannedUnits ?? 0),
                    0,
                  )
                  return (
                    <tr key={key} className="border-t border-text-muted/20">
                      <th scope="row" className="py-2 pr-2 text-left font-medium">
                        {label}
                      </th>
                      <td className="px-2 py-2 text-right tabular-nums">{scaledUnits}</td>
                      <td className="px-2 py-2 text-right tabular-nums">
                        {data ? money(data.plannedRevenue.amount) : '—'}
                      </td>
                      <td className="px-2 py-2 text-right tabular-nums">
                        {data ? money(data.monthlyProfit.amount) : '—'}
                      </td>
                      {showLabour && (
                        <td className="py-2 pl-2 text-right tabular-nums">
                          {data?.profitPayingLabour ? money(data.profitPayingLabour.amount) : '—'}
                        </td>
                      )}
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
        </>
      )}
    </section>
  )
}
