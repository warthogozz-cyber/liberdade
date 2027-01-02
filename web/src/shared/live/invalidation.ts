import { queryKeys } from '@/shared/api'
import { gamificationKeys } from '@/shared/api/gamification'
import { planningKeys } from '@/shared/api/planning'

const WS = ''

/** What follows `['ws', ws]` in a key. */
function after(key: readonly unknown[]): readonly string[] {
  return key.slice(queryKeys.workspace(WS).length) as readonly string[]
}

const transactions = after(queryKeys.transactions(WS, '').slice(0, 3))
const dashboard = after(queryKeys.dashboard(WS, '').slice(0, 3))
const accounts = after(queryKeys.accounts(WS))
const categories = after(queryKeys.categories(WS, 'EXPENSE').slice(0, 3))
const tags = after(queryKeys.tags(WS))
const rules = after(queryKeys.rules(WS))
const members = after(queryKeys.members(WS))
const invitations = after(queryKeys.invitations(WS))
const modules = after(queryKeys.modules(WS))
const planning = after(planningKeys.all(WS))
const budgets = after(planningKeys.budgets(WS, '').slice(0, 4))
const goals = after(planningKeys.goals(WS))
const reserve = after(planningKeys.reserve(WS))
const projection = after(planningKeys.projection(WS))
const gamification = after(gamificationKeys.all(WS))
// The prefix of `venturesKeys.all` (shared/api/ventures.ts), written out so the initial chunk does not
// take that file for one key; the live-invalidation test checks they agree.
const ventures = ['ventures'] as const
// The prefixes of `marketsKeys.list`, `.compare`, `.products` and `.prices` (shared/api/markets.ts), written out for
// the same reason; the live-invalidation test checks they agree. A list change also changes the comparison, a product
// rename or join changes both, and a quick price changes all four, so the one notice reaches all of them.
const marketsList = ['markets', 'list'] as const
const marketsCompare = ['markets', 'compare'] as const
const marketsProducts = ['markets', 'products'] as const
const marketsPrices = ['markets', 'prices'] as const

// The prefixes of `learnKeys.all` and `learnKeys.prefill` (shared/api/learn.ts), written out so
// the initial chunk does not take that file for one key; the live-invalidation test checks they agree.
const learn = ['learn'] as const
const learnPrefill = ['learn', 'prefill'] as const

// The prefixes of `builderKeys.all` and `builderKeys.bindingSources` (shared/api/builder.ts),
// written out so the initial chunk does not take that file for one key; the live-invalidation test checks they agree.
const builder = ['builder'] as const
const builderBindingSources = ['builder', 'binding-sources'] as const

const PREFIXES: Record<string, (readonly string[])[]> = {
  transaction: [
    transactions,
    dashboard,
    accounts,
    tags,
    planning,
    gamification,
    ventures,
    builderBindingSources,
  ],
  account: [accounts, transactions, dashboard, planning, gamification, builderBindingSources],
  category: [categories, transactions, dashboard, planning],
  tag: [tags, transactions],
  rule: [rules, transactions, planning],
  budget: [budgets],
  goal: [goals],
  reserve: [reserve, projection, builderBindingSources],
  members: [members, invitations, accounts],
  modules: [modules, planning, ventures, learn, builder],
  achievement: [gamification],
  venture: [ventures],
  'learn-progress': [learn],
  builder: [builder],
  'shopping-list': [marketsList, marketsCompare, marketsProducts, marketsPrices, learnPrefill],
}

/**
 * The key prefixes, after `['ws', ws]`, that an `entity` change makes stale. An entity this app does
 * not know invalidates the whole family (the empty prefix).
 */
export function invalidationPrefixes(entity: string): (readonly string[])[] {
  return PREFIXES[entity]?.map((prefix) => [...prefix]) ?? [[]]
}

/** Whether an `entity` change also makes the signed-in person's own view stale (the role in `['me']`). */
export function invalidatesMe(entity: string): boolean {
  return entity === 'members'
}
