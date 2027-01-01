import { useMemo, useState, type FormEvent } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'
import { useCurrentWorkspace } from '@/shared/api'
import {
  useLearnPrefill,
  useRunLearnSimulation,
  type SimulationResponseMap,
} from '@/shared/api/learn'
import { registerMessages } from '@/shared/i18n'
import { DEFAULT_CURRENCY } from '@/shared/money'
import { useReducedMotion } from '@/shared/motion'
import { useOnline } from '@/shared/offline'
import { EChart } from '@/shared/ui/EChart'
import { learnMessages } from '../messages.pt-BR'
import { AccessibleTable } from './AccessibleTable'
import { buildReservePlannerOption } from './chartOptions'
import { formatLargeMoney, formatPlainDecimal, parseDecimalInput } from './format'
import { PrefillBadge, type PrefillSource } from './PrefillBadge'
import {
  readChartTextColor,
  simButton,
  simCard,
  simInput,
  simulatorErrorDetail,
  toPtBrInput,
} from './simUi'

registerMessages(learnMessages)

type ReserveResult = SimulationResponseMap['reserve-planner']

/**
 * Interactive emergency reserve planner. Strictly respects `prefill.reserve === null` (YOUTH
 * never sees adult reserve or essential cost values prefilled).
 */
export function ReservePlannerForm() {
  const intl = useIntl()
  const online = useOnline()
  const animate = !useReducedMotion()
  const workspace = useCurrentWorkspace()
  const wsId = workspace?.id ?? ''
  const currency = workspace?.currency ?? DEFAULT_CURRENCY

  const prefillQuery = useLearnPrefill(wsId)
  const simulation = useRunLearnSimulation(wsId, 'reserve-planner')

  const [costOverride, setCostOverride] = useState<string | null>(null)
  const [targetOverride, setTargetOverride] = useState<string | null>(null)
  const [reserveOverride, setReserveOverride] = useState<string | null>(null)
  const [monthlyDeposit, setMonthlyDeposit] = useState('500,00')
  const [annualRealReturnPercent, setAnnualRealReturnPercent] = useState('')
  const [formError, setFormError] = useState<string | null>(null)
  const [offlineNotice, setOfflineNotice] = useState(false)
  const [result, setResult] = useState<ReserveResult | null>(null)

  const reserve = prefillQuery.data?.reserve ?? null
  const prefillCost = reserve?.monthlyEssentialCost ?? null
  const prefillReserve = reserve ? (reserve.currentReserve as string | null) : null

  const monthlyEssentialCost =
    costOverride ?? (prefillCost !== null ? toPtBrInput(prefillCost) : '')
  const costSource: PrefillSource =
    costOverride !== null
      ? costOverride.trim() === ''
        ? { kind: 'none' }
        : { kind: 'user' }
      : prefillCost !== null
        ? { kind: 'planning' }
        : { kind: 'none' }

  const targetMonths = targetOverride ?? (reserve ? String(reserve.targetMonths) : '6')
  const targetSource: PrefillSource =
    targetOverride !== null
      ? targetOverride.trim() === ''
        ? { kind: 'none' }
        : { kind: 'user' }
      : reserve
        ? { kind: 'planning' }
        : { kind: 'none' }

  const currentReserve =
    reserveOverride ?? (prefillReserve !== null ? toPtBrInput(prefillReserve) : '')
  const reserveSource: PrefillSource =
    reserveOverride !== null
      ? reserveOverride.trim() === ''
        ? { kind: 'none' }
        : { kind: 'user' }
      : prefillReserve !== null
        ? { kind: 'planning' }
        : { kind: 'none' }

  function handleCostChange(value: string) {
    setCostOverride(value)
  }

  function handleTargetChange(value: string) {
    setTargetOverride(value)
  }

  function handleReserveChange(value: string) {
    setReserveOverride(value)
  }

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    setFormError(null)

    if (!online) {
      setOfflineNotice(true)
      return
    }
    setOfflineNotice(false)

    const costParsed = parseDecimalInput(monthlyEssentialCost)
    const targetParsed = Number.parseInt(targetMonths.trim(), 10)
    const reserveTrimmed = currentReserve.trim()
    const reserveParsed = reserveTrimmed === '' ? '0.00' : parseDecimalInput(reserveTrimmed)
    const depositTrimmed = monthlyDeposit.trim()
    const depositParsed = depositTrimmed === '' ? '0.00' : parseDecimalInput(depositTrimmed)
    const realTrimmed = annualRealReturnPercent.trim()
    const realParsed = realTrimmed === '' ? null : parseDecimalInput(realTrimmed, true)

    if (
      costParsed === null ||
      Number(costParsed) <= 0 ||
      !Number.isInteger(targetParsed) ||
      targetParsed < 1 ||
      targetParsed > 24 ||
      reserveParsed === null ||
      depositParsed === null ||
      (realTrimmed !== '' && realParsed === null)
    ) {
      setFormError(intl.formatMessage({ id: 'learn.sim.invalid' }))
      return
    }

    try {
      const response = await simulation.mutateAsync({
        monthlyEssentialCost: costParsed,
        targetMonths: targetParsed,
        currentReserve: reserveParsed,
        monthlyDeposit: depositParsed,
        annualRealReturnPercent: realParsed,
      })
      setResult(response)
    } catch (error) {
      setFormError(simulatorErrorDetail(error, intl.formatMessage({ id: 'learn.sim.error' })))
    }
  }

  const textColor = readChartTextColor()
  const chartOption = useMemo(
    () =>
      result
        ? buildReservePlannerOption(result.series, result.targetAmount, textColor, animate)
        : null,
    [result, textColor, animate],
  )

  const hasRealReturn = useMemo(
    () =>
      result !== null &&
      result.series.some((row) => (row.balanceWithRealReturn as string | null) !== null),
    [result],
  )

  const tableHeaders = useMemo(() => {
    const base = [
      intl.formatMessage({ id: 'learn.sim.reserve.colMonth' }),
      intl.formatMessage({ id: 'learn.sim.reserve.colWithoutReturn' }),
    ]
    if (hasRealReturn) {
      base.push(intl.formatMessage({ id: 'learn.sim.reserve.colWithRealReturn' }))
    }
    return base
  }, [hasRealReturn, intl])

  const tableRows = useMemo(() => {
    if (!result) return []
    return result.series.map((row) => {
      const cells = [
        String(row.month),
        formatLargeMoney(row.balanceWithoutReturn, currency, intl.locale),
      ]
      if (hasRealReturn) {
        const realBalance = row.balanceWithRealReturn as string | null
        cells.push(
          realBalance !== null ? formatLargeMoney(realBalance, currency, intl.locale) : '—',
        )
      }
      return cells
    })
  }, [currency, hasRealReturn, intl.locale, result])

  const monthsWithout = result ? (result.monthsWithoutReturn as number | null) : null
  const monthsWithReal = result ? (result.monthsWithRealReturn as number | null) : null

  return (
    <div className="flex flex-col gap-6">
      <form
        onSubmit={(event) => void handleSubmit(event)}
        noValidate
        className="flex flex-col gap-4"
      >
        <div className="flex flex-col gap-1">
          <label htmlFor="reserve-cost" className="text-sm font-medium text-text">
            <FormattedMessage id="learn.sim.reserve.monthlyEssentialCost" />
          </label>
          <input
            id="reserve-cost"
            type="text"
            inputMode="decimal"
            value={monthlyEssentialCost}
            onChange={(event) => handleCostChange(event.target.value)}
            className={simInput}
          />
          <PrefillBadge source={costSource} />
        </div>

        <div className="flex flex-col gap-1">
          <label htmlFor="reserve-target-months" className="text-sm font-medium text-text">
            <FormattedMessage id="learn.sim.reserve.targetMonths" />
          </label>
          <input
            id="reserve-target-months"
            type="number"
            min={1}
            max={24}
            step={1}
            inputMode="numeric"
            value={targetMonths}
            onChange={(event) => handleTargetChange(event.target.value)}
            className={simInput}
          />
          <PrefillBadge source={targetSource} />
        </div>

        <div className="flex flex-col gap-1">
          <label htmlFor="reserve-current" className="text-sm font-medium text-text">
            <FormattedMessage id="learn.sim.reserve.currentReserve" />
          </label>
          <input
            id="reserve-current"
            type="text"
            inputMode="decimal"
            value={currentReserve}
            onChange={(event) => handleReserveChange(event.target.value)}
            className={simInput}
          />
          <PrefillBadge source={reserveSource} />
        </div>

        <div className="flex flex-col gap-1">
          <label htmlFor="reserve-deposit" className="text-sm font-medium text-text">
            <FormattedMessage id="learn.sim.reserve.monthlyDeposit" />
          </label>
          <input
            id="reserve-deposit"
            type="text"
            inputMode="decimal"
            value={monthlyDeposit}
            onChange={(event) => setMonthlyDeposit(event.target.value)}
            className={simInput}
          />
        </div>

        <div className="flex flex-col gap-1">
          <label htmlFor="reserve-real-return" className="text-sm font-medium text-text">
            <FormattedMessage id="learn.sim.reserve.annualRealReturnPercent" />
          </label>
          <input
            id="reserve-real-return"
            type="text"
            inputMode="decimal"
            value={annualRealReturnPercent}
            onChange={(event) => setAnnualRealReturnPercent(event.target.value)}
            className={simInput}
          />
        </div>

        <p className="text-sm text-text-muted">
          <FormattedMessage id="learn.sim.reserve.note" />
        </p>

        {offlineNotice && (
          <p
            role="status"
            className="rounded-field border border-text-muted/30 bg-surface p-3 text-sm text-text"
          >
            <FormattedMessage id="learn.sim.offline" />
          </p>
        )}

        {formError && (
          <p
            role="alert"
            className="rounded-field border border-text-muted/40 bg-surface p-3 text-sm text-text"
          >
            {formError}
          </p>
        )}

        <button
          type="submit"
          disabled={simulation.isPending || (online && wsId === '')}
          className={simButton}
        >
          <FormattedMessage
            id={simulation.isPending ? 'learn.sim.calculating' : 'learn.sim.submit'}
          />
        </button>
      </form>

      {result && (
        <section aria-live="polite" className="flex flex-col gap-4">
          <h2 className="text-xl font-semibold text-text">
            <FormattedMessage id="learn.sim.resultHeading" />
          </h2>

          {result.alreadyReached && (
            <p
              role="status"
              className="rounded-field border border-primary/40 bg-surface p-3 text-sm font-medium text-text"
            >
              <FormattedMessage id="learn.sim.reserve.alreadyReached" />
            </p>
          )}

          {!result.alreadyReached && result.noDeposit && (
            <p
              role="status"
              className="rounded-field border border-text-muted/30 bg-surface p-3 text-sm text-text"
            >
              <FormattedMessage id="learn.sim.reserve.noDeposit" />
            </p>
          )}

          {!result.alreadyReached && result.exceedsHorizon && (
            <p
              role="status"
              className="rounded-field border border-text-muted/30 bg-surface p-3 text-sm text-text"
            >
              <FormattedMessage id="learn.sim.reserve.exceedsHorizon" />
            </p>
          )}

          {!result.alreadyReached && result.realReturnExceedsHorizon && (
            <p
              role="status"
              className="rounded-field border border-text-muted/30 bg-surface p-3 text-sm text-text"
            >
              <FormattedMessage id="learn.sim.reserve.realExceedsHorizon" />
            </p>
          )}

          <dl className={simCard}>
            <div className="flex flex-wrap items-baseline justify-between gap-2">
              <dt className="text-sm text-text-muted">
                <FormattedMessage id="learn.sim.reserve.targetAmount" />
              </dt>
              <dd className="text-lg font-semibold tabular-nums text-text">
                {formatLargeMoney(result.targetAmount, currency, intl.locale)}
              </dd>
            </div>
            <div className="flex flex-wrap items-baseline justify-between gap-2">
              <dt className="text-sm text-text-muted">
                <FormattedMessage id="learn.sim.reserve.remainingGap" />
              </dt>
              <dd className="font-medium tabular-nums text-text">
                {formatLargeMoney(result.remainingGap, currency, intl.locale)}
              </dd>
            </div>
            <div className="flex flex-wrap items-baseline justify-between gap-2">
              <dt className="text-sm text-text-muted">
                <FormattedMessage id="learn.sim.reserve.monthsCovered" />
              </dt>
              <dd className="font-medium tabular-nums text-text">
                <FormattedMessage
                  id="learn.sim.reserve.monthsCoveredValue"
                  values={{ months: formatPlainDecimal(result.currentMonthsCovered, intl.locale) }}
                />
              </dd>
            </div>
            {monthsWithout !== null && (
              <div className="flex flex-wrap items-baseline justify-between gap-2">
                <dt className="text-sm text-text-muted">
                  <FormattedMessage id="learn.sim.reserve.withoutReturn" />
                </dt>
                <dd className="font-medium tabular-nums text-text">
                  <FormattedMessage
                    id="learn.sim.debt.monthsCount"
                    values={{ months: monthsWithout }}
                  />
                </dd>
              </div>
            )}
            {monthsWithReal !== null && (
              <div className="flex flex-wrap items-baseline justify-between gap-2">
                <dt className="text-sm text-text-muted">
                  <FormattedMessage id="learn.sim.reserve.withRealReturn" />
                </dt>
                <dd className="font-medium tabular-nums text-text">
                  <FormattedMessage
                    id="learn.sim.debt.monthsCount"
                    values={{ months: monthsWithReal }}
                  />
                </dd>
              </div>
            )}
          </dl>

          {chartOption && (
            <div className={simCard}>
              <p className="text-xs text-text-muted">
                <FormattedMessage id="learn.sim.chartLegendHint" />
              </p>
              <EChart option={chartOption} height={240} />
            </div>
          )}

          <AccessibleTable
            caption={intl.formatMessage({ id: 'learn.sim.reserve.tableCaption' })}
            headers={tableHeaders}
            rows={tableRows}
          />
        </section>
      )}
    </div>
  )
}
