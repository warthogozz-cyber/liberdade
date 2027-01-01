import { act, cleanup, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { afterEach, describe, expect, it } from 'vitest'
import { prdExampleFigures, seedMockFamily, seedVentureFixture } from '@/mocks/data'
import { server } from '@/mocks/server'
import { API_URL } from '@/shared/api'
import { renderHookWithProviders } from '@/shared/testing'
import {
  buildSimulationRequest,
  useVentureSimulation,
  type VentureDraft,
} from './useVentureSimulation'

const URL = `${API_URL}/v1/workspaces/:ws/ventures/simulation`

function draft(units: string, overrides: Partial<VentureDraft> = {}): VentureDraft {
  return {
    name: 'Doces',
    type: 'FOOD',
    startedOn: null,
    periodKind: 'MONTHLY',
    seasonStartsOn: '',
    seasonEndsOn: '',
    hourlyRate: '0,00',
    cardFeePercent: '0',
    targetMarginPercent: '50',
    supplies: [],
    initialItems: [{ key: 'i1', id: null, name: 'Forma', amount: '600,00', isExample: false }],
    fixedItems: [{ key: 'f1', id: null, name: 'Gás', amount: '60,00', isExample: false }],
    products: [
      {
        key: 'p1',
        id: null,
        name: 'Brigadeiro',
        unitPrice: '4,50',
        unitVariableCost: '1,80',
        plannedUnits: units,
        isExample: false,
        costMode: 'MANUAL',
        recipeYield: '',
        lossPercent: '5',
        labourMinutes: '0',
        salesCount: 0,
        recipeLines: [],
      },
    ],
    ...overrides,
  }
}

function setup() {
  const workspace = seedMockFamily()
  seedVentureFixture(workspace)
  return workspace.id
}

afterEach(() => {
  cleanup()
})

// Real timers: fake ones starve MSW and `waitFor`. The margins are wide enough not to flake.
async function advance(ms: number) {
  await act(async () => {
    await new Promise((resolve) => setTimeout(resolve, ms))
  })
}

describe('useVentureSimulation', () => {
  it('buildsSupplyIndexFromTheDraftKeys', () => {
    const base = draft('10', {
      supplies: [
        {
          key: 's1',
          id: null,
          name: 'Manteiga',
          kind: 'INGREDIENT',
          unit: 'G',
          packageQuantity: '500',
          packagePrice: '29,90',
        },
        {
          key: 's2',
          id: null,
          name: 'Forma',
          kind: 'PACKAGING',
          unit: 'UN',
          packageQuantity: '25',
          packagePrice: '24,00',
        },
      ],
      products: [
        {
          key: 'p1',
          id: null,
          name: 'Chocotone',
          unitPrice: '29,90',
          unitVariableCost: '0,00',
          plannedUnits: '10',
          isExample: false,
          costMode: 'RECIPE',
          recipeYield: '4',
          lossPercent: '5',
          labourMinutes: '45',
          salesCount: 0,
          recipeLines: [{ key: 'l1', id: null, supplyKey: 's2', quantity: '1', per: 'UNIT' }],
        },
      ],
    })

    expect(buildSimulationRequest(base).products[0]?.recipeLines?.[0]?.supplyIndex).toBe(1)

    const withUnreadableFirst = {
      ...base,
      supplies: [{ ...base.supplies[0]!, packagePrice: 'abc' }, base.supplies[1]!],
    }
    expect(
      buildSimulationRequest(withUnreadableFirst).products[0]?.recipeLines?.[0]?.supplyIndex,
    ).toBe(0)
  })

  it('leavesOutZeroAmountsAndZeroPrices', () => {
    const base = draft('300')
    const request = buildSimulationRequest({
      ...base,
      initialItems: [
        ...base.initialItems,
        { key: 'i2', id: null, name: 'Zero', amount: '0,00', isExample: false },
      ],
      fixedItems: [
        ...base.fixedItems,
        { key: 'f2', id: null, name: 'Zero', amount: '0', isExample: false },
      ],
      products: [
        ...base.products,
        { ...base.products[0]!, key: 'p2', unitPrice: '0,00' },
        { ...base.products[0]!, key: 'p3', unitVariableCost: '0,00' },
      ],
    })

    expect(request.initialItems).toHaveLength(1)
    expect(request.fixedItems).toHaveLength(1)
    expect(request.products.map((product) => product.unitVariableCost)).toEqual(['1.80', '0.00'])
  })

  it('waits400ms', async () => {
    const ws = setup()
    const bodies: unknown[] = []
    const arrivedAt: number[] = []
    server.use(
      http.post(URL, async ({ request }) => {
        arrivedAt.push(performance.now())
        bodies.push(await request.json())
        return HttpResponse.json(prdExampleFigures())
      }),
    )
    let current = draft('10')
    const { rerender } = renderHookWithProviders(() => useVentureSimulation(ws, current))
    await advance(50)
    await waitFor(() => expect(bodies).toHaveLength(1))
    bodies.length = 0
    arrivedAt.length = 0

    let lastChange = 0
    for (const units of ['20', '30', '40']) {
      current = draft(units)
      rerender()
      lastChange = performance.now()
      await advance(100)
    }

    await waitFor(() => expect(bodies).toHaveLength(1), { timeout: 3000 })
    // Timers never fire early, so this holds on a slow machine too: only a shorter delay fails it.
    expect(arrivedAt[0]! - lastChange).toBeGreaterThanOrEqual(390)
    expect(bodies[0]).toEqual({
      periodKind: 'MONTHLY',
      initialItems: [{ amount: '600.00' }],
      fixedItems: [{ amount: '60.00' }],
      hourlyRate: '0.00',
      cardFeePercent: '0.0',
      targetMarginPercent: '50.0',
      supplies: [],
      products: [
        {
          costMode: 'MANUAL',
          unitPrice: '4.50',
          unitVariableCost: '1.80',
          plannedUnits: 40,
          recipeYield: null,
          lossPercent: null,
          labourMinutes: null,
          recipeLines: null,
        },
      ],
    })
  })

  it('typingANameAsksForNothing', async () => {
    const ws = setup()
    let calls = 0
    server.use(
      http.post(URL, () => {
        calls += 1
        return HttpResponse.json(prdExampleFigures())
      }),
    )
    let current = draft('10')
    const { rerender } = renderHookWithProviders(() => useVentureSimulation(ws, current))
    await advance(50)
    await waitFor(() => expect(calls).toBe(1))

    current = draft('10', { name: 'Outro nome' })
    rerender()
    await advance(1000)

    expect(calls).toBe(1)
  })

  it('lastRequestWins', async () => {
    const ws = setup()
    const slow = { ...prdExampleFigures(), monthlyProfit: { amount: '1.00', currency: 'BRL' } }
    const fast = { ...prdExampleFigures(), monthlyProfit: { amount: '2.00', currency: 'BRL' } }
    server.use(
      http.post(URL, async ({ request }) => {
        const body = (await request.json()) as { products: { plannedUnits: number }[] }
        if (body.products[0]?.plannedUnits === 20) {
          await new Promise((resolve) => setTimeout(resolve, 1000))
          return HttpResponse.json(slow)
        }
        return HttpResponse.json(fast)
      }),
    )
    let current = draft('20')
    const { result, rerender } = renderHookWithProviders(() => useVentureSimulation(ws, current))
    // The first draft (20 units) is the slow one, still on its way when the next one is typed.
    await advance(100)
    current = draft('30')
    rerender()
    await advance(400)
    await waitFor(() => expect(result.current.figures?.monthlyProfit.amount).toBe('2.00'))

    await advance(2000)

    expect(result.current.figures?.monthlyProfit.amount).toBe('2.00')
  })

  it('skipsRowsThatDoNotParse', async () => {
    const ws = setup()
    const bodies: unknown[] = []
    server.use(
      http.post(URL, async ({ request }) => {
        bodies.push(await request.json())
        return HttpResponse.json(prdExampleFigures())
      }),
    )
    const broken = draft('10', {
      fixedItems: [
        { key: 'f1', id: null, name: 'Gás', amount: '12,3,4', isExample: false },
        { key: 'f2', id: null, name: 'Luz', amount: '30,00', isExample: false },
      ],
    })
    const { result } = renderHookWithProviders(() => useVentureSimulation(ws, broken))
    await advance(50)

    await waitFor(() => expect(bodies).toHaveLength(1))
    expect((bodies[0] as { fixedItems: unknown }).fixedItems).toEqual([{ amount: '30.00' }])
    await waitFor(() => expect(result.current.figures).toBeDefined())
  })
})
