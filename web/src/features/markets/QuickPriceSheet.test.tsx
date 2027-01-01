import { cleanup, fireEvent, screen, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { mockState, seedMockFamily } from '@/mocks/data'
import { problem } from '@/mocks/handlers'
import { server } from '@/mocks/server'
import { API_URL } from '@/shared/api'
import { renderWithProviders } from '@/shared/testing'
import { QuickPriceSheet } from './QuickPriceSheet'

const PRICES_ENDPOINT = `${API_URL}/v1/workspaces/:ws/markets/prices`

beforeEach(() => {
  // 2026-11-20T01:30Z is still 2026-11-19 in America/Sao_Paulo.
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-11-20T01:30:00Z'))
})

afterEach(() => {
  cleanup()
  localStorage.clear()
  vi.useRealTimers()
  vi.restoreAllMocks()
})

function setup() {
  const workspace = seedMockFamily()
  workspace.role = 'OWNER'
  mockState.modules[workspace.id] = { markets: true }
  return workspace
}

describe('QuickPriceSheet', () => {
  it('submitsQuickPriceWithFixedMarketAndProductPicker', async () => {
    const workspace = setup()
    const bodies: unknown[] = []
    server.use(
      http.post(PRICES_ENDPOINT, async ({ request }) => {
        const body = (await request.json()) as Record<string, unknown>
        bodies.push(body)
        return HttpResponse.json(
          {
            id: '00000000-0000-4000-8000-00000000f001',
            marketRef: body.marketRef,
            productId: '00000000-0000-4000-8000-00000000a099',
            productName: body.newProductName ?? 'Produto Exemplo',
            unit: body.unit,
            quantity: body.quantity ?? null,
            unitPrice: '12.5000',
            observedOn: body.observedOn ?? '2026-11-19',
            source: 'QUICK',
          },
          { status: 201 },
        )
      }),
    )
    const onClose = vi.fn()
    renderWithProviders(
      <QuickPriceSheet
        ws={workspace.id}
        open
        onClose={onClose}
        fixedMarket={{ ref: 'osm-n-9001', name: 'Feira Exemplo' }}
      />,
      { path: '/mais/feira/mercado/:ref', route: '/mais/feira/mercado/osm-n-9001' },
    )

    fireEvent.change(screen.getByLabelText('Produto'), { target: { value: 'Tomate Feira' } })
    fireEvent.click(await screen.findByRole('button', { name: 'Novo: Tomate Feira' }))
    fireEvent.change(screen.getByLabelText('Unidade'), { target: { value: 'G' } })
    fireEvent.change(screen.getByLabelText('Preço da unidade'), { target: { value: '12,50' } })
    fireEvent.change(screen.getByLabelText('Quantidade (opcional)'), { target: { value: '500' } })
    fireEvent.click(screen.getByRole('button', { name: 'Registrar preço' }))

    await waitFor(() => expect(bodies).toHaveLength(1))
    expect(bodies[0]).toEqual({
      marketRef: 'osm-n-9001',
      productId: null,
      newProductName: 'Tomate Feira',
      unit: 'G',
      quantity: '500',
      unitPrice: '12.50',
      observedOn: '2026-11-19',
    })
    expect(
      await screen.findByText('Preço registrado. Ele não vira um gasto no orçamento.'),
    ).toBeVisible()
    expect(onClose).toHaveBeenCalledTimes(1)
  })

  it('showsKnownAndNearbyMarketsWhenMarketNotFixed', async () => {
    const workspace = setup()
    const getCurrentPosition = vi.fn()
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: { getCurrentPosition },
    })

    renderWithProviders(
      <QuickPriceSheet
        ws={workspace.id}
        open
        onClose={vi.fn()}
        fixedProduct={{
          id: '00000000-0000-4000-8000-00000000a001',
          name: 'Arroz tipo 1',
          unit: 'KG',
        }}
        knownMarkets={[
          { ref: 'osm-n-9001', name: 'Mercado Exemplo 1' },
          { ref: 'osm-n-9002', name: 'Mercado Exemplo 2' },
        ]}
      />,
      { path: '/mais/feira/produtos', route: '/mais/feira/produtos' },
    )

    const select = screen.getByLabelText('Mercado')
    expect(select).toBeVisible()
    expect(screen.getByRole('option', { name: 'Mercado Exemplo 1' })).toBeInTheDocument()
    expect(screen.getByRole('option', { name: 'Mercado Exemplo 2' })).toBeInTheDocument()
    expect(
      screen.getByRole('link', { name: 'Abrir a Feira para escolher um mercado' }),
    ).toHaveAttribute('href', '/mais/feira')
    expect(getCurrentPosition).not.toHaveBeenCalled()
  })

  it('showsErrorMessageOn409Archived', async () => {
    const workspace = setup()
    server.use(
      http.post(PRICES_ENDPOINT, () =>
        problem(409, 'market.archived', 'Este mercado está arquivado e não aceita esta ação.'),
      ),
    )

    renderWithProviders(
      <QuickPriceSheet
        ws={workspace.id}
        open
        onClose={vi.fn()}
        fixedMarket={{ ref: '00000000-0000-4000-8000-00000000m001', name: 'Mercado Arquivado' }}
        fixedProduct={{
          id: '00000000-0000-4000-8000-00000000a001',
          name: 'Arroz tipo 1',
          unit: 'KG',
        }}
      />,
      { path: '/mais/feira/mercado/:ref', route: '/mais/feira/mercado/osm-n-9001' },
    )

    fireEvent.change(screen.getByLabelText('Preço da unidade'), { target: { value: '9,90' } })
    fireEvent.click(screen.getByRole('button', { name: 'Registrar preço' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Este mercado está arquivado e não aceita esta ação.',
    )
  })
})
