import { useId } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'
import { Link } from 'react-router'
import { useCurrentWorkspace } from '@/shared/api'
import { useLearnProgress } from '@/shared/api/learn'
import { PageTour } from '@/shared/help'
import { registerMessages } from '@/shared/i18n'
import { useDocumentTitle } from '@/shared/ui'
import { Disclaimer } from '@/shared/ui/Disclaimer'
import { learnMessages } from './messages.pt-BR'
import { LEARN_TRACKS, type LearnTrack } from './tracks/catalog'

registerMessages(learnMessages)

const focus = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'

function orderTracks(tracks: readonly LearnTrack[], isYouth: boolean): readonly LearnTrack[] {
  if (!isYouth) return tracks
  const featured = tracks.find((track) => track.slug === 'mesada-e-jovens')
  if (!featured) return tracks
  return [featured, ...tracks.filter((track) => track.slug !== 'mesada-e-jovens')]
}

/** Hub screen of Central "Aprender" (`/mais/aprender`). */
export function LearnHubPage() {
  const intl = useIntl()
  const title = intl.formatMessage({ id: 'learn.title' })
  useDocumentTitle(title)
  const workspace = useCurrentWorkspace()
  const isYouth = workspace?.role === 'YOUTH'
  const progress = useLearnProgress(workspace?.id ?? '')
  const tracksHeadingId = useId()
  const orderedTracks = orderTracks(LEARN_TRACKS, isYouth)

  const totalLessons =
    progress.data?.totalLessons ?? LEARN_TRACKS.reduce((sum, track) => sum + track.lessons.length, 0)
  const totalCompleted = progress.data?.totalCompleted ?? 0

  return (
    <>
      <Disclaimer>{intl.formatMessage({ id: 'learn.disclaimer' })}</Disclaimer>
      <main className="mx-auto flex max-w-lg flex-col gap-6 p-6">
        <header className="flex flex-col gap-2">
          <h1 className="text-2xl font-semibold">{title}</h1>
          <p className="text-sm text-text-muted" role="status">
            {progress.isLoading ? (
              <FormattedMessage id="learn.progress.loading" />
            ) : (
              <FormattedMessage
                id="learn.progress.summary"
                values={{ completed: totalCompleted, total: totalLessons }}
              />
            )}
          </p>
        </header>

        <section
          data-tour="learn-tracks"
          aria-labelledby={tracksHeadingId}
          className="flex flex-col gap-3"
        >
          <h2 id={tracksHeadingId} className="text-lg font-semibold">
            <FormattedMessage id="learn.tracks.heading" />
          </h2>
          <div className="flex flex-col gap-3">
            {orderedTracks.map((track) => {
              const trackProgress = progress.data?.tracks.find((each) => each.trackSlug === track.slug)
              const completed = trackProgress?.completedCount ?? 0
              const total = trackProgress?.totalLessons ?? track.lessons.length
              const featured = isYouth && track.slug === 'mesada-e-jovens'
              return (
                <Link
                  key={track.slug}
                  to={`/mais/aprender/trilhas/${track.slug}`}
                  className={`flex min-h-12 flex-col gap-1 rounded-field border border-text-muted/30 bg-surface p-4 text-text ${focus}`}
                >
                  {featured && (
                    <span className="self-start rounded-full border border-primary px-2 py-0.5 text-xs font-medium text-primary">
                      <FormattedMessage id="learn.tracks.featuredYouth" />
                    </span>
                  )}
                  <h3 className="text-base font-semibold text-primary">{track.title}</h3>
                  <p className="text-sm text-text-muted">{track.summary}</p>
                  <p className="text-xs font-medium text-text-muted">
                    {trackProgress?.completed ? (
                      <FormattedMessage id="learn.progress.trackDone" />
                    ) : (
                      <FormattedMessage
                        id="learn.progress.track"
                        values={{ completed, total }}
                      />
                    )}
                  </p>
                </Link>
              )
            })}
          </div>
        </section>

        <div data-tour="learn-simulators" className="flex flex-col gap-3">
          <Link
            to="/mais/aprender/simuladores"
            className={`flex min-h-12 flex-col gap-1 rounded-field border border-primary p-4 text-text ${focus}`}
          >
            <span className="text-base font-semibold text-primary">
              <FormattedMessage id="learn.hub.simulators.title" />
            </span>
            <span className="text-sm text-text-muted">
              <FormattedMessage id="learn.hub.simulators.body" />
            </span>
          </Link>
        </div>

        <div data-tour="learn-references" className="flex flex-col gap-3">
          <Link
            to="/mais/aprender/referencias"
            className={`flex min-h-12 flex-col gap-1 rounded-field border border-text-muted/30 p-4 text-text ${focus}`}
          >
            <span className="text-base font-semibold text-primary">
              <FormattedMessage id="learn.hub.references.title" />
            </span>
            <span className="text-sm text-text-muted">
              <FormattedMessage id="learn.hub.references.body" />
            </span>
          </Link>
          <Link
            to="/mais/aprender/glossario"
            className={`flex min-h-12 flex-col gap-1 rounded-field border border-text-muted/30 p-4 text-text ${focus}`}
          >
            <span className="text-base font-semibold text-primary">
              <FormattedMessage id="learn.hub.glossary.title" />
            </span>
            <span className="text-sm text-text-muted">
              <FormattedMessage id="learn.hub.glossary.body" />
            </span>
          </Link>
        </div>
      </main>
      <PageTour id="learn" />
    </>
  )
}
