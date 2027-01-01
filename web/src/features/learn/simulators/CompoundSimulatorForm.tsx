import { useEffect, useMemo, useRef, useState, type FormEvent } from 'react'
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
import { buildCompoundOption } from './chartOptions'
import { formatLargeMoney, formatPercent, parseDecimalInput } from './format'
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

type CompoundResult = SimulationResponseMap['compound']

/** Interactive form and accessible chart/table result for the compound interest simulator. */
export function CompoundSimulatorForm() {
  const intl = useIntl()
  const online = useOnline()
  const animate = !useReducedMotion()
  const workspace = useCurrentWorkspace()
  const wsId = workspace?.id ?? ''
  const currency = workspace?.currency ?? DEFAULT_CURRENCY

  const prefillQuery = useLearnPrefill(wsId)
  const simulation = useRunLearnSimulation(wsId, 'compound')

  const [initialAmount, setInitialAmount] = useState('1000,00')
  const [monthlyContribution, setMonthlyContribution] = useState('200,00')
  const [annualRatePercent, setAnnualRatePercent] = useState('')
  const [rateSource, setRateSource] = useState<PrefillSource>({ kind: 'none' })
  const [years, setYears] = useState('10')
  const [annualInflationPercent, setAnnualInflationPercent] = useState('')
  const [inflationSource, setInflationSource] = useState<PrefillSource>({ kind: 'none' })
  const [formError, setFormError] = useState<string | null>(null)
  const [offlineNotice, setOfflineNotice] = useState(false)
  const [result, setResult] = useState<CompoundResult | null>(null)

  const rateTouched = useRef(false)
  const inflationTouched = useRef(false)

  useEffect(() => {
    const prefill = prefillQuery.data
    if (!prefill) return

    if (!rateTouched.current) {
      const rateItem = prefill.rates?.selicTarget ?? prefill.rates?.cdi ?? null
      if (rateItem) {
        setAnnualRatePercent(toPtBrInput(rateItem.value))
        setRateSource({ kind: 'bcb', stamp: rateItem })
      }
    }

    if (!inflationTouched.current) {
      const ipca = prefill.rates?.ipca12m ?? null
      if (ipca) {
        setAnnualInflationPercent(toPtBrInput(ipca.value))
        setInflationSource({ kind: 'bcb', stamp: ipca })
      } else if (prefill.personalInflation) {
        setAnnualInflationPercent(toPtBrInput(prefill.personalInflation.percent))
        setInflationSource({
          kind: 'personalInflation',
          windowLabel: prefill.personalInflation.windowLabel,
        })
      }
    }
  }, [prefillQuery.data])

  function handleRateChange(value: string) {
    rateTouched.current = true
    setAnnualRatePercent(value)
    setRateSource(value.trim() === '' ? { kind: 'none' } : { kind: 'user' })
  }

  function handleInflationChange(value: string) {
    inflationTouched.current = true
    setAnnualInflationPercent(value)
    setInflationSource(value.trim() === '' ? { kind: 'none' } : { kind: 'user' })
  }

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    setFormError(null)

    if (!online) {
      setOfflineNotice(true)
      return
    }
    setOfflineNotice(false)

    const initialParsed = parseDecimalInput(initialAmount)
    const monthlyParsed = parseDecimalInput(monthlyContribution)
    const rateParsed = parseDecimalInput(annualRatePercent)
    const yearsParsed = Number.parseInt(years.trim(), 10)
    const inflationTrimmed = annualInflationPercent.trim()
    const inflationParsed =
      inflationTrimmed === '' ? null : parseDecimalInput(inflationTrimmed, true)

    if (
      initialParsed === null ||
      monthlyParsed === null ||
      rateParsed === null ||
      !Number.isInteger(yearsParsed) ||
      yearsParsed < 1 ||
      yearsParsed > 50 ||
      (inflationTrimmed !== '' && inflationParsed === null)
    ) {
      setFormError(intl.formatMessage({ id: 'learn.sim.invalid' }))
      return
    }

    try {
      const response = await simulation.mutateAsync({
        initialAmount: initialParsed,
        monthlyContribution: monthlyParsed,
        annualRatePercent: rateParsed,
        years: yearsParsed,
        annualInflationPercent: inflationParsed,
      })
      setResult(response)
    } catch (error) {
      setFormError(simulatorErrorDetail(error, intl.formatMessage({ id: 'learn.sim.error' })))
    }
  }

  const textColor = readChartTextColor()
  const chartOption = useMemo(
    () => (result ? buildCompoundOption(result.yearlyRows, textColor, animate) : null),
    [result, textColor, animate],
  )

  const hasReal = useMemo(
    () =>
      result !== null &&
      ((result.realTotal as string | null) !== null ||
        result.yearlyRows.some((row) => (row.realBalance as string | null) !== null)),
    [result],
  )

  const realRate = result ? (result.annualRealRatePercent as string | null) : null
  const isBelowInflation = realRate !== null && realRate.trim().startsWith('-')

  const tableHeaders = useMemo(() => {
    const base = [
      intl.formatMessage({ id: 'learn.sim.compound.colYear' }),
      intl.formatMessage({ id: 'learn.sim.compound.colContributed' }),
      intl.formatMessage({ id: 'learn.sim.compound.colInterest' }),
      intl.formatMessage({ id: 'learn.sim.compound.colGross' }),
    ]
    if (hasReal) {
      base.push(intl.formatMessage({ id: 'learn.sim.compound.colReal' }))
    }
    return base
  }, [hasReal, intl])

  const tableRows = useMemo(() => {
    if (!result) return []
    return result.yearlyRows.map((row) => {
      const cells = [
        String(row.year),
        formatLargeMoney(row.totalContributed, currency, intl.locale),
        formatLargeMoney(row.interestEarned, currency, intl.locale),
        formatLargeMoney(row.grossBalance, currency, intl.locale),
      ]
      if (hasReal) {
        const realCell = row.realBalance as string | null
        cells.push(realCell !== null ? formatLargeMoney(realCell, currency, intl.locale) : '—')
      }
      return cells
    })
  }, [currency, hasReal, intl.locale, result])

  return (
    <div className="flex flex-col gap-6">
      <form onSubmit={(event) => void handleSubmit(event)} noValidate className="flex flex-col gap-4">
        <div className="flex flex-col gap-1">
          <label htmlFor="compound-initial" className="text-sm font-medium text-text">
            <FormattedMessage id="learn.sim.compound.initialAmount" />
          </label>
          <input
            id="compound-initial"
            type="text"
            inputMode="decimal"
            value={initialAmount}
            onChange={(event) => setInitialAmount(event.target.value)}
            className={simInput}
          />
        </div>

        <div className="flex flex-col gap-1">
          <label htmlFor="compound-monthly" className="text-sm font-medium text-text">
            <FormattedMessage id="learn.sim.compound.monthlyContribution" />
          </label>
          <input
            id="compound-monthly"
            type="text"
            inputMode="decimal"
            value={monthlyContribution}
            onChange={(event) => setMonthlyContribution(event.target.value)}
            className={simInput}
          />
        </div>

        <div className="flex flex-col gap-1">
          <label htmlFor="compound-rate" className="text-sm font-medium text-text">
            <FormattedMessage id="learn.sim.compound.annualRatePercent" />
          </label>
          <input
            id="compound-rate"
            type="text"
            inputMode="decimal"
            value={annualRatePercent}
            onChange={(event) => handleRateChange(event.target.value)}
            className={simInput}
          />
          <PrefillBadge source={rateSource} />
        </div>

        <div className="flex flex-col gap-1">
          <label htmlFor="compound-years" className="text-sm font-medium text-text">
            <FormattedMessage id="learn.sim.compound.years" />
          </label>
          <input
            id="compound-years"
            type="number"
            min={1}
            max={50}
            step={1}
            inputMode="numeric"
            value={years}
            onChange={(event) => setYears(event.target.value)}
            className={simInput}
          />
        </div>

        <div className="flex flex-col gap-1">
          <label htmlFor="compound-inflation" className="text-sm font-medium text-text">
            <FormattedMessage id="learn.sim.compound.annualInflationPercent" />
          </label>
          <input
            id="compound-inflation"
            type="text"
            inputMode="decimal"
            value={annualInflationPercent}
            onChange={(event) => handleInflationChange(event.target.value)}
            className={simInput}
          />
          <PrefillBadge source={inflationSource} />
        </div>

        <p className="text-sm text-text-muted">
          <FormattedMessage id="learn.sim.compound.note" />
        </p>

        {offlineNotice && (
          <p role="status" className="rounded-field border border-text-muted/30 bg-surface p-3 text-sm text-text">
            <FormattedMessage id="learn.sim.offline" />
          </p>
        )}

        {formError && (
          <p role="alert" className="rounded-field border border-text-muted/40 bg-surface p-3 text-sm text-text">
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

          <dl className={simCard}>
            <div className="flex flex-wrap items-baseline justify-between gap-2">
              <dt className="text-sm text-text-muted">
                <FormattedMessage id="learn.sim.compound.grossTotal" />
              </dt>
              <dd className="text-lg font-semibold tabular-nums text-text">
                {formatLargeMoney(result.grossTotal, currency, intl.locale)}
              </dd>
            </div>
            <div className="flex flex-wrap items-baseline justify-between gap-2">
              <dt className="text-sm text-text-muted">
                <FormattedMessage id="learn.sim.compound.totalContributed" />
              </dt>
              <dd className="font-medium tabular-nums text-text">
                {formatLargeMoney(result.totalContributed, currency, intl.locale)}
              </dd>
            </div>
            <div className="flex flex-wrap items-baseline justify-between gap-2">
              <dt className="text-sm text-text-muted">
                <FormattedMessage id="learn.sim.compound.interestEarned" />
              </dt>
              <dd className="font-medium tabular-nums text-text">
                {formatLargeMoney(result.interestEarned, currency, intl.locale)}
              </dd>
            </div>
            {(result.realTotal as string | null) !== null && (
              <div className="flex flex-wrap items-baseline justify-between gap-2">
                <dt className="text-sm text-text-muted">
                  <FormattedMessage id="learn.sim.compound.realTotal" />
                </dt>
                <dd className="font-medium tabular-nums text-text">
                  {formatLargeMoney(result.realTotal, currency, intl.locale)}
                </dd>
              </div>
            )}
            {realRate !== null && (
              <div className="flex flex-wrap items-baseline justify-between gap-2">
                <dt className="text-sm text-text-muted">
                  <FormattedMessage id="learn.sim.compound.annualRealRate" />
                </dt>
                <dd className="flex flex-wrap items-center gap-2 font-medium tabular-nums text-text">
                  <span>{formatPercent(realRate, intl.locale)}</span>
                  {isBelowInflation && (
                    <span className="rounded-full border border-text-muted/40 px-2 py-0.5 text-xs text-text-muted">
                      <FormattedMessage id="learn.sim.compound.belowInflation" />
                    </span>
                  )}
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
            caption={intl.formatMessage({ id: 'learn.sim.compound.tableCaption' })}
            headers={tableHeaders}
            rows={tableRows}
          />
        </section>
      )}
    </div>
  )
}
