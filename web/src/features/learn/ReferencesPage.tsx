import { FormattedMessage, useIntl } from 'react-intl'
import { Link } from 'react-router'
import { PageTip } from '@/shared/help'
import { registerMessages } from '@/shared/i18n'
import { useDocumentTitle } from '@/shared/ui'
import { Disclaimer } from '@/shared/ui/Disclaimer'
import { SourceStamp } from '@/shared/ui/SourceStamp'
import { learnMessages } from './messages.pt-BR'
import { OFFICIAL_REFERENCES, REFERENCES_REVIEWED_ON } from './references/catalog'

registerMessages(learnMessages)

const focus = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'

/** Curated public Brazilian official references (`/mais/aprender/referencias`). */
export function ReferencesPage() {
  const intl = useIntl()
  const title = intl.formatMessage({ id: 'learn.references.title' })
  useDocumentTitle(title)
  const updatedAt = `${REFERENCES_REVIEWED_ON}T12:00:00Z`
  const formattedDate = intl.formatDate(updatedAt, {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    timeZone: 'America/Sao_Paulo',
  })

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
            <FormattedMessage id="learn.references.intro" />
          </p>
          <p className="text-sm text-text-muted">
            <FormattedMessage id="learn.references.reviewed" values={{ date: formattedDate }} />
          </p>
        </header>

        <ul className="flex flex-col gap-4">
          {OFFICIAL_REFERENCES.map((ref) => (
            <li
              key={ref.id}
              className="flex flex-col gap-2 rounded-field border border-text-muted/30 bg-surface p-4"
            >
              <span className="self-start rounded-full border border-text-muted/40 px-2 py-0.5 text-xs font-medium text-text-muted">
                {ref.category}
              </span>
              <a
                href={ref.url}
                target="_blank"
                rel="noopener noreferrer"
                className={`text-base font-semibold text-primary underline underline-offset-2 ${focus}`}
              >
                {ref.title}
              </a>
              <p className="text-sm text-text">{ref.description}</p>
              <SourceStamp source={ref.source} url={ref.url} updatedAt={updatedAt} stale={false} />
            </li>
          ))}
        </ul>
      </main>
      <PageTip id="learn-references" />
    </>
  )
}
