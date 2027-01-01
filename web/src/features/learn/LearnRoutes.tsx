import { lazy, Suspense } from 'react'
import { FormattedMessage } from 'react-intl'
import { useRoutes, type RouteObject } from 'react-router'
import { registerMessages } from '@/shared/i18n'
import { learnMessages } from './messages.pt-BR'

registerMessages(learnMessages)

// One lazy module for every learn screen, so the app's own routes carry a single stub. Each screen
// loads as its own chunk on demand.
const LearnHubPage = lazy(() =>
  import('./LearnHubPage').then((m) => ({ default: m.LearnHubPage })),
)
const TrackPage = lazy(() => import('./TrackPage').then((m) => ({ default: m.TrackPage })))
const SimulatorsHubPage = lazy(() =>
  import('./SimulatorsHubPage').then((m) => ({ default: m.SimulatorsHubPage })),
)
const SimulatorPlaceholderPage = lazy(() =>
  import('./SimulatorPlaceholderPage').then((m) => ({ default: m.SimulatorPlaceholderPage })),
)
const ReferencesPage = lazy(() =>
  import('./ReferencesPage').then((m) => ({ default: m.ReferencesPage })),
)
const GlossaryPage = lazy(() =>
  import('./GlossaryPage').then((m) => ({ default: m.GlossaryPage })),
)

function Loading() {
  return (
    <main className="flex min-h-screen items-center justify-center p-6">
      <p role="status">
        <FormattedMessage id="common.loading" />
      </p>
    </main>
  )
}

// The single list of screens: `learnRoutePaths` reads it, so the help coverage test and the
// router never diverge.
const learnRoutes: RouteObject[] = [
  { index: true, element: <LearnHubPage /> },
  { path: 'trilhas/:slug', element: <TrackPage /> },
  { path: 'simuladores', element: <SimulatorsHubPage /> },
  { path: 'simuladores/:kind', element: <SimulatorPlaceholderPage /> },
  { path: 'referencias', element: <ReferencesPage /> },
  { path: 'glossario', element: <GlossaryPage /> },
]

/** The inner paths of the Central "Aprender" screens (the hub is the index, with no path). */
// Not a component, but it must sit beside the routes it reads (same pattern as VenturesRoutes).
// eslint-disable-next-line react-refresh/only-export-components
export const learnRoutePaths: readonly string[] = learnRoutes.flatMap((route) =>
  route.path === undefined ? [] : [route.path],
)

/** The learn screens under `/mais/aprender`, open to all four roles when the module is enabled. */
export function LearnRoutes() {
  // `useRoutes`, not `<Routes>`: it keeps the router's route-element helpers out of the first load.
  const screen = useRoutes(learnRoutes)
  return <Suspense fallback={<Loading />}>{screen}</Suspense>
}
