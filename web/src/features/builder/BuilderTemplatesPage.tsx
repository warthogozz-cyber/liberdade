import { useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'
import { Link, useNavigate } from 'react-router'
import { useCurrentWorkspace } from '@/shared/api'
import {
  useBuilderBoards,
  useBuilderTemplates,
  useCreateBuilderBoard,
  type BuilderTemplateView,
} from '@/shared/api/builder'
import { PageTip } from '@/shared/help'
import { registerMessages } from '@/shared/i18n'
import { useDocumentTitle } from '@/shared/ui'
import { builderMessages } from './messages.pt-BR'

registerMessages(builderMessages)

const focus = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'
const buttonBase = `inline-flex min-h-12 items-center justify-center rounded-field px-4 text-sm font-medium ${focus}`

/** Gallery of the 5 Brazil-first starter templates (`/mais/construtor/modelos`). */
export function BuilderTemplatesPage() {
  const intl = useIntl()
  const title = intl.formatMessage({ id: 'builder.templates.title' })
  useDocumentTitle(title)
  const navigate = useNavigate()
  const workspace = useCurrentWorkspace()
  const ws = workspace?.id ?? ''
  const canEdit = workspace?.role === 'OWNER' || workspace?.role === 'ADULT'

  const templatesQuery = useBuilderTemplates(ws)
  const boardsQuery = useBuilderBoards(ws)
  const createBoard = useCreateBuilderBoard(ws)
  const [errorMessage, setErrorMessage] = useState<string | null>(null)

  const limitReached = boardsQuery.data?.limitReached ?? false

  async function handleUseTemplate(template: BuilderTemplateView) {
    setErrorMessage(null)
    try {
      const created = await createBoard.mutateAsync({
        title: template.title,
        description: template.description,
        templateSlug: template.slug,
        definition: null,
      })
      void navigate(`/mais/construtor/${created.id}`)
    } catch {
      setErrorMessage(intl.formatMessage({ id: 'builder.templates.loadFailed' }))
    }
  }

  return (
    <>
      <PageTip id="builder-templates" />
      <main className="mx-auto flex max-w-2xl flex-col gap-6 p-6">
        <header className="flex flex-col gap-2">
          <Link
            to="/mais/construtor"
            className={`self-start text-sm text-primary underline ${focus}`}
          >
            <FormattedMessage id="builder.templates.back" />
          </Link>
          <h1 className="text-2xl font-semibold">{title}</h1>
          <p className="text-sm text-text-muted">
            <FormattedMessage id="builder.templates.subtitle" />
          </p>
        </header>

        {limitReached && (
          <div
            role="status"
            aria-live="polite"
            className="flex flex-col gap-2 rounded-field border border-text-muted/30 bg-surface p-4 text-sm"
          >
            <p className="font-medium">
              <FormattedMessage
                id="builder.hub.quotaReached"
                values={{ limit: boardsQuery.data?.freeLimit ?? 2 }}
              />
            </p>
            <Link
              to="/mais/plano"
              className={`self-start font-medium text-primary underline ${focus}`}
            >
              <FormattedMessage id="builder.hub.seePlan" />
            </Link>
          </div>
        )}

        {errorMessage && (
          <p role="alert" aria-live="polite" className="text-sm text-danger">
            {errorMessage}
          </p>
        )}

        {templatesQuery.isLoading && (
          <p role="status" className="text-sm text-text-muted">
            <FormattedMessage id="common.loading" />
          </p>
        )}

        {templatesQuery.isError && (
          <p role="alert" className="text-sm text-danger">
            <FormattedMessage id="builder.templates.loadFailed" />
          </p>
        )}

        <ul className="flex flex-col gap-4">
          {(templatesQuery.data?.templates ?? []).map((template) => (
            <li
              key={template.slug}
              className="flex flex-col gap-3 rounded-field border border-text-muted/30 bg-surface p-4"
            >
              <div className="flex flex-wrap items-center justify-between gap-2">
                <h2 className="text-base font-semibold">{template.title}</h2>
                {template.educationalNotice && (
                  <span className="rounded-full border border-primary px-2.5 py-0.5 text-xs font-medium text-primary">
                    <FormattedMessage id="builder.templates.educationalBadge" />
                  </span>
                )}
              </div>
              <p className="text-sm text-text-muted">{template.description}</p>
              {canEdit && (
                <div className="flex">
                  <button
                    type="button"
                    disabled={limitReached || createBoard.isPending}
                    onClick={() => void handleUseTemplate(template)}
                    className={`${buttonBase} bg-primary text-on-primary disabled:opacity-50`}
                  >
                    <FormattedMessage id="builder.templates.use" />
                  </button>
                </div>
              )}
            </li>
          ))}
        </ul>
      </main>
    </>
  )
}
