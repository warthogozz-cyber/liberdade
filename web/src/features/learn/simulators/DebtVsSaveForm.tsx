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
import { buildDebtVsSaveOption } from './chartOptions'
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

type DebtResult = SimulationResponseMap['debt-vs-save']
type ScenarioSummary = DebtResult['payoffFirst']

function comparisonMessageId(comparison: string): keyof typeof learnMessages | null {
  if (comparison === 'PAYOFF_HIGHER_NET') return 'learn.sim.debt.result.payoffHigher'
  if (comparison === 'SAVE_HIGHER_NET') return 'learn.sim.debt.result.saveHigher'
  if (comparison === 'TIE') return 'learn.sim.debt.result.tie'
  return null
}

function formatPayoff(scenario: ScenarioSummary, intl: ReturnType<typeof useIntl>): string {
  const months = scenario.payoffMonths as number | null
  if (scenario.payoffExceedsLimit || months === null) {
    return intl.formatMessage({ id: 'learn.sim.debt.payoffExceedsLimit' })
  }
  return intl.formatMessage({ id: 'learn.sim.debt.monthsCount' }, { months })
}

/** Interactive form and calm comparison for extra debt payoff vs. saving the extra amount. */
export function DebtVsSaveForm() {
  const intl = useIntl()
  const online = useOnline()
  const animate = !useReducedMotion()
  const workspace = useCurrentWorkspace()
  const wsId = workspace?.id ?? ''
  const currency = workspace?.currency ?? DEFAULT_CURRENCY

  const prefillQuery = useLearnPrefill(wsId)
  const simulation = useRunLearnSimulation(wsId, 'debt-vs-save')

  const [debtBalance, setDebtBalance] = useState('5000,00')
  const [monthlyDebtInterestPercent, setMonthlyDebtInterestPercent] = useState('3,00')
  const [monthlyBudgetAvailable, setMonthlyBudgetAvailable] = useState('400,00')
  const [optionalExtraPayment, setOptionalExtraPayment] = useState('0,00')
  const [yieldOverride, setYieldOverride] = useState<string | null>(null)
  const [formError, setFormError] = useState<string | null>(null)
  const [offlineNotice, setOfflineNotice] = useState(false)
  const [result, setResult] = useState<DebtResult | null>(null)

  const prefillCdi = prefillQuery.data?.rates?.cdi ?? null
  const referenceAnnualYieldPercent =
    yieldOverride ?? (prefillCdi ? toPtBrInput(prefillCdi.value) : '')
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

    const debtParsed = parseDecimalInput(debtBalance)
    const interestParsed = parseDecimalInput(monthlyDebtInterestPercent)
    const budgetParsed = parseDecimalInput(monthlyBudgetAvailable)
    const extraTrimmed = optionalExtraPayment.trim()
    const extraParsed = extraTrimmed === '' ? '0.00' : parseDecimalInput(extraTrimmed)
    const yieldParsed = parseDecimalInput(referenceAnnualYieldPercent)

    if (
      debtParsed === null ||
      Number(debtParsed) <= 0 ||
      interestParsed === null ||
      budgetParsed === null ||
      Number(budgetParsed) <= 0 ||
      extraParsed === null ||
      yieldParsed === null
    ) {
      setFormError(intl.formatMessage({ id: 'learn.sim.invalid' }))
      return
    }

    try {
      const response = await simulation.mutateAsync({
        debtBalance: debtParsed,
        monthlyDebtInterestPercent: interestParsed,
        monthlyBudgetAvailable: budgetParsed,
        optionalExtraPayment: extraParsed,
        referenceAnnualYieldPercent: yieldParsed,
      })
      setResult(response)
    } catch (error) {
      setFormError(simulatorErrorDetail(error, intl.formatMessage({ id: 'learn.sim.error' })))
    }
  }

  const textColor = readChartTextColor()
  const chartOption = useMemo(
    () => (result ? buildDebtVsSaveOption(result.series, textColor, animate) : null),
    [result, textColor, animate],
  )

  const tableHeaders = useMemo(
    () => [
      intl.formatMessage({ id: 'learn.sim.debt.colMonth' }),
      intl.formatMessage({ id: 'learn.sim.debt.colPayoffNet' }),
      intl.formatMessage({ id: 'learn.sim.debt.colSaveNet' }),
    ],
    [intl],
  )

  const tableRows = useMemo(() => {
    if (!result) return []
    return result.series.map((row) => [
      String(row.month),
      formatLargeMoney(row.payoffFirstNet, currency, intl.locale),
      formatLargeMoney(row.payBaseAndSaveNet, currency, intl.locale),
    ])
  }, [currency, intl.locale, result])

  const anyDebtGrows =
    result !== null &&
    (result.payoffFirst.debtGrowsWarning || result.payBaseAndSave.debtGrowsWarning)
  const comparisonId = result ? comparisonMessageId(result.comparison) : null

  return (
    <div className="flex flex-col gap-6">
      <form
        onSubmit={(event) => void handleSubmit(event)}
        noValidate
        className="flex flex-col gap-4"
      >
        <div className="flex flex-col gap-1">
          <label htmlFor="debt-balance" className="text-sm font-medium text-text">
            <FormattedMessage id="learn.sim.debt.debtBalance" />
          </label>
          <input
            id="debt-balance"
            type="text"
            inputMode="decimal"
            value={debtBalance}
            onChange={(event) => setDebtBalance(event.target.value)}
            className={simInput}
          />
        </div>

        <div className="flex flex-col gap-1">
          <label htmlFor="debt-interest" className="text-sm font-medium text-text">
            <FormattedMessage id="learn.sim.debt.monthlyDebtInterestPercent" />
          </label>
          <input
            id="debt-interest"
            type="text"
            inputMode="decimal"
            value={monthlyDebtInterestPercent}
            onChange={(event) => setMonthlyDebtInterestPercent(event.target.value)}
            className={simInput}
          />
        </div>

        <div className="flex flex-col gap-1">
          <label htmlFor="debt-budget" className="text-sm font-medium text-text">
            <FormattedMessage id="learn.sim.debt.monthlyBudgetAvailable" />
          </label>
          <input
            id="debt-budget"
            type="text"
            inputMode="decimal"
            value={monthlyBudgetAvailable}
            onChange={(event) => setMonthlyBudgetAvailable(event.target.value)}
            className={simInput}
          />
        </div>

        <div className="flex flex-col gap-1">
          <label htmlFor="debt-extra" className="text-sm font-medium text-text">
            <FormattedMessage id="learn.sim.debt.optionalExtraPayment" />
          </label>
          <input
            id="debt-extra"
            type="text"
            inputMode="decimal"
            value={optionalExtraPayment}
            onChange={(event) => setOptionalExtraPayment(event.target.value)}
            className={simInput}
          />
        </div>

        <div className="flex flex-col gap-1">
          <label htmlFor="debt-yield" className="text-sm font-medium text-text">
            <FormattedMessage id="learn.sim.debt.referenceAnnualYieldPercent" />
          </label>
          <input
            id="debt-yield"
            type="text"
            inputMode="decimal"
            value={referenceAnnualYieldPercent}
            onChange={(event) => handleYieldChange(event.target.value)}
            className={simInput}
          />
          <PrefillBadge source={yieldSource} />
        </div>

        <p className="text-sm text-text-muted">
          <FormattedMessage id="learn.sim.debt.note" />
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

          {anyDebtGrows && (
            <p
              role="status"
              className="rounded-field border border-text-muted/40 bg-surface p-3 text-sm text-text"
            >
              <FormattedMessage id="learn.sim.debt.growsWarning" />
            </p>
          )}

          {result.comparison === 'NO_EXTRA_PAYMENT' ? (
            <p className="rounded-field border border-text-muted/30 bg-surface p-3 text-sm text-text">
              <FormattedMessage id="learn.sim.debt.noExtraGuide" />
            </p>
          ) : comparisonId ? (
            <p className="rounded-field border border-primary/40 bg-surface p-3 text-base font-medium text-text">
              <FormattedMessage id={comparisonId} />
            </p>
          ) : null}

          <div className={simCard}>
            <div className="flex flex-wrap items-baseline justify-between gap-2">
              <span className="text-sm text-text-muted">
                <FormattedMessage id="learn.sim.debt.equivalentAnnual" />
              </span>
              <span className="text-lg font-semibold tabular-nums text-text">
                {formatPercent(result.equivalentAnnualDebtPercent, intl.locale)}
              </span>
            </div>
            <p className="text-sm text-text-muted">
              <FormattedMessage
                id="learn.sim.debt.horizon"
                values={{ months: result.horizonMonths }}
              />
            </p>
            {result.comparison !== 'NO_EXTRA_PAYMENT' && (
              <div className="flex flex-wrap items-baseline justify-between gap-2">
                <span className="text-sm text-text-muted">
                  <FormattedMessage id="learn.sim.debt.netDifference" />
                </span>
                <span className="font-medium tabular-nums text-text">
                  {formatLargeMoney(result.netDifference, currency, intl.locale)}
                </span>
              </div>
            )}
          </div>

          <div className="grid gap-3 sm:grid-cols-2">
            <article className={simCard}>
              <h3 className="text-base font-semibold text-text">
                <FormattedMessage id="learn.sim.debt.scenarioPayoff" />
              </h3>
              <dl className="flex flex-col gap-2 text-sm">
                <div className="flex justify-between gap-2">
                  <dt className="text-text-muted">
                    <FormattedMessage id="learn.sim.debt.payoffTime" />
                  </dt>
                  <dd className="tabular-nums text-text">
                    {formatPayoff(result.payoffFirst, intl)}
                  </dd>
                </div>
                <div className="flex justify-between gap-2">
                  <dt className="text-text-muted">
                    <FormattedMessage id="learn.sim.debt.totalInterest" />
                  </dt>
                  <dd className="tabular-nums text-text">
                    {formatLargeMoney(result.payoffFirst.totalInterestPaid, currency, intl.locale)}
                  </dd>
                </div>
                <div className="flex justify-between gap-2">
                  <dt className="text-text-muted">
                    <FormattedMessage id="learn.sim.debt.endingSavings" />
                  </dt>
                  <dd className="tabular-nums text-text">
                    {formatLargeMoney(result.payoffFirst.endingSavings, currency, intl.locale)}
                  </dd>
                </div>
                <div className="flex justify-between gap-2">
                  <dt className="text-text-muted">
                    <FormattedMessage id="learn.sim.debt.endingDebt" />
                  </dt>
                  <dd className="tabular-nums text-text">
                    {formatLargeMoney(result.payoffFirst.endingDebt, currency, intl.locale)}
                  </dd>
                </div>
                <div className="flex justify-between gap-2 font-medium">
                  <dt className="text-text-muted">
                    <FormattedMessage id="learn.sim.debt.netPosition" />
                  </dt>
                  <dd className="tabular-nums text-text">
                    {formatLargeMoney(result.payoffFirst.netPosition, currency, intl.locale)}
                  </dd>
                </div>
              </dl>
            </article>

            <article className={simCard}>
              <h3 className="text-base font-semibold text-text">
                <FormattedMessage id="learn.sim.debt.scenarioSave" />
              </h3>
              <dl className="flex flex-col gap-2 text-sm">
                <div className="flex justify-between gap-2">
                  <dt className="text-text-muted">
                    <FormattedMessage id="learn.sim.debt.payoffTime" />
                  </dt>
                  <dd className="tabular-nums text-text">
                    {formatPayoff(result.payBaseAndSave, intl)}
                  </dd>
                </div>
                <div className="flex justify-between gap-2">
                  <dt className="text-text-muted">
                    <FormattedMessage id="learn.sim.debt.totalInterest" />
                  </dt>
                  <dd className="tabular-nums text-text">
                    {formatLargeMoney(
                      result.payBaseAndSave.totalInterestPaid,
                      currency,
                      intl.locale,
                    )}
                  </dd>
                </div>
                <div className="flex justify-between gap-2">
                  <dt className="text-text-muted">
                    <FormattedMessage id="learn.sim.debt.endingSavings" />
                  </dt>
                  <dd className="tabular-nums text-text">
                    {formatLargeMoney(result.payBaseAndSave.endingSavings, currency, intl.locale)}
                  </dd>
                </div>
                <div className="flex justify-between gap-2">
                  <dt className="text-text-muted">
                    <FormattedMessage id="learn.sim.debt.endingDebt" />
                  </dt>
                  <dd className="tabular-nums text-text">
                    {formatLargeMoney(result.payBaseAndSave.endingDebt, currency, intl.locale)}
                  </dd>
                </div>
                <div className="flex justify-between gap-2 font-medium">
                  <dt className="text-text-muted">
                    <FormattedMessage id="learn.sim.debt.netPosition" />
                  </dt>
                  <dd className="tabular-nums text-text">
                    {formatLargeMoney(result.payBaseAndSave.netPosition, currency, intl.locale)}
                  </dd>
                </div>
              </dl>
            </article>
          </div>

          {chartOption && (
            <div className={simCard}>
              <p className="text-xs text-text-muted">
                <FormattedMessage id="learn.sim.chartLegendHint" />
              </p>
              <EChart option={chartOption} height={240} />
            </div>
          )}

          <AccessibleTable
            caption={intl.formatMessage({ id: 'learn.sim.debt.tableCaption' })}
            headers={tableHeaders}
            rows={tableRows}
          />
        </section>
      )}
    </div>
  )
}
