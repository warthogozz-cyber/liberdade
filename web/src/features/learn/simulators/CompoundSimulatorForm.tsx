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
import { buildCompoundOption } from './chartOptions'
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

type CompoundResult = SimulationResponseMap['compound']

const MIN_COMPOUND_INFLATION = -5
const MAX_COMPOUND_INFLATION = 100

/**
 * Checks whether a decimal percentage string from prefill fits the compound simulator's accepted
 * `[-5.00, 100.00]` range (at most 2 decimal places) so auto-prefill never submits a guaranteed 422.
 */
function isWithinCompoundInflationRange(percent: string): boolean {
  const trimmed = percent.trim()
  if (!/^-?\d+(?:\.\d{1,2})?$/.test(trimmed)) return false
  const value = Number(trimmed)
  return (
    Number.isFinite(value) && value >= MIN_COMPOUND_INFLATION && value <= MAX_COMPOUND_INFLATION
  )
}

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
  const [rateOverride, setRateOverride] = useState<string | null>(null)
  const [years, setYears] = useState('10')
  const [inflationOverride, setInflationOverride] = useState<string | null>(null)
  const [inflationPreset, setInflationPreset] = useState<'ipca' | 'personal'>('ipca')
  const [formError, setFormError] = useState<string | null>(null)
  const [offlineNotice, setOfflineNotice] = useState(false)
  const [result, setResult] = useState<CompoundResult | null>(null)

  const prefill = prefillQuery.data
  const prefillRate = prefill?.rates?.selicTarget ?? prefill?.rates?.cdi ?? null
  const annualRatePercent = rateOverride ?? (prefillRate ? toPtBrInput(prefillRate.value) : '')
  const rateSource: PrefillSource =
    rateOverride !== null
      ? rateOverride.trim() === ''
        ? { kind: 'none' }
        : { kind: 'user' }
      : prefillRate
        ? { kind: 'bcb', stamp: prefillRate }
        : { kind: 'none' }

  const prefillIpca = prefill?.rates?.ipca12m ?? null
  const rawPersonal = prefill?.personalInflation ?? null
  const prefillPersonal =
    rawPersonal !== null && isWithinCompoundInflationRange(rawPersonal.percent) ? rawPersonal : null
  const activeInflationPreset: 'ipca' | 'personal' | 'none' =
    inflationPreset === 'personal' && prefillPersonal !== null
      ? 'personal'
      : prefillIpca !== null
        ? 'ipca'
        : prefillPersonal !== null
          ? 'personal'
          : 'none'
  const annualInflationPercent =
    inflationOverride ??
    (activeInflationPreset === 'personal' && prefillPersonal
      ? toPtBrInput(prefillPersonal.percent)
      : activeInflationPreset === 'ipca' && prefillIpca
        ? toPtBrInput(prefillIpca.value)
        : '')
  const inflationSource: PrefillSource =
    inflationOverride !== null
      ? inflationOverride.trim() === ''
        ? { kind: 'none' }
        : { kind: 'user' }
      : activeInflationPreset === 'personal' && prefillPersonal
        ? { kind: 'personalInflation', windowLabel: prefillPersonal.windowLabel }
        : activeInflationPreset === 'ipca' && prefillIpca
          ? { kind: 'bcb', stamp: prefillIpca }
          : { kind: 'none' }

  function handleRateChange(value: string) {
    setRateOverride(value)
  }

  function handleInflationChange(value: string) {
    setInflationOverride(value)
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
      <form
        onSubmit={(event) => void handleSubmit(event)}
        noValidate
        className="flex flex-col gap-4"
      >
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
          {prefillIpca !== null && prefillPersonal !== null && (
            <div className="flex flex-wrap gap-x-4 gap-y-1">
              {inflationSource.kind !== 'bcb' && (
                <button
                  type="button"
                  onClick={() => {
                    setInflationPreset('ipca')
                    setInflationOverride(null)
                  }}
                  className={`flex min-h-12 cursor-pointer items-center self-start text-sm font-medium text-primary underline underline-offset-2 ${simFocus}`}
                >
                  <FormattedMessage
                    id="learn.sim.compound.useIpca"
                    values={{ percent: formatPercent(prefillIpca.value, intl.locale) }}
                  />
                </button>
              )}
              {inflationSource.kind !== 'personalInflation' && (
                <button
                  type="button"
                  onClick={() => {
                    setInflationPreset('personal')
                    setInflationOverride(null)
                  }}
                  className={`flex min-h-12 cursor-pointer items-center self-start text-sm font-medium text-primary underline underline-offset-2 ${simFocus}`}
                >
                  <FormattedMessage
                    id="learn.sim.compound.usePersonalInflation"
                    values={{ percent: formatPercent(prefillPersonal.percent, intl.locale) }}
                  />
                </button>
              )}
            </div>
          )}
        </div>

        <p className="text-sm text-text-muted">
          <FormattedMessage id="learn.sim.compound.note" />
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
