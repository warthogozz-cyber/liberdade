import { FormattedMessage, useIntl } from 'react-intl'
import { Link } from 'react-router'
import type { SimulationKind } from '@/shared/api/learn'
import { PageTip } from '@/shared/help'
import { registerMessages } from '@/shared/i18n'
import { useDocumentTitle } from '@/shared/ui'
import { Disclaimer } from '@/shared/ui/Disclaimer'
import { learnMessages } from './messages.pt-BR'

registerMessages(learnMessages)

const focus = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'

const SIMULATORS: readonly {
  kind: SimulationKind
  titleId: keyof typeof learnMessages
  bodyId: keyof typeof learnMessages
}[] = [
  {
    kind: 'compound',
    titleId: 'learn.simulators.compound.title',
    bodyId: 'learn.simulators.compound.body',
  },
  {
    kind: 'cash-vs-installments',
    titleId: 'learn.simulators.cashVsInstallments.title',
    bodyId: 'learn.simulators.cashVsInstallments.body',
  },
  {
    kind: 'debt-vs-save',
    titleId: 'learn.simulators.debtVsSave.title',
    bodyId: 'learn.simulators.debtVsSave.body',
  },
  {
    kind: 'reserve-planner',
    titleId: 'learn.simulators.reservePlanner.title',
    bodyId: 'learn.simulators.reservePlanner.body',
  },
]

/** Hub listing the 4 educational simulators (`/mais/aprender/simuladores`). */
export function SimulatorsHubPage() {
  const intl = useIntl()
  const title = intl.formatMessage({ id: 'learn.simulators.title' })
  useDocumentTitle(title)

  return (
    <>
      <Disclaimer>{intl.formatMessage({ id: 'learn.disclaimer' })}</Disclaimer>
      <main className="mx-auto flex max-w-lg flex-col gap-6 p-6">
        <Link
          to="/mais/aprender"
          className={`flex min-h-12 items-center self-start text-sm font-medium text-primary underline underline-offset-2 ${focus}`}
        >
          <FormattedMessage id="learn.backToHub" />
        </Link>

        <header className="flex flex-col gap-2">
          <h1 className="text-2xl font-semibold">{title}</h1>
          <p className="text-text-muted">
            <FormattedMessage id="learn.simulators.intro" />
          </p>
        </header>

        <div className="flex flex-col gap-3">
          {SIMULATORS.map((simulator) => (
            <Link
              key={simulator.kind}
              to={`/mais/aprender/simuladores/${simulator.kind}`}
              className={`flex min-h-12 flex-col gap-1 rounded-field border border-text-muted/30 bg-surface p-4 text-text ${focus}`}
            >
              <span className="text-base font-semibold text-primary">
                <FormattedMessage id={simulator.titleId} />
              </span>
              <span className="text-sm text-text-muted">
                <FormattedMessage id={simulator.bodyId} />
              </span>
            </Link>
          ))}
        </div>
      </main>
      <PageTip id="learn-simulators" />
    </>
  )
}
