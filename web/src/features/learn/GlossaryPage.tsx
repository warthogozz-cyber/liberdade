import { useId, useMemo, useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'
import { Link } from 'react-router'
import { PageTip } from '@/shared/help'
import { registerMessages } from '@/shared/i18n'
import { useDocumentTitle } from '@/shared/ui'
import { filterGlossary, GLOSSARY_ENTRIES } from './glossary/catalog'
import { learnMessages } from './messages.pt-BR'

registerMessages(learnMessages)

const focus = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'

/** Searchable 28-term financial glossary (`/mais/aprender/glossario`). */
export function GlossaryPage() {
  const intl = useIntl()
  const title = intl.formatMessage({ id: 'learn.glossary.title' })
  useDocumentTitle(title)
  const [query, setQuery] = useState('')
  const searchId = useId()
  const filtered = useMemo(() => filterGlossary(GLOSSARY_ENTRIES, query), [query])

  return (
    <>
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
            <FormattedMessage id="learn.glossary.intro" />
          </p>
        </header>

        <div className="flex flex-col gap-2">
          <label htmlFor={searchId} className="text-sm font-medium">
            <FormattedMessage id="learn.glossary.searchLabel" />
          </label>
          <input
            id={searchId}
            type="search"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder={intl.formatMessage({ id: 'learn.glossary.searchPlaceholder' })}
            className={`min-h-12 rounded-field border border-text-muted/40 bg-surface px-4 text-text ${focus}`}
          />
          <p className="text-xs text-text-muted" role="status">
            <FormattedMessage id="learn.glossary.count" values={{ count: filtered.length }} />
          </p>
        </div>

        {filtered.length === 0 ? (
          <p className="rounded-field border border-text-muted/30 bg-surface p-4 text-sm text-text-muted">
            <FormattedMessage id="learn.glossary.empty" />
          </p>
        ) : (
          <dl className="flex flex-col gap-4">
            {filtered.map((entry) => (
              <div
                key={entry.id}
                className="rounded-field border border-text-muted/20 bg-surface p-4"
              >
                <dt className="font-semibold text-text">{entry.term}</dt>
                <dd className="mt-1 text-sm leading-relaxed text-text-muted">{entry.definition}</dd>
              </div>
            ))}
          </dl>
        )}

        <footer className="border-t border-text-muted/20 pt-4 text-xs text-text-muted">
          <FormattedMessage id="learn.footerNote" />
        </footer>
      </main>
      <PageTip id="learn-glossary" />
    </>
  )
}
