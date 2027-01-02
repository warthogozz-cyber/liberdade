import { useId, useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'
import { Link, useNavigate } from 'react-router'
import { useCurrentWorkspace } from '@/shared/api'
import {
  useArchiveBuilderBoard,
  useBuilderBoards,
  useCreateBuilderBoard,
  useDeleteBuilderBoard,
  useDuplicateBuilderBoard,
  useUnarchiveBuilderBoard,
  type BoardSummaryView,
} from '@/shared/api/builder'
import { PageTour } from '@/shared/help'
import { registerMessages } from '@/shared/i18n'
import { useDocumentTitle } from '@/shared/ui'
import { ConfirmDialog } from '@/shared/ui/ConfirmDialog'
import { builderMessages } from './messages.pt-BR'

registerMessages(builderMessages)

const focus = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'
const buttonBase = `inline-flex min-h-12 items-center justify-center rounded-field px-4 text-sm font-medium ${focus}`

/** Hub screen of Construtor (`/mais/construtor`). */
export function BuilderHubPage() {
  const intl = useIntl()
  const title = intl.formatMessage({ id: 'builder.hub.title' })
  useDocumentTitle(title)
  const navigate = useNavigate()
  const workspace = useCurrentWorkspace()
  const ws = workspace?.id ?? ''
  const canEdit = workspace?.role === 'OWNER' || workspace?.role === 'ADULT'

  const boardsQuery = useBuilderBoards(ws, true)
  const createBoard = useCreateBuilderBoard(ws)
  const duplicateBoard = useDuplicateBuilderBoard(ws)
  const archiveBoard = useArchiveBuilderBoard(ws)
  const unarchiveBoard = useUnarchiveBuilderBoard(ws)
  const deleteBoard = useDeleteBuilderBoard(ws)

  const [pendingDelete, setPendingDelete] = useState<BoardSummaryView | null>(null)
  const [statusMessage, setStatusMessage] = useState<string | null>(null)
  const activeHeadingId = useId()
  const archivedHeadingId = useId()

  const data = boardsQuery.data
  const activeBoards = (data?.boards ?? []).filter((b) => b.archivedAt === null)
  const archivedBoards = (data?.boards ?? []).filter((b) => b.archivedAt !== null)
  const limitReached = data?.limitReached ?? false

  async function handleCreateBlank() {
    setStatusMessage(null)
    try {
      const created = await createBoard.mutateAsync({
        title: intl.formatMessage({ id: 'builder.hub.newBlank' }),
        description: null,
        templateSlug: null,
        definition: {
          schemaVersion: 1,
          variables: [],
          tables: [],
          summaries: [],
          chart: null,
        },
      })
      void navigate(`/mais/construtor/${created.id}`)
    } catch {
      setStatusMessage(intl.formatMessage({ id: 'builder.hub.loadFailed' }))
    }
  }

  async function handleDuplicate(id: string) {
    setStatusMessage(null)
    try {
      const copy = await duplicateBoard.mutateAsync(id)
      void navigate(`/mais/construtor/${copy.id}`)
    } catch {
      setStatusMessage(intl.formatMessage({ id: 'builder.hub.loadFailed' }))
    }
  }

  async function handleConfirmDelete() {
    if (!pendingDelete) return
    setStatusMessage(null)
    try {
      await deleteBoard.mutateAsync(pendingDelete.id)
      setPendingDelete(null)
    } catch {
      setStatusMessage(intl.formatMessage({ id: 'builder.hub.loadFailed' }))
    }
  }

  return (
    <>
      <PageTour id="builder" />
      <main className="mx-auto flex max-w-2xl flex-col gap-6 p-6">
        <header className="flex flex-col gap-2">
          <h1 className="text-2xl font-semibold">{title}</h1>
          <p className="text-sm text-text-muted">
            <FormattedMessage id="builder.hub.subtitle" />
          </p>
        </header>

        {data && !data.connectedVariablesAvailable && (
          <div
            role="status"
            aria-live="polite"
            className="flex flex-col gap-2 rounded-field border border-text-muted/30 bg-surface p-4 text-sm"
          >
            <p className="font-medium">
              {limitReached ? (
                <FormattedMessage
                  id="builder.hub.quotaReached"
                  values={{ limit: data.freeLimit }}
                />
              ) : (
                <FormattedMessage
                  id="builder.hub.quota"
                  values={{ active: data.activeCount, limit: data.freeLimit }}
                />
              )}
            </p>
            {limitReached && (
              <Link
                to="/mais/plano"
                className={`self-start font-medium text-primary underline ${focus}`}
              >
                <FormattedMessage id="builder.hub.seePlan" />
              </Link>
            )}
          </div>
        )}

        <div className="flex flex-wrap gap-3">
          <Link
            to="/mais/construtor/modelos"
            data-tour="builder-templates"
            className={`${buttonBase} border border-primary text-primary`}
          >
            <FormattedMessage id="builder.hub.openTemplates" />
          </Link>
          {canEdit && (
            <button
              type="button"
              disabled={limitReached || createBoard.isPending}
              onClick={() => void handleCreateBlank()}
              className={`${buttonBase} bg-primary text-on-primary disabled:opacity-50`}
            >
              <FormattedMessage id="builder.hub.newBlank" />
            </button>
          )}
        </div>

        {statusMessage && (
          <p role="alert" aria-live="polite" className="text-sm text-danger">
            {statusMessage}
          </p>
        )}

        <section
          data-tour="builder-boards"
          aria-labelledby={activeHeadingId}
          className="flex flex-col gap-3"
        >
          <h2 id={activeHeadingId} className="text-lg font-semibold">
            <FormattedMessage id="builder.hub.activeHeading" />
          </h2>

          {boardsQuery.isLoading && (
            <p role="status" className="text-sm text-text-muted">
              <FormattedMessage id="common.loading" />
            </p>
          )}

          {boardsQuery.isError && (
            <p role="alert" className="text-sm text-danger">
              <FormattedMessage id="builder.hub.loadFailed" />
            </p>
          )}

          {!boardsQuery.isLoading && !boardsQuery.isError && activeBoards.length === 0 && (
            <p className="rounded-field border border-text-muted/30 bg-surface p-4 text-sm text-text-muted">
              <FormattedMessage id="builder.hub.empty" />
            </p>
          )}

          <ul className="flex flex-col gap-3">
            {activeBoards.map((board) => (
              <li
                key={board.id}
                className="flex flex-col gap-3 rounded-field border border-text-muted/30 bg-surface p-4"
              >
                <div className="flex flex-col gap-1">
                  <Link
                    to={`/mais/construtor/${board.id}`}
                    className={`text-base font-semibold text-primary underline-offset-2 hover:underline ${focus}`}
                  >
                    {board.title}
                  </Link>
                  {board.description && (
                    <p className="text-sm text-text-muted">{board.description}</p>
                  )}
                  <p className="text-xs text-text-muted">
                    <FormattedMessage
                      id="builder.hub.meta"
                      values={{
                        variables: board.variableCount,
                        tables: board.tableCount,
                        summaries: board.summaryCount,
                      }}
                    />
                  </p>
                  {board.hasErrors && (
                    <p className="text-xs font-medium text-danger">
                      <FormattedMessage id="builder.hub.hasErrors" />
                    </p>
                  )}
                </div>

                <div className="flex flex-wrap gap-2">
                  <Link
                    to={`/mais/construtor/${board.id}`}
                    className={`${buttonBase} border border-primary text-primary`}
                  >
                    <FormattedMessage id="builder.hub.open" />
                  </Link>
                  {canEdit && (
                    <>
                      <button
                        type="button"
                        disabled={limitReached || duplicateBoard.isPending}
                        onClick={() => void handleDuplicate(board.id)}
                        className={`${buttonBase} border border-text-muted/40 text-text disabled:opacity-50`}
                      >
                        <FormattedMessage id="builder.hub.duplicate" />
                      </button>
                      <button
                        type="button"
                        disabled={archiveBoard.isPending}
                        onClick={() => archiveBoard.mutate(board.id)}
                        className={`${buttonBase} border border-text-muted/40 text-text disabled:opacity-50`}
                      >
                        <FormattedMessage id="builder.hub.archive" />
                      </button>
                      <button
                        type="button"
                        onClick={() => setPendingDelete(board)}
                        className={`${buttonBase} border border-danger/50 text-danger`}
                      >
                        <FormattedMessage id="builder.hub.delete" />
                      </button>
                    </>
                  )}
                </div>
              </li>
            ))}
          </ul>
        </section>

        {archivedBoards.length > 0 && (
          <details className="rounded-field border border-text-muted/30 bg-surface p-4">
            <summary
              id={archivedHeadingId}
              className={`cursor-pointer text-base font-semibold ${focus}`}
            >
              <FormattedMessage id="builder.hub.archivedHeading" /> ({archivedBoards.length})
            </summary>
            <ul className="mt-3 flex flex-col gap-3">
              {archivedBoards.map((board) => (
                <li
                  key={board.id}
                  className="flex flex-col gap-2 rounded-field border border-text-muted/20 p-3"
                >
                  <Link
                    to={`/mais/construtor/${board.id}`}
                    className={`font-medium text-primary ${focus}`}
                  >
                    {board.title}
                  </Link>
                  {canEdit && (
                    <div className="flex flex-wrap gap-2">
                      <button
                        type="button"
                        disabled={limitReached || unarchiveBoard.isPending}
                        onClick={() => unarchiveBoard.mutate(board.id)}
                        className={`${buttonBase} border border-primary text-primary disabled:opacity-50`}
                      >
                        <FormattedMessage id="builder.hub.unarchive" />
                      </button>
                      <button
                        type="button"
                        onClick={() => setPendingDelete(board)}
                        className={`${buttonBase} border border-danger/50 text-danger`}
                      >
                        <FormattedMessage id="builder.hub.delete" />
                      </button>
                    </div>
                  )}
                </li>
              ))}
            </ul>
          </details>
        )}

        <section
          data-tour="builder-formulas"
          className="rounded-field border border-text-muted/30 bg-surface p-4 text-sm"
        >
          <h2 className="font-semibold">
            <FormattedMessage id="builder.hub.formulasHintTitle" />
          </h2>
          <p className="mt-1 text-text-muted">
            <FormattedMessage id="builder.hub.formulasHintBody" />
          </p>
        </section>
      </main>

      <ConfirmDialog
        open={pendingDelete !== null}
        title={<FormattedMessage id="builder.hub.deleteTitle" />}
        body={<FormattedMessage id="builder.hub.deleteBody" />}
        confirmLabel={<FormattedMessage id="builder.hub.deleteConfirm" />}
        cancelLabel={<FormattedMessage id="builder.hub.cancel" />}
        confirmDisabled={deleteBoard.isPending}
        onConfirm={() => void handleConfirmDelete()}
        onCancel={() => setPendingDelete(null)}
      />
    </>
  )
}
