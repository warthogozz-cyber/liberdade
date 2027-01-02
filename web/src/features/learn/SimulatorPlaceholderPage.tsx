import { FormattedMessage, useIntl } from 'react-intl'
import { Link, useParams } from 'react-router'
import type { SimulationKind } from '@/shared/api/learn'
import { PageTip } from '@/shared/help'
import { registerMessages } from '@/shared/i18n'
import { useDocumentTitle } from '@/shared/ui'
import { Disclaimer } from '@/shared/ui/Disclaimer'
import { learnMessages } from './messages.pt-BR'

registerMessages(learnMessages)

const focus = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'

const TITLE_BY_KIND: Record<SimulationKind, keyof typeof learnMessages> = {
  compound: 'learn.simulators.compound.title',
  'cash-vs-installments': 'learn.simulators.cashVsInstallments.title',
  'debt-vs-save': 'learn.simulators.debtVsSave.title',
  'reserve-planner': 'learn.simulators.reservePlanner.title',
}

const BCB_CALCULATOR_URL = 'https://www3.bcb.gov.br/CALCIDADAO/'

/**
 * Interim screen for `/mais/aprender/simuladores/:kind` until Plan 14.3 replaces it with the
 * interactive simulators and accessible ECharts views.
 */
export function SimulatorPlaceholderPage() {
  const intl = useIntl()
  const { kind } = useParams<{ kind: string }>()
  const knownTitleId = kind && kind in TITLE_BY_KIND ? TITLE_BY_KIND[kind as SimulationKind] : null
  const title = intl.formatMessage({
    id: knownTitleId ?? 'learn.simulators.placeholder.title',
  })
  useDocumentTitle(title)

  return (
    <>
      <Disclaimer>{intl.formatMessage({ id: 'learn.disclaimer' })}</Disclaimer>
      <main className="mx-auto flex max-w-lg flex-col gap-6 p-6">
        <Link
          to="/mais/aprender/simuladores"
          className={`flex min-h-12 items-center self-start text-sm font-medium text-primary underline underline-offset-2 ${focus}`}
        >
          <FormattedMessage id="learn.backToSimulators" />
        </Link>

        <header className="flex flex-col gap-2">
          <h1 className="text-2xl font-semibold">{title}</h1>
          <p className="text-text-muted">
            <FormattedMessage
              id={
                knownTitleId
                  ? 'learn.simulators.placeholder.body'
                  : 'learn.simulators.placeholder.unknown'
              }
            />
          </p>
        </header>

        <a
          href={BCB_CALCULATOR_URL}
          target="_blank"
          rel="noopener noreferrer"
          className={`flex min-h-12 items-center self-start rounded-field border border-primary px-4 text-sm font-medium text-primary ${focus}`}
        >
          <FormattedMessage id="learn.simulators.placeholder.bcbLink" />
        </a>
      </main>
      <PageTip id="learn-simulator" />
    </>
  )
}
