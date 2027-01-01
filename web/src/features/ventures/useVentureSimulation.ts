import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import {
  simulateVenture,
  venturesKeys,
  type CostMode,
  type PeriodKind,
  type RecipeLineInput,
  type RecipePer,
  type SimulationRequest,
  type SupplyInput,
  type SupplyKind,
  type SupplyUnit,
  type VentureFigures,
  type VentureType,
} from '@/shared/api/ventures'
import { centsToApi, parseTypedAmount } from '@/shared/money'
import { useOnline } from '@/shared/offline'
import { parsePercent1, parseQuantity } from './supplyUnits'

/** How long the draft must stay still before the figures are asked for. */
export const SIMULATION_DELAY_MS = 400
/** Planned sales go from 0 to a million (Global Constraints). */
export const MAX_PLANNED_UNITS = 1_000_000
export const MAX_SUPPLIES = 60
export const MAX_RECIPE_LINES = 30
export const MAX_YIELD = 10_000
export const MAX_MINUTES = 10_000

/** A cost row as the person typed it. `key` identifies the row on screen; `id` is the saved item's. */
export interface DraftCost {
  key: string
  id: string | null
  name: string
  amount: string
  isExample: boolean
}

/** A supply row as typed. `key` links recipe lines before the supply has a server id. */
export interface DraftSupply {
  key: string
  id: string | null
  name: string
  kind: SupplyKind
  unit: SupplyUnit
  packageQuantity: string
  packagePrice: string
}

/** A recipe line as typed, referencing its supply by the draft's `supplyKey`. */
export interface DraftRecipeLine {
  key: string
  id: string | null
  supplyKey: string
  quantity: string
  per: RecipePer
}

export interface DraftProduct {
  key: string
  id: string | null
  name: string
  unitPrice: string
  unitVariableCost: string
  plannedUnits: string
  isExample: boolean
  costMode: CostMode
  recipeYield: string
  lossPercent: string
  labourMinutes: string
  salesCount: number
  recipeLines: DraftRecipeLine[]
}

/** The whole project as typed: texts, not numbers, so a half-typed value stays as it is. */
export interface VentureDraft {
  name: string
  type: VentureType
  startedOn: string | null
  periodKind: PeriodKind
  seasonStartsOn: string
  seasonEndsOn: string
  hourlyRate: string
  cardFeePercent: string
  targetMarginPercent: string
  supplies: DraftSupply[]
  initialItems: DraftCost[]
  fixedItems: DraftCost[]
  products: DraftProduct[]
}

/** A typed amount in cents: a positive one, or zero, which `parseTypedAmount` leaves out. */
export function parseAmount(text: string): bigint | undefined {
  const clean = text.trim()
  if (/^0+(,0{1,2})?$/.test(clean)) return 0n
  return parseTypedAmount(clean)
}

/** Planned units as a whole number from 0 to a million, or undefined. */
export function parseUnits(text: string): number | undefined {
  const clean = text.trim()
  if (!/^\d{1,7}$/.test(clean)) return undefined
  const units = Number(clean)
  return units <= MAX_PLANNED_UNITS ? units : undefined
}

/** A whole number inside [min, max], or undefined. */
export function parseWhole(text: string, min: number, max: number): number | undefined {
  const clean = text.trim()
  if (!/^\d{1,6}$/.test(clean)) return undefined
  const value = Number(clean)
  return value >= min && value <= max ? value : undefined
}

function apiAmount(text: string): string | undefined {
  const cents = parseAmount(text)
  return cents === undefined ? undefined : centsToApi(cents)
}

/**
 * Translates readable supplies into the API list and a map from each draft `supply.key` to its
 * index in that list (Decision D1). Unreadable supplies are skipped so partial typing never fails.
 */
export function buildSuppliesPayload(supplies: readonly DraftSupply[]): {
  payload: SupplyInput[]
  indexByKey: Map<string, number>
} {
  const payload: SupplyInput[] = []
  const indexByKey = new Map<string, number>()
  for (const supply of supplies) {
    const packageQuantity = parseQuantity(supply.packageQuantity)
    const priceCents = parseAmount(supply.packagePrice)
    if (packageQuantity === undefined || priceCents === undefined || priceCents === 0n) continue
    indexByKey.set(supply.key, payload.length)
    payload.push({
      id: supply.id,
      name: supply.name.trim(),
      kind: supply.kind,
      unit: supply.unit,
      packageQuantity,
      packagePrice: centsToApi(priceCents),
    })
  }
  return { payload, indexByKey }
}

/**
 * Translates a product's draft recipe lines into API lines pointing by `supplyIndex`. Lines whose
 * supply is missing/unreadable or whose quantity does not parse are dropped.
 */
export function buildRecipeLinesPayload(
  lines: readonly DraftRecipeLine[],
  indexByKey: ReadonlyMap<string, number>,
): RecipeLineInput[] {
  return lines.flatMap((line) => {
    const supplyIndex = indexByKey.get(line.supplyKey)
    const quantity = parseQuantity(line.quantity)
    if (supplyIndex === undefined || quantity === undefined) return []
    return [{ id: line.id, supplyIndex, quantity, per: line.per }]
  })
}

/**
 * The simulation request for a draft: names are left out (they never change the figures) and so is
 * every row whose number does not read yet, so a half-typed value does not break the preview.
 */
export function buildSimulationRequest(draft: VentureDraft): SimulationRequest {
  const costs = (rows: readonly DraftCost[]) =>
    rows.flatMap((row) => {
      const amount = apiAmount(row.amount)
      return amount === undefined || parseAmount(row.amount) === 0n ? [] : [{ amount }]
    })
  const { payload: supplies, indexByKey } = buildSuppliesPayload(draft.supplies)
  const hourlyRate = apiAmount(draft.hourlyRate) ?? '0.00'
  const cardFeePercent = parsePercent1(draft.cardFeePercent, 20) ?? '0.0'
  const targetMarginPercent = parsePercent1(draft.targetMarginPercent, 90) ?? '50.0'

  return {
    periodKind: draft.periodKind,
    initialItems: costs(draft.initialItems),
    fixedItems: costs(draft.fixedItems),
    hourlyRate,
    cardFeePercent,
    targetMarginPercent,
    supplies,
    products: draft.products.flatMap<SimulationRequest['products'][number]>((product) => {
      const unitPrice = apiAmount(product.unitPrice)
      const plannedUnits = parseUnits(product.plannedUnits)
      if (
        unitPrice === undefined ||
        parseAmount(product.unitPrice) === 0n ||
        plannedUnits === undefined
      ) {
        return []
      }
      if (product.costMode === 'RECIPE') {
        const recipeYield = parseWhole(product.recipeYield, 1, MAX_YIELD)
        const lossPercent = parsePercent1(product.lossPercent, 50)
        const labourMinutes = parseWhole(product.labourMinutes, 0, MAX_MINUTES)
        const recipeLines = buildRecipeLinesPayload(product.recipeLines, indexByKey)
        if (
          recipeYield === undefined ||
          lossPercent === undefined ||
          labourMinutes === undefined ||
          recipeLines.length === 0
        ) {
          return []
        }
        return [
          {
            costMode: 'RECIPE' as const,
            unitVariableCost: null,
            unitPrice,
            plannedUnits,
            plannedUnitsMonth: undefined as unknown as null,
            recipeYield,
            lossPercent,
            labourMinutes,
            recipeLines,
          },
        ]
      }
      const unitVariableCost = apiAmount(product.unitVariableCost)
      if (unitVariableCost === undefined) return []
      return [
        {
          costMode: 'MANUAL' as const,
          unitVariableCost,
          unitPrice,
          plannedUnits,
          plannedUnitsMonth: undefined as unknown as null,
          recipeYield: null,
          lossPercent: null,
          labourMinutes: null,
          recipeLines: null,
        },
      ]
    }),
  }
}

/**
 * The live figures of the draft. It asks the API 400 ms after the last change, the last request
 * wins and the previous figures stay on screen meanwhile. Offline it asks nothing: the screen says
 * to connect.
 */
export function useVentureSimulation(
  ws: string,
  draft: VentureDraft,
): { figures?: VentureFigures; offline: boolean; pending: boolean; error: boolean } {
  const online = useOnline()
  const request = buildSimulationRequest(draft)
  const key = JSON.stringify(request)
  const [settled, setSettled] = useState({ key, request })

  useEffect(() => {
    if (key === settled.key) return
    const timer = setTimeout(
      () => setSettled({ key, request: JSON.parse(key) as SimulationRequest }),
      SIMULATION_DELAY_MS,
    )
    return () => clearTimeout(timer)
  }, [key, settled.key])

  const query = useQuery({
    queryKey: venturesKeys.simulation(ws, settled.request),
    queryFn: () => simulateVenture(ws, settled.request),
    enabled: online && ws !== '',
    placeholderData: keepPreviousData,
    meta: { persist: false },
  })

  return {
    ...(query.data !== undefined ? { figures: query.data } : {}),
    offline: !online,
    error: query.isError,
    pending: key !== settled.key || query.isFetching,
  }
}
