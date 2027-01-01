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
import { buildCashVsInstallmentsOption } from './chartOptions'
import { formatLargeMoney, formatPercent, parseDecimalInput } from './format'
import { PrefillBadge, type PrefillSource } from './PrefillBadge'
import {
  readChartTextColor,
  simButton,
  simCard,
  simFocus,
  simInput,
  simulatorErrorDetail,
  toPtBrInput,
} from './simUi'

registerMessages(learnMessages)

type CashResult = SimulationResponseMap['cash-vs-installments']

function comparisonMessageId(comparison: string): keyof typeof learnMessages {
  if (comparison === 'CASH_LOWER_PV') return 'learn.sim.cash.result.cashLower'
  if (comparison === 'INSTALLMENTS_LOWER_PV') return 'learn.sim.cash.result.installmentsLower'
  return 'learn.sim.cash.result.tie'
}

/** Interactive form and neutral present-value comparison for cash vs. installments. */
export function CashVsInstallmentsForm() {
  const intl = useIntl()
  const online = useOnline()
  const animate = !useReducedMotion()
  const workspace = useCurrentWorkspace()
  const wsId = workspace?.id ?? ''
  const currency = workspace?.currency ?? DEFAULT_CURRENCY

  const prefillQuery = useLearnPrefill(wsId)
  const simulation = useRunLearnSimulation(wsId, 'cash-vs-installments')

  const [fullPrice, setFullPrice] = useState('1200,00')
  const [cashDiscountPercent, setCashDiscountPercent] = useState('5,00')
  const [installments, setInstallments] = useState('10')
  const [yieldOverride, setYieldOverride] = useState<string | null>(null)
  const [firstInstallmentToday, setFirstInstallmentToday] = useState(false)
  const [formError, setFormError] = useState<string | null>(null)
  const [offlineNotice, setOfflineNotice] = useState(false)
  const [result, setResult] = useState<CashResult | null>(null)

  const prefillCdi = prefillQuery.data?.rates?.cdi ?? null
  const annualYieldPercent = yieldOverride ?? (prefillCdi ? toPtBrInput(prefillCdi.value) : '')
  const yieldSource: PrefillSource =
    yieldOverride !== null
      ? yieldOverride.trim() === ''
        ? { kind: 'none' }
        : { kind: 'user' }
      : prefillCdi
        ? { kind: 'bcb', stamp: prefillCdi }
        : { kind: 'none' }

  function handleYieldChange(value: string) {
    setYieldOverride(value)
  }

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    setFormError(null)

    if (!online) {
      setOfflineNotice(true)
      return
    }
    setOfflineNotice(false)

    const priceParsed = parseDecimalInput(fullPrice)
    const discountParsed = parseDecimalInput(cashDiscountPercent)
    const installmentsParsed = Number.parseInt(installments.trim(), 10)
    const yieldParsed = parseDecimalInput(annualYieldPercent)

    if (
      priceParsed === null ||
      Number(priceParsed) <= 0 ||
      discountParsed === null ||
      !Number.isInteger(installmentsParsed) ||
      installmentsParsed < 2 ||
      installmentsParsed > 48 ||
      yieldParsed === null
    ) {
      setFormError(intl.formatMessage({ id: 'learn.sim.invalid' }))
      return
    }

    try {
      const response = await simulation.mutateAsync({
        fullPrice: priceParsed,
        cashDiscountPercent: discountParsed,
        installments: installmentsParsed,
        annualYieldPercent: yieldParsed,
        firstInstallmentToday,
      })
      setResult(response)
    } catch (error) {
      setFormError(simulatorErrorDetail(error, intl.formatMessage({ id: 'learn.sim.error' })))
    }
  }

  const textColor = readChartTextColor()
  const cashLabel = intl.formatMessage({ id: 'learn.sim.cash.chartCash' })
  const installmentsLabel = intl.formatMessage({ id: 'learn.sim.cash.chartInstallments' })

  const chartOption = useMemo(
    () =>
      result
        ? buildCashVsInstallmentsOption(
            result.cashPrice,
            result.installmentsPresentValue,
            [cashLabel, installmentsLabel],
            textColor,
            animate,
          )
        : null,
    [result, cashLabel, installmentsLabel, textColor, animate],
  )

  const tableHeaders = useMemo(
    () => [
      intl.formatMessage({ id: 'learn.sim.cash.colMonth' }),
      intl.formatMessage({ id: 'learn.sim.cash.colBefore' }),
      intl.formatMessage({ id: 'learn.sim.cash.colInterest' }),
      intl.formatMessage({ id: 'learn.sim.cash.colPayment' }),
      intl.formatMessage({ id: 'learn.sim.cash.colAfter' }),
    ],
    [intl],
  )

  const tableRows = useMemo(() => {
    if (!result) return []
    return result.schedule.map((row) => [
      String(row.month),
      formatLargeMoney(row.balanceBefore, currency, intl.locale),
      formatLargeMoney(row.interestEarned, currency, intl.locale),
      formatLargeMoney(row.payment, currency, intl.locale),
      formatLargeMoney(row.balanceAfter, currency, intl.locale),
    ])
  }, [currency, intl.locale, result])

  return (
    <div className="flex flex-col gap-6">
      <form
        onSubmit={(event) => void handleSubmit(event)}
        noValidate
        className="flex flex-col gap-4"
      >
        <div className="flex flex-col gap-1">
          <label htmlFor="cash-full-price" className="text-sm font-medium text-text">
            <FormattedMessage id="learn.sim.cash.fullPrice" />
          </label>
          <input
            id="cash-full-price"
            type="text"
            inputMode="decimal"
            value={fullPrice}
            onChange={(event) => setFullPrice(event.target.value)}
            className={simInput}
          />
        </div>

        <div className="flex flex-col gap-1">
          <label htmlFor="cash-discount" className="text-sm font-medium text-text">
            <FormattedMessage id="learn.sim.cash.cashDiscountPercent" />
          </label>
          <input
            id="cash-discount"
            type="text"
            inputMode="decimal"
            value={cashDiscountPercent}
            onChange={(event) => setCashDiscountPercent(event.target.value)}
            className={simInput}
          />
        </div>

        <div className="flex flex-col gap-1">
          <label htmlFor="cash-installments" className="text-sm font-medium text-text">
            <FormattedMessage id="learn.sim.cash.installments" />
          </label>
          <input
            id="cash-installments"
            type="number"
            min={2}
            max={48}
            step={1}
            inputMode="numeric"
            value={installments}
            onChange={(event) => setInstallments(event.target.value)}
            className={simInput}
          />
        </div>

        <div className="flex flex-col gap-1">
          <label htmlFor="cash-yield" className="text-sm font-medium text-text">
            <FormattedMessage id="learn.sim.cash.annualYieldPercent" />
          </label>
          <input
            id="cash-yield"
            type="text"
            inputMode="decimal"
            value={annualYieldPercent}
            onChange={(event) => handleYieldChange(event.target.value)}
            className={simInput}
          />
          <PrefillBadge source={yieldSource} />
        </div>

        <label
          htmlFor="cash-first-today"
          className={`flex min-h-12 cursor-pointer items-center gap-3 rounded-field border border-text-muted/30 bg-surface px-3 text-sm text-text ${simFocus}`}
        >
          <input
            id="cash-first-today"
            type="checkbox"
            checked={firstInstallmentToday}
            onChange={(event) => setFirstInstallmentToday(event.target.checked)}
            className="size-5 accent-primary"
          />
          <FormattedMessage id="learn.sim.cash.firstInstallmentToday" />
        </label>

        <p className="text-sm text-text-muted">
          <FormattedMessage id="learn.sim.cash.note" />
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

          <p className="rounded-field border border-primary/40 bg-surface p-3 text-base font-medium text-text">
            <FormattedMessage id={comparisonMessageId(result.comparison)} />
          </p>

          <dl className={simCard}>
            <div className="flex flex-wrap items-baseline justify-between gap-2">
              <dt className="text-sm text-text-muted">
                <FormattedMessage id="learn.sim.cash.cashPrice" />
              </dt>
              <dd className="font-semibold tabular-nums text-text">
                {formatLargeMoney(result.cashPrice, currency, intl.locale)}
              </dd>
            </div>
            <div className="flex flex-wrap items-baseline justify-between gap-2">
              <dt className="text-sm text-text-muted">
                <FormattedMessage id="learn.sim.cash.installmentsPv" />
              </dt>
              <dd className="font-semibold tabular-nums text-text">
                {formatLargeMoney(result.installmentsPresentValue, currency, intl.locale)}
              </dd>
            </div>
            <div className="flex flex-wrap items-baseline justify-between gap-2">
              <dt className="text-sm text-text-muted">
                <FormattedMessage id="learn.sim.cash.installmentAmount" />
              </dt>
              <dd className="font-medium tabular-nums text-text">
                {formatLargeMoney(result.installmentAmount, currency, intl.locale)}
              </dd>
            </div>
            <div className="flex flex-wrap items-baseline justify-between gap-2">
              <dt className="text-sm text-text-muted">
                <FormattedMessage id="learn.sim.cash.pvDifference" />
              </dt>
              <dd className="font-medium tabular-nums text-text">
                {formatLargeMoney(result.pvDifference, currency, intl.locale)}
              </dd>
            </div>
            <div className="flex flex-wrap items-baseline justify-between gap-2">
              <dt className="text-sm text-text-muted">
                <FormattedMessage id="learn.sim.cash.endingBalance" />
              </dt>
              <dd className="font-medium tabular-nums text-text">
                {formatLargeMoney(result.endingBalance, currency, intl.locale)}
              </dd>
            </div>
            <div className="flex flex-wrap items-baseline justify-between gap-2">
              <dt className="text-sm text-text-muted">
                <FormattedMessage id="learn.sim.cash.breakEven" />
              </dt>
              <dd className="font-medium tabular-nums text-text">
                {formatPercent(result.breakEvenDiscountPercent, intl.locale)}
              </dd>
            </div>
          </dl>

          {chartOption && (
            <div className={simCard}>
              <p className="text-xs text-text-muted">
                <FormattedMessage id="learn.sim.chartLegendHint" />
              </p>
              <EChart option={chartOption} height={220} />
            </div>
          )}

          <AccessibleTable
            caption={intl.formatMessage({ id: 'learn.sim.cash.tableCaption' })}
            headers={tableHeaders}
            rows={tableRows}
          />
        </section>
      )}
    </div>
  )
}
