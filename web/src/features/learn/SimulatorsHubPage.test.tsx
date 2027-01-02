import { cleanup, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderWithProviders } from '@/shared/testing'

vi.mock('echarts/core', () => ({
  init: vi.fn(() => ({ setOption: vi.fn(), resize: vi.fn(), dispose: vi.fn(), on: vi.fn() })),
  use: vi.fn(),
}))
vi.mock('echarts/charts', () => ({ BarChart: {}, LineChart: {}, PieChart: {} }))
vi.mock('echarts/components', () => ({ DatasetComponent: {}, GridComponent: {} }))
vi.mock('echarts/renderers', () => ({ SVGRenderer: {} }))

import { SimulatorPage } from './simulators/SimulatorPage'
import { SimulatorsHubPage } from './SimulatorsHubPage'

afterEach(cleanup)

describe('SimulatorsHubPage', () => {
  it('listsFourSimulatorsWithDisclaimer', () => {
    renderWithProviders(<SimulatorsHubPage />, { path: '/mais/aprender/simuladores' })

    expect(screen.getByRole('note')).toHaveTextContent(
      'Conteúdo educativo. Não é recomendação de investimento.',
    )

    expect(screen.getByRole('link', { name: /Juros compostos e tempo/ })).toHaveAttribute(
      'href',
      '/mais/aprender/simuladores/compound',
    )
    expect(screen.getByRole('link', { name: /À vista ou parcelado/ })).toHaveAttribute(
      'href',
      '/mais/aprender/simuladores/cash-vs-installments',
    )
    expect(screen.getByRole('link', { name: /Quitar dívida ou guardar/ })).toHaveAttribute(
      'href',
      '/mais/aprender/simuladores/debt-vs-save',
    )
    expect(screen.getByRole('link', { name: /Planejador de reserva/ })).toHaveAttribute(
      'href',
      '/mais/aprender/simuladores/reserve-planner',
    )
  })

  it('unknownSimulatorKindShowsFriendlyFallbackWithDisclaimer', () => {
    renderWithProviders(<SimulatorPage />, {
      path: '/mais/aprender/simuladores/:kind',
      route: '/mais/aprender/simuladores/desconhecido',
    })

    expect(screen.getByRole('note')).toHaveTextContent(
      'Conteúdo educativo. Não é recomendação de investimento.',
    )
    expect(
      screen.getByRole('heading', { level: 1, name: 'Simulador não encontrado' }),
    ).toBeVisible()
    expect(
      screen.getAllByRole('link', { name: 'Voltar para simuladores' }).length,
    ).toBeGreaterThanOrEqual(1)
  })
})
