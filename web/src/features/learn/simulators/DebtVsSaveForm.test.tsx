import { cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { mockState, seedMockFamily } from '@/mocks/data'
import { LOSS } from '@/shared/help/testing/copyRules'
import { renderWithProviders } from '@/shared/testing'

const chart = vi.hoisted(() => ({
  setOption: vi.fn(),
  resize: vi.fn(),
  dispose: vi.fn(),
  on: vi.fn(),
}))
const init = vi.hoisted(() => vi.fn(() => chart))

vi.mock('echarts/core', () => ({ init, use: vi.fn() }))
vi.mock('echarts/charts', () => ({ BarChart: {}, LineChart: {}, PieChart: {} }))
vi.mock('echarts/components', () => ({ DatasetComponent: {}, GridComponent: {} }))
vi.mock('echarts/renderers', () => ({ SVGRenderer: {} }))

import { DebtVsSaveForm } from './DebtVsSaveForm'

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
  Object.defineProperty(navigator, 'onLine', { value: true, configurable: true })
})

function seedWithCdi() {
  const workspace = seedMockFamily()
  mockState.modules[workspace.id] = { learn: true, indicators: true }
  mockState.learnPrefill[workspace.id] = {
    rates: {
      selicTarget: null,
      cdi: {
        value: '11.15',
        referenceDate: '2026-12-23',
        sourceName: 'Banco Central do Brasil',
        sourceUrl: 'https://www.bcb.gov.br/',
        updatedAt: '2026-12-26T22:30:00Z',
        stale: false,
      },
      ipca12m: null,
    },
    reserve: null,
    personalInflation: null,
  }
  return workspace
}

describe('DebtVsSaveForm', () => {
  it('debtGrowsWarningRendersCalmBannerWithoutAlarm', async () => {
    seedWithCdi()
    renderWithProviders(<DebtVsSaveForm />, {
      path: '/mais/aprender/simuladores/debt-vs-save',
    })

    await waitFor(() =>
      expect(screen.getByLabelText('Rendimento anual de referência (% a.a.)')).toHaveValue('11,15'),
    )
    fireEvent.change(screen.getByLabelText('Saldo atual da dívida (R$)'), {
      target: { value: '10000,00' },
    })
    fireEvent.change(screen.getByLabelText('Juros da dívida (% a.m.)'), {
      target: { value: '10,00' },
    })
    fireEvent.change(screen.getByLabelText('Pagamento mensal base (R$)'), {
      target: { value: '500,00' },
    })
    fireEvent.change(screen.getByLabelText('Valor extra mensal opcional (R$)'), {
      target: { value: '100,00' },
    })

    fireEvent.click(screen.getByRole('button', { name: 'Simular' }))

    const heading = await screen.findByText('Resultado da simulação')
    const section = heading.closest('section')!
    const warning = within(section).getByText(
      'Com esse pagamento, a dívida cresce acima dos juros do mês. Aumente o valor para testar a quitação.',
    )
    expect(warning).toBeInTheDocument()
    expect(warning.getAttribute('role')).toBe('status')
    expect(section.textContent ?? '').not.toMatch(LOSS)
    expect(within(section).getAllByText('Acima de 600 meses').length).toBeGreaterThanOrEqual(1)
  })

  it('noExtraPaymentGuidesUserToCompare', async () => {
    seedWithCdi()
    renderWithProviders(<DebtVsSaveForm />, {
      path: '/mais/aprender/simuladores/debt-vs-save',
    })

    await waitFor(() =>
      expect(screen.getByLabelText('Rendimento anual de referência (% a.a.)')).toHaveValue('11,15'),
    )
    fireEvent.change(screen.getByLabelText('Saldo atual da dívida (R$)'), {
      target: { value: '5000,00' },
    })
    fireEvent.change(screen.getByLabelText('Juros da dívida (% a.m.)'), {
      target: { value: '2,00' },
    })
    fireEvent.change(screen.getByLabelText('Pagamento mensal base (R$)'), {
      target: { value: '400,00' },
    })
    fireEvent.change(screen.getByLabelText('Valor extra mensal opcional (R$)'), {
      target: { value: '0,00' },
    })

    fireEvent.click(screen.getByRole('button', { name: 'Simular' }))

    const heading = await screen.findByText('Resultado da simulação')
    const section = heading.closest('section')!
    expect(
      within(section).getByText(
        'Informe um valor extra mensal maior que zero para comparar os dois caminhos.',
      ),
    ).toBeInTheDocument()
    expect(section.textContent ?? '').not.toMatch(LOSS)
  })

  it('rendersScenarioComparisonWithAccessibleTable', async () => {
    seedWithCdi()
    const { container } = renderWithProviders(<DebtVsSaveForm />, {
      path: '/mais/aprender/simuladores/debt-vs-save',
    })

    await waitFor(() =>
      expect(screen.getByLabelText('Rendimento anual de referência (% a.a.)')).toHaveValue('11,15'),
    )
    fireEvent.change(screen.getByLabelText('Saldo atual da dívida (R$)'), {
      target: { value: '5000,00' },
    })
    fireEvent.change(screen.getByLabelText('Juros da dívida (% a.m.)'), {
      target: { value: '10,00' },
    })
    fireEvent.change(screen.getByLabelText('Pagamento mensal base (R$)'), {
      target: { value: '800,00' },
    })
    fireEvent.change(screen.getByLabelText('Valor extra mensal opcional (R$)'), {
      target: { value: '300,00' },
    })

    fireEvent.click(screen.getByRole('button', { name: 'Simular' }))

    const heading = await screen.findByText('Resultado da simulação')
    const section = heading.closest('section')!
    expect(within(section).getByText('213,84%')).toBeInTheDocument()

    const chartEl = container.querySelector('[data-chart]')
    expect(chartEl).not.toBeNull()
    expect(chartEl).toHaveAttribute('aria-hidden', 'true')

    const table = screen.getByRole('table', { name: 'Evolução da posição líquida por mês' })
    expect(within(table).getAllByRole('columnheader')).toHaveLength(3)
    expect(within(table).getAllByRole('row').length).toBeGreaterThan(2)
  })
})
