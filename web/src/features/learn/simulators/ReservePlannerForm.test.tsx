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

import { ReservePlannerForm } from './ReservePlannerForm'

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
  Object.defineProperty(navigator, 'onLine', { value: true, configurable: true })
})

describe('ReservePlannerForm', () => {
  it('youthDoesNotSeeAdultReservePrefillInSimulator', async () => {
    const workspace = seedMockFamily()
    workspace.role = 'YOUTH'
    mockState.modules[workspace.id] = { learn: true, planning: true }
    mockState.learnPrefill[workspace.id] = {
      rates: null,
      reserve: null,
      personalInflation: null,
    }

    renderWithProviders(<ReservePlannerForm />, {
      path: '/mais/aprender/simuladores/reserve-planner',
    })

    // Wait for workspace & prefill query to settle.
    const submit = screen.getByRole('button', { name: 'Simular' })
    await waitFor(() => expect(submit).toBeEnabled())
    // Give prefill query a tick to resolve.
    await new Promise((resolve) => setTimeout(resolve, 20))

    expect(screen.getByLabelText('Custo mensal essencial (R$)')).toHaveValue('')
    expect(screen.getByLabelText('Reserva atual (R$)')).toHaveValue('')
    expect(screen.queryByText('Valor vindo do seu Planejamento')).not.toBeInTheDocument()
  })

  it('adultPrefillsReserveAndSwitchesBadgeOnEdit', async () => {
    const workspace = seedMockFamily()
    workspace.role = 'OWNER'
    mockState.modules[workspace.id] = { learn: true, planning: true }
    mockState.learnPrefill[workspace.id] = {
      rates: null,
      reserve: {
        monthlyEssentialCost: '4500.00',
        costSource: 'HISTORY',
        currentReserve: '15000.00',
        targetMonths: 6,
        currency: 'BRL',
      },
      personalInflation: null,
    }

    renderWithProviders(<ReservePlannerForm />, {
      path: '/mais/aprender/simuladores/reserve-planner',
    })

    const costInput = await screen.findByLabelText('Custo mensal essencial (R$)')
    const reserveInput = screen.getByLabelText('Reserva atual (R$)')
    await waitFor(() => expect(costInput).toHaveValue('4500,00'))
    expect(reserveInput).toHaveValue('15000,00')
    expect(screen.getByLabelText('Meta em meses (1 a 24)')).toHaveValue(6)

    const costField = costInput.closest('div')!
    expect(within(costField).getByText('Valor vindo do seu Planejamento')).toBeInTheDocument()

    fireEvent.change(costInput, { target: { value: '5000,00' } })
    expect(within(costField).queryByText('Valor vindo do seu Planejamento')).not.toBeInTheDocument()
    expect(within(costField).getByText('valor informado por você')).toBeInTheDocument()
  })

  it('rendersAlreadyReachedAndExceedsHorizonStates', async () => {
    const workspace = seedMockFamily()
    mockState.modules[workspace.id] = { learn: true }

    renderWithProviders(<ReservePlannerForm />, {
      path: '/mais/aprender/simuladores/reserve-planner',
    })

    const submit = screen.getByRole('button', { name: 'Simular' })
    await waitFor(() => expect(submit).toBeEnabled())

    // Already reached
    fireEvent.change(screen.getByLabelText('Custo mensal essencial (R$)'), {
      target: { value: '2000,00' },
    })
    fireEvent.change(screen.getByLabelText('Meta em meses (1 a 24)'), { target: { value: '3' } })
    fireEvent.change(screen.getByLabelText('Reserva atual (R$)'), {
      target: { value: '8000,00' },
    })
    fireEvent.change(screen.getByLabelText('Aporte mensal (R$)'), { target: { value: '0,00' } })
    fireEvent.click(submit)

    const heading = await screen.findByText('Resultado da simulação')
    let section = heading.closest('section')!
    expect(within(section).getByText('Meta já atingida com o valor atual.')).toBeInTheDocument()
    expect(within(section).getByText('4,0 meses')).toBeInTheDocument()
    expect(section.textContent ?? '').not.toMatch(LOSS)

    // Exceeds horizon
    fireEvent.change(screen.getByLabelText('Custo mensal essencial (R$)'), {
      target: { value: '10000,00' },
    })
    fireEvent.change(screen.getByLabelText('Meta em meses (1 a 24)'), { target: { value: '12' } })
    fireEvent.change(screen.getByLabelText('Reserva atual (R$)'), { target: { value: '0,00' } })
    fireEvent.change(screen.getByLabelText('Aporte mensal (R$)'), { target: { value: '100,00' } })
    fireEvent.click(submit)

    section = (await screen.findByText('Resultado da simulação')).closest('section')!
    await waitFor(() =>
      expect(
        within(section).getByText('Com esses valores, o prazo passa de 600 meses (50 anos).'),
      ).toBeInTheDocument(),
    )
    expect(section.textContent ?? '').not.toMatch(LOSS)
  })

  it('rendersChartWithAriaHiddenAndAccessibleTable', async () => {
    const workspace = seedMockFamily()
    mockState.modules[workspace.id] = { learn: true }

    const { container } = renderWithProviders(<ReservePlannerForm />, {
      path: '/mais/aprender/simuladores/reserve-planner',
    })

    const submit = screen.getByRole('button', { name: 'Simular' })
    await waitFor(() => expect(submit).toBeEnabled())

    fireEvent.change(screen.getByLabelText('Custo mensal essencial (R$)'), {
      target: { value: '3000,00' },
    })
    fireEvent.change(screen.getByLabelText('Meta em meses (1 a 24)'), { target: { value: '6' } })
    fireEvent.change(screen.getByLabelText('Reserva atual (R$)'), {
      target: { value: '10000,00' },
    })
    fireEvent.change(screen.getByLabelText('Aporte mensal (R$)'), { target: { value: '1000,00' } })
    fireEvent.change(screen.getByLabelText('Retorno real anual opcional (% a.a.)'), {
      target: { value: '4,00' },
    })
    fireEvent.click(submit)

    await screen.findByText('Resultado da simulação')
    expect(screen.getByText('3,3 meses')).toBeInTheDocument()

    const chartEl = container.querySelector('[data-chart]')
    expect(chartEl).not.toBeNull()
    expect(chartEl).toHaveAttribute('aria-hidden', 'true')

    const table = screen.getByRole('table', { name: 'Evolução da reserva até a meta' })
    expect(within(table).getAllByRole('columnheader')).toHaveLength(3)
    expect(within(table).getAllByRole('row').length).toBeGreaterThan(2)
  })
})
