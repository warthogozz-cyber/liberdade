import { lazy, Suspense } from 'react'
import { FormattedMessage } from 'react-intl'
import { useRoutes, type RouteObject } from 'react-router'
import { registerMessages } from '@/shared/i18n'
import { builderMessages } from './messages.pt-BR'

registerMessages(builderMessages)

const BuilderHubPage = lazy(() =>
  import('./BuilderHubPage').then((m) => ({ default: m.BuilderHubPage })),
)
const BuilderTemplatesPage = lazy(() =>
  import('./BuilderTemplatesPage').then((m) => ({ default: m.BuilderTemplatesPage })),
)
const BoardPage = lazy(() => import('./BoardPage').then((m) => ({ default: m.BoardPage })))

function Loading() {
  return (
    <main className="flex min-h-screen items-center justify-center p-6">
      <p role="status">
        <FormattedMessage id="common.loading" />
      </p>
    </main>
  )
}

const builderRoutes: RouteObject[] = [
  { index: true, element: <BuilderHubPage /> },
  { path: 'modelos', element: <BuilderTemplatesPage /> },
  { path: ':id', element: <BoardPage /> },
]

/** The inner paths of the Construtor screens (the hub is the index, with no path). */
// eslint-disable-next-line react-refresh/only-export-components
export const builderRoutePaths: readonly string[] = builderRoutes.flatMap((route) =>
  route.path === undefined ? [] : [route.path],
)

/** The Construtor screens under `/mais/construtor`, hidden from YOUTH via `NoYouthRoute`. */
export function BuilderRoutes() {
  const screen = useRoutes(builderRoutes)
  return <Suspense fallback={<Loading />}>{screen}</Suspense>
}
