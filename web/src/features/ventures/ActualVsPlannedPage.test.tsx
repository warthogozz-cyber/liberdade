import { cleanup, screen } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { afterEach, describe, expect, it } from 'vitest'
import { prdExampleVenture, seedMockFamily, seedVentureFixture } from '@/mocks/data'
import { server } from '@/mocks/server'
import { API_URL } from '@/shared/api'
import { renderWithProviders } from '@/shared/testing'
import { ActualVsPlannedPage } from './ActualVsPlannedPage'

afterEach(cleanup)

describe('ActualVsPlannedPage', () => {
  it('helpText', async () => {
    localStorage.setItem('liberdade.tips', 'on')
    const workspace = seedMockFamily()
    const venture = prdExampleVenture({ status: 'ACTIVE', startedOn: '2026-10-01' })
    seedVentureFixture(workspace, venture)
    renderWithProviders(<ActualVsPlannedPage />, {
      path: '/mais/projetos/:id/real',
      route: `/mais/projetos/${venture.id}/real`,
    })

    expect(await screen.findByRole('note')).toHaveTextContent(
      'Real é o que os lançamentos marcados mostram. Previsto é o que você planejou.',
    )
  })

  it('linksToFilteredTransactions', async () => {
    const workspace = seedMockFamily()
    const venture = prdExampleVenture({ status: 'ACTIVE', startedOn: '2026-10-01' })
    seedVentureFixture(workspace, venture)
    renderWithProviders(<ActualVsPlannedPage />, {
      path: '/mais/projetos/:id/real',
      route: `/mais/projetos/${venture.id}/real`,
    })

    const link = await screen.findByRole('link', { name: 'Ver lançamentos do projeto' })
    expect(link).toHaveAttribute(
      'href',
      `/lancamentos?projeto=${venture.id}&mes=${new Date().toISOString().slice(0, 7)}`,
    )
    expect(await screen.findByRole('table')).toBeVisible()
    expect(screen.getByText('Status do projeto: Em andamento')).toBeVisible()
  })

  it('opensTheNewestMonthOfAClosedProject', async () => {
    const workspace = seedMockFamily()
    const venture = prdExampleVenture({ status: 'CLOSED', startedOn: '2026-03-01' })
    seedVentureFixture(workspace, venture)
    const brl = (amount: string) => ({ amount, currency: 'BRL' })
    const month = (value: string) => ({
      month: value,
      income: brl('0.00'),
      expense: brl('0.00'),
      result: brl('0.00'),
      plannedIncome: null,
      plannedCost: null,
      plannedResult: null,
      comparison: null,
      difference: null,
      productSales: [],
      otherIncome: brl('0.00'),
    })
    server.use(
      http.get(`${API_URL}/v1/workspaces/:ws/ventures/:id/actual-vs-planned`, () =>
        HttpResponse.json({
          periodKind: 'MONTHLY',
          seasonStartsOn: null,
          seasonEndsOn: null,
          currency: 'BRL',
          planned: {
            initialInvestment: venture.figures.initialInvestment,
            paybackMonths: venture.figures.paybackMonths,
            paybackUnits: null,
            paybackState: venture.figures.paybackState,
          },
          real: { state: 'NO_DATA', months: null, units: null, investment: null, missing: null },
          months: [month('2026-05'), month('2026-04'), month('2026-03')],
          totals: {
            income: brl('0.00'),
            expense: brl('0.00'),
            result: brl('0.00'),
            plannedIncome: null,
            plannedCost: null,
            plannedResult: null,
            comparison: null,
            difference: null,
          },
          productSales: [],
          otherIncome: brl('0.00'),
        }),
      ),
    )
    renderWithProviders(<ActualVsPlannedPage />, {
      path: '/mais/projetos/:id/real',
      route: `/mais/projetos/${venture.id}/real`,
    })

    const link = await screen.findByRole('link', { name: 'Ver lançamentos do projeto' })
    expect(link).toHaveAttribute('href', `/lancamentos?projeto=${venture.id}&mes=2026-05`)
  })

  it('realPaybackShowsPaidBackOnUnit9', async () => {
    const workspace = seedMockFamily()
    const venture = prdExampleVenture({
      status: 'ACTIVE',
      startedOn: '2026-10-01',
      periodKind: 'SEASON',
      seasonStartsOn: '2026-11-01',
      seasonEndsOn: '2026-12-24',
    })
    seedVentureFixture(workspace, venture)
    const brl = (amount: string) => ({ amount, currency: 'BRL' })
    server.use(
      http.get(`${API_URL}/v1/workspaces/:ws/ventures/:id/actual-vs-planned`, () =>
        HttpResponse.json({
          periodKind: 'SEASON',
          seasonStartsOn: '2026-11-01',
          seasonEndsOn: '2026-12-24',
          currency: 'BRL',
          planned: {
            initialInvestment: brl('260.00'),
            paybackMonths: null,
            paybackUnits: 19,
            paybackState: 'UNITS',
          },
          real: {
            state: 'PAID_BACK',
            months: null,
            units: 9,
            investment: brl('260.00'),
            missing: null,
          },
          months: [],
          totals: {
            income: brl('347.00'),
            expense: brl('260.00'),
            result: brl('87.00'),
            plannedIncome: brl('3300.00'),
            plannedCost: brl('1637.00'),
            plannedResult: brl('1663.00'),
            comparison: 'BELOW',
            difference: brl('1576.00'),
          },
          productSales: [
            {
              productId: 'p1',
              productName: 'Chocotone 250 g',
              unitsSold: 9,
              plannedUnits: 100,
              revenue: brl('297.00'),
            },
          ],
          otherIncome: brl('50.00'),
        }),
      ),
    )
    renderWithProviders(<ActualVsPlannedPage />, {
      path: '/mais/projetos/:id/real',
      route: `/mais/projetos/${venture.id}/real`,
    })

    expect(await screen.findByText('Se pagou na unidade 9')).toBeVisible()
    expect(screen.getByRole('table', { name: 'Vendas por produto' })).toBeVisible()
    expect(screen.getByText('Outras receitas do projeto')).toBeVisible()
  })
})
