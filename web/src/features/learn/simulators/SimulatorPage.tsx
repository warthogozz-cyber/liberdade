import { FormattedMessage, useIntl } from 'react-intl'
import { Link, useParams } from 'react-router'
import type { SimulationKind } from '@/shared/api/learn'
import { PageTip } from '@/shared/help'
import { registerMessages } from '@/shared/i18n'
import { useDocumentTitle } from '@/shared/ui'
import { Disclaimer } from '@/shared/ui/Disclaimer'
import { learnMessages } from '../messages.pt-BR'
import { CashVsInstallmentsForm } from './CashVsInstallmentsForm'
import { CompoundSimulatorForm } from './CompoundSimulatorForm'
import { DebtVsSaveForm } from './DebtVsSaveForm'
import { ReservePlannerForm } from './ReservePlannerForm'
import { simFocus } from './simUi'

registerMessages(learnMessages)

const TITLE_BY_KIND: Record<SimulationKind, keyof typeof learnMessages> = {
  compound: 'learn.simulators.compound.title',
  'cash-vs-installments': 'learn.simulators.cashVsInstallments.title',
  'debt-vs-save': 'learn.simulators.debtVsSave.title',
  'reserve-planner': 'learn.simulators.reservePlanner.title',
}

const BODY_BY_KIND: Record<SimulationKind, keyof typeof learnMessages> = {
  compound: 'learn.simulators.compound.body',
  'cash-vs-installments': 'learn.simulators.cashVsInstallments.body',
  'debt-vs-save': 'learn.simulators.debtVsSave.body',
  'reserve-planner': 'learn.simulators.reservePlanner.body',
}

function isSimulationKind(value: string | undefined): value is SimulationKind {
  return value !== undefined && value in TITLE_BY_KIND
}

/** Dispatcher screen for `/mais/aprender/simuladores/:kind`. */
export function SimulatorPage() {
  const intl = useIntl()
  const { kind } = useParams<{ kind: string }>()
  const validKind = isSimulationKind(kind) ? kind : null
  const title = intl.formatMessage({
    id: validKind ? TITLE_BY_KIND[validKind] : 'learn.sim.unknownTitle',
  })
  useDocumentTitle(title)

  return (
    <>
      <Disclaimer>{intl.formatMessage({ id: 'learn.disclaimer' })}</Disclaimer>
      <main className="mx-auto flex max-w-lg flex-col gap-6 p-6">
        <Link
          to="/mais/aprender/simuladores"
          className={`flex min-h-12 items-center self-start text-sm font-medium text-primary underline underline-offset-2 ${simFocus}`}
        >
          <FormattedMessage id="learn.backToSimulators" />
        </Link>

        <header className="flex flex-col gap-2">
          <h1 className="text-2xl font-semibold text-text">{title}</h1>
          <p className="text-text-muted">
            <FormattedMessage id={validKind ? BODY_BY_KIND[validKind] : 'learn.sim.unknownBody'} />
          </p>
        </header>

        {validKind === 'compound' ? (
          <CompoundSimulatorForm />
        ) : validKind === 'cash-vs-installments' ? (
          <CashVsInstallmentsForm />
        ) : validKind === 'debt-vs-save' ? (
          <DebtVsSaveForm />
        ) : validKind === 'reserve-planner' ? (
          <ReservePlannerForm />
        ) : (
          <Link
            to="/mais/aprender/simuladores"
            className={`flex min-h-12 items-center self-start rounded-field border border-primary px-4 text-sm font-medium text-primary ${simFocus}`}
          >
            <FormattedMessage id="learn.backToSimulators" />
          </Link>
        )}
      </main>
      <PageTip id="learn-simulator" />
    </>
  )
}
