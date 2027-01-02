import { useId, useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'
import { Link, useParams } from 'react-router'
import { useCurrentWorkspace } from '@/shared/api'
import { useLearnProgress, useMarkLessonDone, useUnmarkLessonDone } from '@/shared/api/learn'
import { PageTip } from '@/shared/help'
import { registerMessages } from '@/shared/i18n'
import { useModuleEnabled } from '@/shared/modules'
import { useOnline } from '@/shared/offline/useOnline'
import { useDocumentTitle } from '@/shared/ui'
import { Disclaimer } from '@/shared/ui/Disclaimer'
import { learnMessages } from './messages.pt-BR'
import { findTrack, type LearnInternalLink, type LearnLesson } from './tracks/catalog'

registerMessages(learnMessages)

const focus = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'

function LessonInternalShortcut({ link, isYouth }: { link: LearnInternalLink; isYouth: boolean }) {
  const planningOn = useModuleEnabled('planning')
  const marketsOn = useModuleEnabled('markets')
  const indicatorsOn = useModuleEnabled('indicators')
  const gamificationOn = useModuleEnabled('gamification')
  const venturesOn = useModuleEnabled('ventures')
  const learnOn = useModuleEnabled('learn')

  if (isYouth && link.hideForYouth) return null

  const enabledByModule: Record<string, boolean> = {
    planning: planningOn,
    markets: marketsOn,
    indicators: indicatorsOn,
    gamification: gamificationOn,
    ventures: venturesOn,
    learn: learnOn,
  }
  if (link.module !== undefined && !enabledByModule[link.module]) return null

  return (
    <Link
      to={link.to}
      className={`flex min-h-12 items-center self-start rounded-field border border-primary px-4 text-sm font-medium text-primary ${focus}`}
    >
      {link.label}
    </Link>
  )
}

function LessonCard({
  lesson,
  index,
  done,
  busy,
  isYouth,
  onToggle,
}: {
  lesson: LearnLesson
  index: number
  done: boolean
  busy: boolean
  isYouth: boolean
  onToggle: () => void
}) {
  const headingId = useId()
  return (
    <article
      aria-labelledby={headingId}
      className="flex flex-col gap-3 rounded-field border border-text-muted/30 bg-surface p-4"
    >
      <div className="flex flex-col gap-1">
        <span className="text-xs font-medium text-text-muted">{index + 1}</span>
        <h2 id={headingId} className="text-lg font-semibold">
          {lesson.title}
        </h2>
        <p className="text-sm text-text-muted">{lesson.summary}</p>
      </div>

      {lesson.paragraphs.map((paragraph, pIndex) => (
        <p key={pIndex} className="text-sm leading-relaxed text-text">
          {paragraph}
        </p>
      ))}

      <div className="flex flex-col gap-1">
        <h3 className="text-sm font-semibold">
          <FormattedMessage id="learn.tracks.checklist" />
        </h3>
        <ul className="flex list-disc flex-col gap-1 pl-5 text-sm text-text-muted">
          {lesson.checklist.map((item, cIndex) => (
            <li key={cIndex}>{item}</li>
          ))}
        </ul>
      </div>

      <div className="flex flex-wrap items-center gap-3 pt-1">
        <button
          type="button"
          aria-pressed={done}
          disabled={busy}
          onClick={onToggle}
          className={`flex min-h-12 items-center rounded-field border px-4 text-sm font-medium disabled:opacity-50 ${
            done ? 'border-primary bg-primary text-surface' : 'border-primary text-primary'
          } ${focus}`}
        >
          <FormattedMessage id={done ? 'learn.tracks.done' : 'learn.tracks.markDone'} />
        </button>
        {lesson.internalLink && (
          <LessonInternalShortcut link={lesson.internalLink} isYouth={isYouth} />
        )}
      </div>
    </article>
  )
}

/** One learning track with its 5 lessons, checklist and offline-safe progress toggle. */
export function TrackPage() {
  const intl = useIntl()
  const { slug } = useParams<{ slug: string }>()
  const track = findTrack(slug)
  useDocumentTitle(track ? track.title : intl.formatMessage({ id: 'learn.tracks.notFoundTitle' }))

  const workspace = useCurrentWorkspace()
  const workspaceId = workspace?.id ?? ''
  const isYouth = workspace?.role === 'YOUTH'
  const online = useOnline()
  const progress = useLearnProgress(workspaceId)
  const markDone = useMarkLessonDone(workspaceId)
  const unmarkDone = useUnmarkLessonDone(workspaceId)
  const [noticeId, setNoticeId] = useState<
    'learn.tracks.offlineToggle' | 'learn.tracks.toggleError' | null
  >(null)
  const [pendingLesson, setPendingLesson] = useState<string | null>(null)

  if (!track) {
    return (
      <main className="mx-auto flex max-w-lg flex-col gap-4 p-6">
        <h1 className="text-2xl font-semibold">
          <FormattedMessage id="learn.tracks.notFoundTitle" />
        </h1>
        <p className="text-text-muted">
          <FormattedMessage id="learn.tracks.notFoundBody" />
        </p>
        <Link
          to="/mais/aprender"
          className={`flex min-h-12 items-center self-start font-medium text-primary underline underline-offset-2 ${focus}`}
        >
          <FormattedMessage id="learn.backToHub" />
        </Link>
        <PageTip id="learn-track" />
      </main>
    )
  }

  const completedSlugs = new Set(
    progress.data?.tracks
      .find((item) => item.trackSlug === track.slug)
      ?.lessons.map((lesson) => lesson.lessonSlug) ?? [],
  )
  const showFixedDisclaimer = track.slug === 'renda-fixa-basico'

  function handleToggle(lessonSlug: string, currentlyDone: boolean) {
    if (!online) {
      setNoticeId('learn.tracks.offlineToggle')
      return
    }
    setNoticeId(null)
    setPendingLesson(lessonSlug)
    const mutation = currentlyDone ? unmarkDone : markDone
    mutation.mutate(
      { trackSlug: track!.slug, lessonSlug },
      {
        onError: () => {
          setNoticeId('learn.tracks.toggleError')
        },
        onSettled: () => {
          setPendingLesson((current) => (current === lessonSlug ? null : current))
        },
      },
    )
  }

  return (
    <>
      {showFixedDisclaimer && (
        <Disclaimer>{intl.formatMessage({ id: 'learn.disclaimer' })}</Disclaimer>
      )}
      <main className="mx-auto flex max-w-lg flex-col gap-6 p-6">
        <Link
          to="/mais/aprender"
          className={`flex min-h-12 items-center self-start text-sm font-medium text-primary underline underline-offset-2 ${focus}`}
        >
          <FormattedMessage id="learn.backToHub" />
        </Link>

        <header className="flex flex-col gap-2">
          <h1 className="text-2xl font-semibold">{track.title}</h1>
          <p className="text-text-muted">{track.summary}</p>
          <p className="text-sm font-medium text-text-muted">
            <FormattedMessage
              id="learn.progress.track"
              values={{ completed: completedSlugs.size, total: track.lessons.length }}
            />
          </p>
        </header>

        {noticeId !== null && (
          <p
            role="status"
            className="rounded-field border border-text-muted/30 bg-surface px-4 py-3 text-sm text-text"
          >
            <FormattedMessage id={noticeId} />
          </p>
        )}

        <div className="flex flex-col gap-4">
          {track.lessons.map((lesson, index) => {
            const done = completedSlugs.has(lesson.slug)
            return (
              <LessonCard
                key={lesson.slug}
                lesson={lesson}
                index={index}
                done={done}
                busy={pendingLesson === lesson.slug}
                isYouth={isYouth}
                onToggle={() => handleToggle(lesson.slug, done)}
              />
            )
          })}
        </div>

        {!showFixedDisclaimer && (
          <footer className="border-t border-text-muted/20 pt-4 text-xs text-text-muted">
            <FormattedMessage id="learn.footerNote" />
          </footer>
        )}
      </main>
      <PageTip id="learn-track" />
    </>
  )
}
