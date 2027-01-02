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

import { CashVsInstallmentsForm } from './CashVsInstallmentsForm'

const FORBIDDEN_RECOMMENDATIONS = [
  /recomend/i,
  /melhor opção/i,
  /ideal para você/i,
  /indicamos/i,
  /garantido/i,
]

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

describe('CashVsInstallmentsForm', () => {
  it('rendersComparisonBreakEvenAndAccessibleSchedule', async () => {
    seedWithCdi()
    const { container } = renderWithProviders(<CashVsInstallmentsForm />, {
      path: '/mais/aprender/simuladores/cash-vs-installments',
    })

    await waitFor(() =>
      expect(screen.getByLabelText('Rendimento anual de referência (% a.a.)')).toHaveValue('11,15'),
    )
    fireEvent.change(screen.getByLabelText('Preço cheio (R$)'), { target: { value: '1200,00' } })
    fireEvent.change(screen.getByLabelText('Desconto à vista (%)'), { target: { value: '10,00' } })
    fireEvent.change(screen.getByLabelText('Número de parcelas (2 a 48)'), {
      target: { value: '6' },
    })

    fireEvent.click(screen.getByRole('button', { name: 'Simular' }))

    const heading = await screen.findByText('Resultado da simulação')
    const section = heading.closest('section')!
    expect(within(section).getByText('Valor presente menor à vista')).toBeInTheDocument()
    expect(within(section).getByText('Desconto de equilíbrio')).toBeInTheDocument()
    expect(within(section).getAllByText('R$ 1.080,00').length).toBeGreaterThanOrEqual(1)

    const text = section.textContent ?? ''
    expect(text).not.toMatch(LOSS)
    for (const pattern of FORBIDDEN_RECOMMENDATIONS) {
      expect(text).not.toMatch(pattern)
    }

    const chartEl = container.querySelector('[data-chart]')
    expect(chartEl).not.toBeNull()
    expect(chartEl).toHaveAttribute('aria-hidden', 'true')

    const table = screen.getByRole('table', { name: 'Fluxo mês a mês das parcelas' })
    expect(within(table).getAllByRole('row')).toHaveLength(7) // header + 6 installments
  })

  it('switchesCdiPrefillToUserValueOnEdit', async () => {
    seedWithCdi()
    renderWithProviders(<CashVsInstallmentsForm />, {
      path: '/mais/aprender/simuladores/cash-vs-installments',
    })

    const yieldInput = await screen.findByLabelText('Rendimento anual de referência (% a.a.)')
    await waitFor(() => expect(yieldInput).toHaveValue('11,15'))

    const field = yieldInput.closest('div')!
    expect(within(field).getByText('Banco Central do Brasil')).toBeInTheDocument()

    fireEvent.change(yieldInput, { target: { value: '9,50' } })
    expect(within(field).queryByText('Banco Central do Brasil')).not.toBeInTheDocument()
    expect(within(field).getByText('valor informado por você')).toBeInTheDocument()
  })

  it('sendsFirstInstallmentTodayToggle', async () => {
    seedWithCdi()
    let sentBody: { firstInstallmentToday?: boolean } | null = null
    const originalFetch = globalThis.fetch
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, initArg) => {
      const req = input instanceof Request ? input : new Request(input, initArg)
      if (
        req.method.toUpperCase() === 'POST' &&
        req.url.includes('/learn/simulations/cash-vs-installments')
      ) {
        sentBody = (await req.clone().json()) as { firstInstallmentToday?: boolean }
      }
      return originalFetch(input, initArg)
    })

    renderWithProviders(<CashVsInstallmentsForm />, {
      path: '/mais/aprender/simuladores/cash-vs-installments',
    })

    await waitFor(() =>
      expect(screen.getByLabelText('Rendimento anual de referência (% a.a.)')).toHaveValue('11,15'),
    )
    const toggle = screen.getByRole('checkbox', { name: 'Primeira parcela paga hoje' })
    fireEvent.click(toggle)
    expect(toggle).toBeChecked()

    fireEvent.click(screen.getByRole('button', { name: 'Simular' }))
    await screen.findByText('Resultado da simulação')

    expect(sentBody).not.toBeNull()
    expect(sentBody!.firstInstallmentToday).toBe(true)
  })
})
