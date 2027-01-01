import { cleanup, fireEvent, screen, within } from '@testing-library/react'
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

import { BasketInflationPage } from './BasketInflationPage'

afterEach(() => {
  cleanup()
  localStorage.clear()
})

const CVM_NOTE =
  'Esta comparação é apenas educativa. Ela mostra a média simples da variação dos produtos que a família registrou com pelo menos 30 dias de intervalo, sem pesar quanto foi comprado de cada um. O IPCA 12 meses é medido pelo IBGE para uma cesta fixa de consumo e divulgado pelo Banco Central; não é recomendação financeira nem de investimento.'

describe('BasketInflationPage', () => {
  it('showsPersonalBasketVsIpcaWithSourceStampAndCvmNote', async () => {
    const ws = seedMockFamily()
    server.use(
      http.get(`${API_URL}/v1/workspaces/${ws.id}/markets/inflation`, () =>
        HttpResponse.json({
          window: '12m',
          periodStart: '2025-11-20',
          periodEnd: '2026-11-20',
          status: 'OK',
          methodology: 'EQUAL_WEIGHT_MEAN',
          personalVariationPercent: '10.00',
          comparableCount: 3,
          requiredCount: 3,
          excludedShortSpanCount: 1,
          incompatibleProductCount: 0,
          ipcaStatus: 'OK',
          ipca12m: {
            code: 'IPCA_12M',
            value: '4.57',
            referenceDate: '2026-10-01',
            sourceName: 'Banco Central do Brasil',
            sourceRef: '13522',
            sourceUrl: 'https://api.bcb.gov.br/sgs/13522',
            updatedAt: '2026-11-20T12:00:00Z',
            stale: false,
          },
          products: [
            {
              productId: '00000000-0000-4000-8000-0000000f0001',
              productName: 'Arroz',
              canonicalUnit: 'KG',
              firstDate: '2026-06-01',
              firstPrice: '10.0000',
              lastDate: '2026-10-01',
              lastPrice: '11.0000',
              spanDays: 122,
              variationPercent: '10.00',
            },
          ],
        }),
      ),
    )

    renderWithProviders(<BasketInflationPage />, {
      path: '/mais/feira/inflacao',
      route: '/mais/feira/inflacao',
    })

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Inflação da cesta' }),
    ).toBeInTheDocument()
    expect(await screen.findByText('+10,00%')).toBeInTheDocument()
    expect(screen.getByText('+4,57%')).toBeInTheDocument()
    expect(screen.getByText('Banco Central do Brasil')).toBeInTheDocument()
    expect(screen.getByText(CVM_NOTE)).toBeInTheDocument()

    const chartEl = document.querySelector('[data-chart]')
    expect(chartEl).toHaveAttribute('aria-hidden', 'true')
    const option = JSON.parse(chartEl!.getAttribute('data-option')!) as {
      series: { type: string; data: { value: number }[] }[]
    }
    expect(option.series[0]?.type).toBe('bar')
    expect(option.series[0]?.data.map((d) => d.value)).toEqual([10, 4.57])

    fireEvent.click(screen.getByRole('button', { name: 'Tabela' }))
    const rows = within(screen.getByRole('table')).getAllByRole('row')
    expect(rows).toHaveLength(2)
    expect(rows[1]).toHaveTextContent('Arroz')
    expect(rows[1]).toHaveTextContent('122 dias')
    expect(rows[1]).toHaveTextContent('+10,00%')
  })

  it('handlesModuleOffUnavailableAndStale', async () => {
    const ws = seedMockFamily()

    // MODULE_OFF + INSUFFICIENT_DATA
    server.use(
      http.get(`${API_URL}/v1/workspaces/${ws.id}/markets/inflation`, () =>
        HttpResponse.json({
          window: '12m',
          periodStart: '2025-11-20',
          periodEnd: '2026-11-20',
          status: 'INSUFFICIENT_DATA',
          methodology: null,
          personalVariationPercent: null,
          comparableCount: 1,
          requiredCount: 3,
          excludedShortSpanCount: 0,
          incompatibleProductCount: 0,
          ipcaStatus: 'MODULE_OFF',
          ipca12m: null,
          products: [],
        }),
      ),
    )

    const first = renderWithProviders(<BasketInflationPage />, {
      path: '/mais/feira/inflacao',
      route: '/mais/feira/inflacao',
    })
    expect(await screen.findByText(/1 de 3 necessários/)).toBeVisible()
    expect(screen.getByText(/O módulo Indicadores está desligado/)).toBeVisible()
    expect(screen.getByText(CVM_NOTE)).toBeVisible()
    first.unmount()

    // UNAVAILABLE (personal variation still shown)
    server.use(
      http.get(`${API_URL}/v1/workspaces/${ws.id}/markets/inflation`, () =>
        HttpResponse.json({
          window: '12m',
          periodStart: '2025-11-20',
          periodEnd: '2026-11-20',
          status: 'OK',
          methodology: 'EQUAL_WEIGHT_MEAN',
          personalVariationPercent: '8.50',
          comparableCount: 3,
          requiredCount: 3,
          excludedShortSpanCount: 0,
          incompatibleProductCount: 0,
          ipcaStatus: 'UNAVAILABLE',
          ipca12m: null,
          products: [],
        }),
      ),
    )
    const second = renderWithProviders(<BasketInflationPage />, {
      path: '/mais/feira/inflacao',
      route: '/mais/feira/inflacao',
    })
    expect(await screen.findByText('+8,50%')).toBeVisible()
    expect(screen.getByText(/ainda não foi coletado/)).toBeVisible()
    second.unmount()

    // STALE (SourceStamp + stale warning + personal variation intact)
    server.use(
      http.get(`${API_URL}/v1/workspaces/${ws.id}/markets/inflation`, () =>
        HttpResponse.json({
          window: '12m',
          periodStart: '2025-11-20',
          periodEnd: '2026-11-20',
          status: 'OK',
          methodology: 'EQUAL_WEIGHT_MEAN',
          personalVariationPercent: '6.25',
          comparableCount: 3,
          requiredCount: 3,
          excludedShortSpanCount: 0,
          incompatibleProductCount: 0,
          ipcaStatus: 'STALE',
          ipca12m: {
            code: 'IPCA_12M',
            value: '4.57',
            referenceDate: '2026-10-01',
            sourceName: 'Banco Central do Brasil',
            sourceRef: '13522',
            sourceUrl: 'https://api.bcb.gov.br/sgs/13522',
            updatedAt: '2026-11-01T12:00:00Z',
            stale: true,
          },
          products: [],
        }),
      ),
    )
    renderWithProviders(<BasketInflationPage />, {
      path: '/mais/feira/inflacao',
      route: '/mais/feira/inflacao',
    })
    expect(await screen.findByText('+6,25%')).toBeVisible()
    expect(screen.getByText('desatualizado')).toBeVisible()
    expect(screen.getByText('Banco Central do Brasil')).toBeVisible()
  })
})
