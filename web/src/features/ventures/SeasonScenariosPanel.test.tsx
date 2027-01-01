import { cleanup, screen, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { christmasSeasonFigures, seedMockFamily, seedVentureFixture } from '@/mocks/data'
import { server } from '@/mocks/server'
import { API_URL } from '@/shared/api'
import { renderWithProviders } from '@/shared/testing'
import { SeasonScenariosPanel } from './SeasonScenariosPanel'
import type { VentureDraft } from './useVentureSimulation'

function seasonDraft(): VentureDraft {
  return {
    name: 'Doces de Natal',
    type: 'FOOD',
    startedOn: null,
    periodKind: 'SEASON',
    seasonStartsOn: '2026-11-01',
    seasonEndsOn: '2026-12-24',
    hourlyRate: '15,00',
    cardFeePercent: '3',
    targetMarginPercent: '50',
    supplies: [],
    initialItems: [{ key: 'i1', id: null, name: 'Formas', amount: '260,00', isExample: false }],
    fixedItems: [{ key: 'f1', id: null, name: 'Divulgação', amount: '120,00', isExample: false }],
    products: [
      {
        key: 'p1',
        id: null,
        name: 'Chocotone 250 g',
        unitPrice: '33,00',
        unitVariableCost: '11,58',
        plannedUnits: '100',
        isExample: false,
        costMode: 'MANUAL',
        recipeYield: '',
        lossPercent: '5',
        labourMinutes: '0',
        salesCount: 0,
        recipeLines: [],
      },
    ],
  }
}

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
})

describe('SeasonScenariosPanel', () => {
  it('renders50_100_150ScenariosFromServer', async () => {
    const ws = seedMockFamily()
    seedVentureFixture(ws)
    const seen: number[] = []
    server.use(
      http.post(`${API_URL}/v1/workspaces/:ws/ventures/simulation`, async ({ request }) => {
        const body = (await request.json()) as { products: Array<{ plannedUnits?: number }> }
        const units = body.products[0]?.plannedUnits ?? 0
        seen.push(units)
        return HttpResponse.json(christmasSeasonFigures(units))
      }),
    )

    renderWithProviders(
      <SeasonScenariosPanel workspaceId={ws.id} draft={seasonDraft()} currency="BRL" />,
    )

    await waitFor(() => expect(seen.sort((a, b) => a - b)).toEqual([50, 100, 150]))
    expect(await screen.findByText('50%')).toBeVisible()
    expect(screen.getByText('100%')).toBeVisible()
    expect(screen.getByText('150%')).toBeVisible()
    expect(await screen.findByText(/R\$\s641,50/)).toBeVisible()
    expect(await screen.findByText(/R\$\s1\.663,00/)).toBeVisible()
    expect(await screen.findByText(/R\$\s2\.684,50/)).toBeVisible()
  })

  it('showsNeutralNoticeWhenOffline', () => {
    const ws = seedMockFamily()
    seedVentureFixture(ws)
    vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(false)

    renderWithProviders(
      <SeasonScenariosPanel workspaceId={ws.id} draft={seasonDraft()} currency="BRL" />,
    )

    expect(screen.getByText('Conecte-se para ver os cenários.')).toBeVisible()
  })
})
