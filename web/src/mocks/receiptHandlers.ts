import { http, HttpResponse } from 'msw'
import type { MeWorkspace } from '@/shared/api'
import type { components } from '@/shared/api/schema'
import { FAKE_OSM_MARKETS, type MockFamilyMarket, type MockMarkets, type MockProduct } from './data'

type Schemas = components['schemas']

const UF_BY_CODE: Record<string, string> = {
  '11': 'RO', '12': 'AC', '13': 'AM', '14': 'RR', '15': 'PA', '16': 'AP', '17': 'TO',
  '21': 'MA', '22': 'PI', '23': 'CE', '24': 'RN', '25': 'PB', '26': 'PE', '27': 'AL',
  '28': 'SE', '29': 'BA', '31': 'MG', '32': 'ES', '33': 'RJ', '35': 'SP', '41': 'PR',
  '42': 'SC', '43': 'RS', '50': 'MS', '51': 'MT', '52': 'GO', '53': 'DF',
} // prettier-ignore

const MAX_V2_P = 300

const cleanKey = (value: unknown) =>
  typeof value === 'string' ? value.replace(/[\s.]/g, '').toUpperCase() : undefined

/** Matches ReceiptLookupService.acceptsP: missing/null version is rejected, v0/v1 take no p, v2/v3 check shape and env=1. */
function acceptsP(chave: string, version: unknown, p: unknown): boolean {
  if (typeof version !== 'number' || !Number.isInteger(version)) return false
  const pText = p === undefined || p === null ? null : typeof p === 'string' ? p : Symbol()
  if (typeof pText === 'symbol') return false
  switch (version) {
    case 0:
    case 1:
      return pText === null
    case 2:
      return pText !== null && pText.length <= MAX_V2_P && pText.startsWith(`${chave}|2|1|`)
    case 3:
      return pText === `${chave}|3|1`
    default:
      return false
  }
}

function findMarketByCnpj(state: MockMarkets, cnpj: string): Schemas['LookupMarket'] | null {
  const family = state.family.find((row) => row.cnpj === cnpj)
  if (family) {
    return {
      ref: family.id,
      familyId: family.id,
      name: family.name,
      kind: family.kind,
      status: family.archived ? 'ARCHIVED' : 'ACTIVE',
    }
  }
  const osmEntry = Object.entries(state.osmCnpjs ?? {}).find(([, value]) => value === cnpj)
  if (!osmEntry) return null
  const [ref] = osmEntry
  const osm = FAKE_OSM_MARKETS.find((each) => each.ref === ref)
  return {
    ref,
    familyId: `00000000-0000-4000-8000-${ref.replace(/\D/g, '').padStart(12, '0').slice(-12)}`,
    name: osm?.name ?? null,
    kind: osm?.kind ?? null,
    status: state.archivedOsm.includes(ref) ? 'ARCHIVED' : osm ? 'ACTIVE' : 'LEFT_OSM',
  }
}

function cnpjOfMarket(state: MockMarkets, ref: string): string | null {
  const family = state.family.find((row) => row.id === ref)
  if (family) return family.cnpj ?? null
  return state.osmCnpjs?.[ref] ?? null
}

function assignCnpj(state: MockMarkets, ref: string, cnpj: string): void {
  const family = state.family.find((row) => row.id === ref)
  if (family) {
    family.cnpj = cnpj
    return
  }
  state.osmCnpjs ??= {}
  state.osmCnpjs[ref] = cnpj
}

export interface ReceiptRouteDeps {
  url: (path: string) => string
  marketsGuard: (ws: string, write: boolean) => MeWorkspace | Response
  readJson: (request: Request) => Promise<unknown>
  problem: (status: number, code: string, detail: string) => Response
  malformed: () => Response
  invalid: (errors: { field: string; code: string }[]) => Response
  notFound: () => Response
  owned: (ws: string) => MockMarkets
  card: (ws: string, ref: string) => Schemas['MarketCardView'] | undefined
  allProducts: (ws: string) => MockProduct[]
  units: unknown[]
  marketKinds: unknown[]
}

export function createReceiptHandlers(deps: ReceiptRouteDeps) {
  const keyInvalid = () =>
    deps.problem(
      422,
      'receipt.key_invalid',
      'Esta chave não parece de uma nota fiscal de consumidor válida.',
    )
  const duplicate = () => deps.problem(409, 'receipt.duplicate', 'Esta nota já foi registrada.')

  return [
    http.post<{ ws: string }>(
      deps.url('/v1/workspaces/:ws/markets/receipts/lookup'),
      async ({ request, params }) => {
        const workspace = deps.marketsGuard(params.ws, true)
        if (workspace instanceof Response) return workspace
        const body = (await deps.readJson(request)) as
          { chave?: unknown; version?: unknown; p?: unknown } | undefined
        if (!body) return deps.malformed()
        const chave = cleanKey(body.chave)
        const uf = chave === undefined ? undefined : UF_BY_CODE[chave.slice(0, 2)]
        if (chave?.length !== 44 || uf === undefined) return keyInvalid()
        const state = deps.owned(workspace.id)
        if ((state.receipts ?? []).includes(chave)) return duplicate()
        if (!acceptsP(chave, body.version, body.p)) return keyInvalid()
        const cnpj = chave.slice(6, 20)
        return HttpResponse.json({
          mode: 'MANUAL',
          uf,
          issuedMonth: `20${chave.slice(2, 4)}-${chave.slice(4, 6)}`,
          market: findMarketByCnpj(state, cnpj),
          items: [],
        })
      },
    ),

    http.post<{ ws: string }>(
      deps.url('/v1/workspaces/:ws/markets/receipts'),
      async ({ request, params }) => {
        const workspace = deps.marketsGuard(params.ws, true)
        if (workspace instanceof Response) return workspace
        const body = (await deps.readJson(request)) as
          | {
              chave?: unknown
              version?: unknown
              p?: unknown
              issuedOn?: unknown
              market?: { ref?: unknown } | null
              newMarket?: { name?: unknown; kind?: unknown } | null
              items?: unknown
            }
          | undefined
        if (!body) return deps.malformed()
        const chave = cleanKey(body.chave)
        const uf = chave === undefined ? undefined : UF_BY_CODE[chave.slice(0, 2)]
        if (chave?.length !== 44 || uf === undefined) return keyInvalid()
        const state = deps.owned(workspace.id)
        state.receipts ??= []
        if (state.receipts.includes(chave)) return duplicate()
        if (!acceptsP(chave, body.version, body.p)) return keyInvalid()
        if (typeof body.issuedOn !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(body.issuedOn)) {
          return deps.invalid([{ field: 'issuedOn', code: 'invalid' }])
        }
        if (!body.market === !body.newMarket) {
          return deps.problem(
            422,
            'receipt.market_required',
            'Escolha o mercado da nota ou informe um novo.',
          )
        }
        const items = Array.isArray(body.items) ? (body.items as Record<string, unknown>[]) : []
        for (const item of items) {
          if (typeof item.unitPrice !== 'string' || !/^\d+(\.\d{1,4})?$/.test(item.unitPrice)) {
            return deps.invalid([{ field: 'items.unitPrice', code: 'invalid' }])
          }
          if (!deps.units.includes(item.unit))
            return deps.invalid([{ field: 'items.unit', code: 'invalid' }])
        }

        const cnpj = chave.slice(6, 20)
        const owner = findMarketByCnpj(state, cnpj)
        let marketRef: string
        if (body.market) {
          if (typeof body.market.ref !== 'string' || !deps.card(workspace.id, body.market.ref)) {
            return deps.notFound()
          }
          marketRef = body.market.ref
          const currentCnpj = cnpjOfMarket(state, marketRef)
          if (currentCnpj !== null && currentCnpj !== cnpj) {
            return deps.problem(
              409,
              'receipt.market_cnpj_differs',
              'Este mercado já tem outro CNPJ. Confira se é o mercado da nota.',
            )
          }
          if (currentCnpj === null && owner !== null && owner.ref !== marketRef) {
            return deps.problem(409, 'market.cnpj_taken', 'Outro mercado já usa este CNPJ.')
          }
          if (currentCnpj === null) {
            assignCnpj(state, marketRef, cnpj)
          }
        } else {
          const choice = body.newMarket as { name?: unknown; kind?: unknown }
          if (typeof choice.name !== 'string' || choice.name.trim() === '') {
            return deps.invalid([{ field: 'newMarket.name', code: 'required' }])
          }
          if (!deps.marketKinds.includes(choice.kind)) {
            return deps.invalid([{ field: 'newMarket.kind', code: 'invalid' }])
          }
          if (owner !== null) {
            return deps.problem(409, 'market.cnpj_taken', 'Outro mercado já usa este CNPJ.')
          }
          const row: MockFamilyMarket = {
            id: crypto.randomUUID(),
            name: choice.name.trim(),
            kind: choice.kind as MockFamilyMarket['kind'],
            lat: null,
            lon: null,
            archived: false,
            instagram: null,
            website: null,
            cnpj,
          }
          state.family.push(row)
          marketRef = row.id
        }

        state.products ??= []
        state.prices ??= []
        for (const item of items) {
          let productId = typeof item.productId === 'string' ? item.productId : undefined
          if (
            productId !== undefined &&
            !deps.allProducts(workspace.id).some((p) => p.id === productId)
          ) {
            return deps.invalid([{ field: 'items.productId', code: 'invalid' }])
          }
          if (productId === undefined) {
            const name = typeof item.newProductName === 'string' ? item.newProductName.trim() : ''
            if (name === '') {
              return deps.invalid([{ field: 'items.newProductName', code: 'required' }])
            }
            productId = crypto.randomUUID()
            state.products.push({
              id: productId,
              name,
              unit: item.unit as MockProduct['unit'],
              gtin: null,
            })
          }
          const [whole = '0', fraction = ''] = (item.unitPrice as string).split('.')
          state.prices.push({
            marketRef,
            productId,
            unitPrice: `${whole}.${fraction.padEnd(4, '0')}`,
            observedOn: body.issuedOn,
          })
        }
        state.receipts.push(chave)
        return HttpResponse.json(
          { receiptId: crypto.randomUUID(), marketRef, prices: items.length },
          { status: 201 },
        )
      },
    ),
  ]
}
