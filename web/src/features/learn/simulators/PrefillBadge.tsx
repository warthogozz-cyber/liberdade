import { FormattedMessage } from 'react-intl'
import { SourceStamp } from '@/shared/ui/SourceStamp'

export interface BcbStamp {
  sourceName: string
  sourceUrl?: string | null
  updatedAt: string | null
  stale: boolean
}

export type PrefillSource =
  | { kind: 'bcb'; stamp: BcbStamp }
  | { kind: 'planning' }
  | { kind: 'personalInflation'; windowLabel: string }
  | { kind: 'user' }
  | { kind: 'none' }

interface PrefillBadgeProps {
  source: PrefillSource
}

/**
 * Displays the origin of a simulator field: BCB SourceStamp (with stale badge when outdated),
 * planning origin, personal inflation origin, or "valor informado por você" after editing.
 */
export function PrefillBadge({ source }: PrefillBadgeProps) {
  if (source.kind === 'none') return null

  if (source.kind === 'bcb') {
    return (
      <SourceStamp
        source={source.stamp.sourceName}
        url={source.stamp.sourceUrl ?? null}
        updatedAt={source.stamp.updatedAt}
        stale={source.stamp.stale}
      />
    )
  }

  if (source.kind === 'planning') {
    return (
      <p className="text-sm text-text-muted">
        <FormattedMessage id="learn.sim.prefill.planning" />
      </p>
    )
  }

  if (source.kind === 'personalInflation') {
    const window = source.windowLabel === '12m' ? '12 meses' : source.windowLabel
    return (
      <p className="text-sm text-text-muted">
        <FormattedMessage id="learn.sim.prefill.personalInflation" values={{ window }} />
      </p>
    )
  }

  return (
    <p className="text-sm text-text-muted">
      <FormattedMessage id="learn.sim.prefill.user" />
    </p>
  )
}
