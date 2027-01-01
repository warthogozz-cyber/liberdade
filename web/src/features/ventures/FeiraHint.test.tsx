import { cleanup, fireEvent, screen, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { seedMockFamily } from '@/mocks/data'
import { server } from '@/mocks/server'
import { API_URL } from '@/shared/api'
import { renderWithProviders } from '@/shared/testing'
import { FeiraHint } from './FeiraHint'

afterEach(cleanup)

describe('FeiraHint', () => {
  it('showsTheFeiraHintAndUsesIt', async () => {
    const workspace = seedMockFamily()
    const onUse = vi.fn()
    server.use(
      http.get(`${API_URL}/v1/workspaces/:ws/markets/products`, () =>
        HttpResponse.json({
          products: [
            {
              id: 'p1',
              name: 'Manteiga Exemplo',
              unit: 'KG',
              gtin: null,
              lastPrice: {
                unitPrice: '59.8000',
                unit: 'KG',
                observedOn: '2026-11-20',
                marketName: 'Mercado Exemplo',
              },
            },
          ],
        }),
      ),
    )

    renderWithProviders(
      <FeiraHint workspaceId={workspace.id} currency="BRL" name="Manteiga" onUse={onUse} />,
    )

    expect(
      await screen.findByText(/Na Feira: R\$\s59,80 em Mercado Exemplo, 20\/11\/2026/),
    ).toBeVisible()

    fireEvent.click(screen.getByRole('button', { name: 'Usar' }))
    expect(onUse).toHaveBeenCalledWith({
      unit: 'G',
      packageQuantity: '1000',
      packagePrice: '59,80',
    })
  })

  it('hidesTheFeiraHintWhenTheSearchIsRefused', async () => {
    const workspace = seedMockFamily()
    let calls = 0
    server.use(
      http.get(`${API_URL}/v1/workspaces/:ws/markets/products`, () => {
        calls += 1
        return HttpResponse.json(
          { status: 403, code: 'module.disabled', detail: 'Desligado.' },
          { status: 403 },
        )
      }),
    )

    const { container } = renderWithProviders(
      <FeiraHint workspaceId={workspace.id} currency="BRL" name="Manteiga" onUse={vi.fn()} />,
    )

    await waitFor(() => expect(calls).toBe(1))
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.queryByText(/Na Feira/)).not.toBeInTheDocument()
    expect(container.textContent).toBe('')
  })
})
