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

import { CompoundSimulatorForm } from './CompoundSimulatorForm'

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
  Object.defineProperty(navigator, 'onLine', { value: true, configurable: true })
})

function seedLearnWithIndicators(stale = false) {
  const workspace = seedMockFamily()
  mockState.modules[workspace.id] = { learn: true, indicators: true }
  mockState.learnPrefill[workspace.id] = {
    rates: {
      selicTarget: {
        value: '11.25',
        referenceDate: '2026-12-23',
        sourceName: 'Banco Central do Brasil',
        sourceUrl: 'https://www.bcb.gov.br/',
        updatedAt: '2026-12-26T22:30:00Z',
        stale,
      },
      cdi: null,
      ipca12m: {
        value: '4.50',
        referenceDate: '2026-11-01',
        sourceName: 'Banco Central do Brasil',
        sourceUrl: 'https://www.bcb.gov.br/',
        updatedAt: '2026-12-26T22:30:00Z',
        stale: false,
      },
    },
    reserve: null,
    personalInflation: null,
  }
  return workspace
}

describe('CompoundSimulatorForm', () => {
  it('editingPrefilledRateSwitchesBadgeToUserValue', async () => {
    seedLearnWithIndicators()
    renderWithProviders(<CompoundSimulatorForm />, {
      path: '/mais/aprender/simuladores/compound',
    })

    const rateInput = await screen.findByLabelText('Taxa anual (% a.a.)')
    await waitFor(() => expect(rateInput).toHaveValue('11,25'))

    const rateField = rateInput.closest('div')!
    expect(within(rateField).getByText('Banco Central do Brasil')).toBeInTheDocument()

    fireEvent.change(rateInput, { target: { value: '12,00' } })

    expect(within(rateField).queryByText('Banco Central do Brasil')).not.toBeInTheDocument()
    expect(within(rateField).getByText('valor informado por você')).toBeInTheDocument()
  })

  it('rendersRealRateAndBelowInflationCalmly', async () => {
    const workspace = seedMockFamily()
    mockState.modules[workspace.id] = { learn: true }
    renderWithProviders(<CompoundSimulatorForm />, {
      path: '/mais/aprender/simuladores/compound',
    })

    fireEvent.change(screen.getByLabelText('Valor inicial (R$)'), { target: { value: '1000,00' } })
    fireEvent.change(screen.getByLabelText('Aporte mensal (R$)'), { target: { value: '100,00' } })
    fireEvent.change(screen.getByLabelText('Taxa anual (% a.a.)'), { target: { value: '3,00' } })
    fireEvent.change(screen.getByLabelText('Prazo em anos (1 a 50)'), { target: { value: '5' } })
    fireEvent.change(screen.getByLabelText('Inflação anual opcional (% a.a.)'), {
      target: { value: '4,25' },
    })

    const submit = screen.getByRole('button', { name: 'Simular' })
    await waitFor(() => expect(submit).toBeEnabled())
    fireEvent.click(submit)

    const results = await screen.findByText('Resultado da simulação')
    const section = results.closest('section')!
    expect(within(section).getByText('abaixo da inflação')).toBeInTheDocument()
    expect(within(section).getByText('\u22121,20%')).toBeInTheDocument()
    expect(section.textContent ?? '').not.toMatch(LOSS)
  })

  it('chartsHaveAriaHiddenAndEquivalentAccessibleTable', async () => {
    seedLearnWithIndicators()
    const { container } = renderWithProviders(<CompoundSimulatorForm />, {
      path: '/mais/aprender/simuladores/compound',
    })

    await waitFor(() => expect(screen.getByLabelText('Taxa anual (% a.a.)')).toHaveValue('11,25'))
    fireEvent.change(screen.getByLabelText('Valor inicial (R$)'), { target: { value: '1000,00' } })
    fireEvent.change(screen.getByLabelText('Aporte mensal (R$)'), { target: { value: '200,00' } })
    fireEvent.change(screen.getByLabelText('Prazo em anos (1 a 50)'), { target: { value: '2' } })

    fireEvent.click(screen.getByRole('button', { name: 'Simular' }))

    await screen.findByText('Resultado da simulação')
    const chartEl = container.querySelector('[data-chart]')
    expect(chartEl).not.toBeNull()
    expect(chartEl).toHaveAttribute('aria-hidden', 'true')

    const table = screen.getByRole('table', { name: 'Evolução ano a ano dos juros compostos' })
    expect(table.querySelector('caption')).toHaveTextContent(
      'Evolução ano a ano dos juros compostos',
    )
    const headers = within(table).getAllByRole('columnheader')
    for (const th of headers) {
      expect(th).toHaveAttribute('scope', 'col')
    }
    const rows = within(table).getAllByRole('row')
    // Header + 2 years
    expect(rows).toHaveLength(3)
    expect(rows[1]!.textContent).toContain('R$ ')
  })

  it('offlineSubmitKeepsInputsAndShowsCalmNotice', async () => {
    const workspace = seedMockFamily()
    mockState.modules[workspace.id] = { learn: true }
    Object.defineProperty(navigator, 'onLine', { value: false, configurable: true })
    const fetchSpy = vi.spyOn(globalThis, 'fetch')

    renderWithProviders(<CompoundSimulatorForm />, {
      path: '/mais/aprender/simuladores/compound',
    })

    const initialInput = screen.getByLabelText('Valor inicial (R$)')
    fireEvent.change(initialInput, { target: { value: '2500,00' } })
    fireEvent.change(screen.getByLabelText('Taxa anual (% a.a.)'), { target: { value: '10,00' } })
    fetchSpy.mockClear()

    fireEvent.click(screen.getByRole('button', { name: 'Simular' }))

    expect(
      await screen.findByText(
        'Sem conexão. Os simuladores calculam no servidor e voltam com o sinal.',
      ),
    ).toBeInTheDocument()
    expect(initialInput).toHaveValue('2500,00')
    const postCalls = fetchSpy.mock.calls.filter(([input, initArg]) => {
      const method = input instanceof Request ? input.method : (initArg?.method ?? 'GET')
      return method.toUpperCase() === 'POST'
    })
    expect(postCalls).toHaveLength(0)
  })

  it('prefillsPersonalInflationWhenIpcaIsAbsentAndSwitchesToUserOnEdit', async () => {
    const workspace = seedMockFamily()
    mockState.modules[workspace.id] = { learn: true, markets: true }
    mockState.learnPrefill[workspace.id] = {
      rates: null,
      reserve: null,
      personalInflation: {
        percent: '6.10',
        windowLabel: '12m',
        sampleSize: 8,
      },
    }

    renderWithProviders(<CompoundSimulatorForm />, {
      path: '/mais/aprender/simuladores/compound',
    })

    const inflationInput = await screen.findByLabelText('Inflação anual opcional (% a.a.)')
    await waitFor(() => expect(inflationInput).toHaveValue('6,10'))

    const inflationField = inflationInput.closest('div')!
    expect(
      within(inflationField).getByText('Inflação da feira nos últimos 12 meses'),
    ).toBeInTheDocument()
    expect(
      within(inflationField).queryByRole('button', { name: /Usar IPCA/ }),
    ).not.toBeInTheDocument()

    fireEvent.change(inflationInput, { target: { value: '5,00' } })
    expect(
      within(inflationField).queryByText('Inflação da feira nos últimos 12 meses'),
    ).not.toBeInTheDocument()
    expect(within(inflationField).getByText('valor informado por você')).toBeInTheDocument()
  })

  it('switchesBetweenIpcaAndPersonalInflationWhenBothAreAvailable', async () => {
    const workspace = seedLearnWithIndicators()
    mockState.modules[workspace.id] = { learn: true, indicators: true, markets: true }
    mockState.learnPrefill[workspace.id] = {
      ...mockState.learnPrefill[workspace.id]!,
      personalInflation: {
        percent: '6.10',
        windowLabel: '12m',
        sampleSize: 8,
      },
    }

    renderWithProviders(<CompoundSimulatorForm />, {
      path: '/mais/aprender/simuladores/compound',
    })

    const inflationInput = await screen.findByLabelText('Inflação anual opcional (% a.a.)')
    await waitFor(() => expect(inflationInput).toHaveValue('4,50'))

    const inflationField = inflationInput.closest('div')!
    expect(within(inflationField).getByText('Banco Central do Brasil')).toBeInTheDocument()

    fireEvent.click(
      within(inflationField).getByRole('button', { name: 'Usar inflação da feira (6,10%)' }),
    )
    expect(inflationInput).toHaveValue('6,10')
    expect(
      within(inflationField).getByText('Inflação da feira nos últimos 12 meses'),
    ).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Simular' }))
    const results = await screen.findByText('Resultado da simulação')
    const section = results.closest('section')!
    expect(within(section).getByText('Poder de compra real')).toBeInTheDocument()
    expect(within(section).getByText('4,85%')).toBeInTheDocument()

    fireEvent.click(
      within(inflationField).getByRole('button', { name: 'Usar IPCA oficial (4,50%)' }),
    )
    expect(inflationInput).toHaveValue('4,50')
    expect(within(inflationField).getByText('Banco Central do Brasil')).toBeInTheDocument()

    // Typing a custom override exposes both presets so either can be restored directly in one click.
    fireEvent.change(inflationInput, { target: { value: '5,00' } })
    expect(within(inflationField).getByText('valor informado por você')).toBeInTheDocument()
    expect(
      within(inflationField).getByRole('button', { name: 'Usar IPCA oficial (4,50%)' }),
    ).toBeInTheDocument()
    expect(
      within(inflationField).getByRole('button', { name: 'Usar inflação da feira (6,10%)' }),
    ).toBeInTheDocument()

    fireEvent.click(
      within(inflationField).getByRole('button', { name: 'Usar IPCA oficial (4,50%)' }),
    )
    expect(inflationInput).toHaveValue('4,50')
    expect(within(inflationField).getByText('Banco Central do Brasil')).toBeInTheDocument()
  })

  it('skipsOutOfRangePersonalInflationPrefillToAvoidGuaranteed422', async () => {
    const workspace = seedMockFamily()
    mockState.modules[workspace.id] = { learn: true, markets: true }
    mockState.learnPrefill[workspace.id] = {
      rates: null,
      reserve: null,
      personalInflation: {
        percent: '-12.00',
        windowLabel: '12m',
        sampleSize: 4,
      },
    }

    renderWithProviders(<CompoundSimulatorForm />, {
      path: '/mais/aprender/simuladores/compound',
    })

    const rateInput = await screen.findByLabelText('Taxa anual (% a.a.)')
    const inflationInput = screen.getByLabelText('Inflação anual opcional (% a.a.)')
    await waitFor(() => expect(inflationInput).toHaveValue(''))
    expect(screen.queryByText(/Inflação da feira/)).not.toBeInTheDocument()

    fireEvent.change(rateInput, { target: { value: '10,00' } })
    fireEvent.click(screen.getByRole('button', { name: 'Simular' }))
    expect(await screen.findByText('Resultado da simulação')).toBeInTheDocument()
  })

  it('hidesPersonalInflationSwitcherWhenAboveSimulatorRange', async () => {
    const workspace = seedLearnWithIndicators()
    mockState.modules[workspace.id] = { learn: true, indicators: true, markets: true }
    mockState.learnPrefill[workspace.id] = {
      ...mockState.learnPrefill[workspace.id]!,
      personalInflation: {
        percent: '150.00',
        windowLabel: '12m',
        sampleSize: 4,
      },
    }

    renderWithProviders(<CompoundSimulatorForm />, {
      path: '/mais/aprender/simuladores/compound',
    })

    const inflationInput = await screen.findByLabelText('Inflação anual opcional (% a.a.)')
    await waitFor(() => expect(inflationInput).toHaveValue('4,50'))
    expect(screen.queryByRole('button', { name: /Usar inflação da feira/ })).not.toBeInTheDocument()
  })

  it('acceptsBoundaryPersonalInflationValues', async () => {
    const workspace = seedMockFamily()
    mockState.modules[workspace.id] = { learn: true, markets: true }
    mockState.learnPrefill[workspace.id] = {
      rates: null,
      reserve: null,
      personalInflation: {
        percent: '-5.00',
        windowLabel: '12m',
        sampleSize: 3,
      },
    }

    renderWithProviders(<CompoundSimulatorForm />, {
      path: '/mais/aprender/simuladores/compound',
    })

    const inflationInput = await screen.findByLabelText('Inflação anual opcional (% a.a.)')
    await waitFor(() => expect(inflationInput).toHaveValue('-5,00'))
    expect(screen.getByText('Inflação da feira nos últimos 12 meses')).toBeInTheDocument()
  })
})
