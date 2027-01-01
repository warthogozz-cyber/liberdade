import { cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { seedMockFamily } from '@/mocks/data'
import { server } from '@/mocks/server'
import { API_URL } from '@/shared/api'
import { renderWithProviders } from '@/shared/testing'

vi.mock('@/shared/ui/EChart', () => ({
  EChart: ({ option, height }: { option: unknown; height: number }) => (
    <div
      data-chart=""
      aria-hidden="true"
      data-height={height}
      data-option={JSON.stringify(option)}
    />
  ),
}))

import { ProductHistoryPage } from './ProductHistoryPage'

afterEach(() => {
  cleanup()
  localStorage.clear()
})

const PRODUCT_ID = '00000000-0000-4000-8000-0000000f0001'

describe('ProductHistoryPage', () => {
  it('chartToggleAndAccessibleHtmlLegendWorkWithoutHover', async () => {
    const ws = seedMockFamily()
    server.use(
      http.get(`${API_URL}/v1/workspaces/${ws.id}/markets/products/${PRODUCT_ID}/history`, () =>
        HttpResponse.json({
          productId: PRODUCT_ID,
          productName: 'Arroz Integral',
          productUnit: 'KG',
          canonicalUnit: 'KG',
          window: '12m',
          hasIncompatibleUnits: false,
          summary: {
            firstDate: '2026-06-01',
            lastDate: '2026-10-01',
            firstPrice: '10.0000',
            lastPrice: '11.5000',
            minPrice: '10.0000',
            maxPrice: '12.0000',
            variationPercent: '15.00',
          },
          points: [
            {
              observedOn: '2026-06-01',
              marketRef: 'm1',
              marketName: 'Feira Central',
              unit: 'KG',
              unitPrice: '10.0000',
              normalizedUnit: 'KG',
              normalizedUnitPrice: '10.0000',
              quantity: '1.0000',
              source: 'RECEIPT',
            },
            {
              observedOn: '2026-10-01',
              marketRef: 'm2',
              marketName: 'Mercado Bairro',
              unit: 'KG',
              unitPrice: '11.5000',
              normalizedUnit: 'KG',
              normalizedUnitPrice: '11.5000',
              quantity: null,
              source: 'QUICK',
            },
          ],
        }),
      ),
    )

    renderWithProviders(<ProductHistoryPage />, {
      path: '/mais/feira/produtos/:id/historico',
      route: `/mais/feira/produtos/${PRODUCT_ID}/historico`,
    })

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Arroz Integral' }),
    ).toBeInTheDocument()
    expect(screen.getByText('+15,00%')).toBeInTheDocument()

    // Chart container is aria-hidden; HTML legend sits outside it with distinct symbols + names.
    const chartEl = document.querySelector('[data-chart]')
    expect(chartEl).toHaveAttribute('aria-hidden', 'true')
    const legend = screen.getByRole('list', { name: 'Mercados no gráfico' })
    expect(chartEl!.contains(legend)).toBe(false)
    expect(within(legend).getByText('Feira Central')).toBeVisible()
    expect(within(legend).getByText('Mercado Bairro')).toBeVisible()
    expect(within(legend).getByText('●')).toBeInTheDocument()
    expect(within(legend).getByText('■')).toBeInTheDocument()

    const chartToggle = screen.getByRole('button', { name: 'Gráfico' })
    const tableToggle = screen.getByRole('button', { name: 'Tabela' })
    expect(chartToggle).toHaveAttribute('aria-pressed', 'true')
    expect(tableToggle).toHaveAttribute('aria-pressed', 'false')

    fireEvent.click(tableToggle)
    expect(tableToggle).toHaveAttribute('aria-pressed', 'true')
    expect(chartToggle).toHaveAttribute('aria-pressed', 'false')

    const table = screen.getByRole('table')
    const rows = within(table).getAllByRole('row')
    expect(rows).toHaveLength(3) // header + 2 points
    expect(rows[1]).toHaveTextContent('01/06/2026')
    expect(rows[1]).toHaveTextContent('Feira Central')
    expect(rows[1]).toHaveTextContent('Nota')
    expect(rows[2]).toHaveTextContent('01/10/2026')
    expect(rows[2]).toHaveTextContent('Mercado Bairro')
    expect(rows[2]).toHaveTextContent('Rápido')
  })

  it('switchesBetween90dAnd12mAndWarnsIncompatibleUnits', async () => {
    const ws = seedMockFamily()
    const seenWindows: string[] = []
    server.use(
      http.get(
        `${API_URL}/v1/workspaces/${ws.id}/markets/products/${PRODUCT_ID}/history`,
        ({ request }) => {
          const win = new URL(request.url).searchParams.get('window') ?? '12m'
          seenWindows.push(win)
          return HttpResponse.json({
            productId: PRODUCT_ID,
            productName: 'Banana',
            productUnit: 'KG',
            canonicalUnit: 'KG',
            window: win,
            hasIncompatibleUnits: true,
            summary: {
              firstDate: '2026-08-01',
              lastDate: '2026-10-15',
              firstPrice: '10.0000',
              lastPrice: '12.0000',
              minPrice: '10.0000',
              maxPrice: '12.0000',
              variationPercent: win === '90d' ? '-2.50' : '20.00',
            },
            points: [
              {
                observedOn: '2026-08-01',
                marketRef: 'm1',
                marketName: 'Feira Central',
                unit: 'UN',
                unitPrice: '2.0000',
                normalizedUnit: null,
                normalizedUnitPrice: null,
                quantity: null,
                source: 'QUICK',
              },
              {
                observedOn: '2026-10-15',
                marketRef: 'm1',
                marketName: 'Feira Central',
                unit: 'G',
                unitPrice: '0.0120',
                normalizedUnit: 'KG',
                normalizedUnitPrice: '12.0000',
                quantity: null,
                source: 'QUICK',
              },
            ],
          })
        },
      ),
    )

    renderWithProviders(<ProductHistoryPage />, {
      path: '/mais/feira/produtos/:id/historico',
      route: `/mais/feira/produtos/${PRODUCT_ID}/historico`,
    })

    expect(
      await screen.findByText(/Há registros com unidade diferente da unidade atual do produto/),
    ).toBeVisible()
    expect(screen.getByText('+20,00%')).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: '90 dias' }))

    await waitFor(() => expect(seenWindows).toContain('90d'))
    expect(await screen.findByText('-2,50%')).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Tabela' }))
    const rows = within(screen.getByRole('table')).getAllByRole('row')
    expect(rows[1]).toHaveTextContent('—')
  })
})
