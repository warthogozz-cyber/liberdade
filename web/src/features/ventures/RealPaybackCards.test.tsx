import { cleanup, screen } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import type { ActualVsPlanned } from '@/shared/api/ventures'
import { registerMessages } from '@/shared/i18n'
import { renderWithProviders } from '@/shared/testing'
import { venturesMessages } from './messages.pt-BR'
import { RealPaybackCards } from './RealPaybackCards'

registerMessages(venturesMessages)
afterEach(cleanup)

const brl = (amount: string) => ({ amount, currency: 'BRL' })
const planned: ActualVsPlanned['planned'] = {
  initialInvestment: brl('800.00'),
  paybackMonths: 2,
  paybackUnits: null,
  paybackState: 'MONTHS',
}

function show(real: ActualVsPlanned['real']) {
  renderWithProviders(<RealPaybackCards planned={planned} real={real} />)
}

describe('RealPaybackCards', () => {
  it('paidBack', () => {
    show({ state: 'PAID_BACK', months: 3, units: null, investment: brl('900.00'), missing: null })

    expect(screen.getByText('se pagou em 3 meses')).toBeVisible()
    expect(screen.getByText('2 meses')).toBeVisible()
    expect(screen.getByText(/R\$\s900,00/)).toBeVisible()
  })

  it('notYet', () => {
    show({
      state: 'NOT_YET',
      months: null,
      units: null,
      investment: brl('900.00'),
      missing: brl('500.00'),
    })

    expect(screen.getByText(/ainda não se pagou: faltam R\$\s500,00/)).toBeVisible()
    expect(screen.queryByText(/se pagou em/)).not.toBeInTheDocument()
  })

  it('neverNegativeShowsTheTip', () => {
    show({ state: 'NEVER_NEGATIVE', months: null, units: null, investment: null, missing: null })

    expect(screen.getByText('o resultado ficou positivo desde o início')).toBeVisible()
    expect(
      screen.getByText('Marque também as compras do começo para ver o investimento real.'),
    ).toBeVisible()
  })

  it('noData', () => {
    show({ state: 'NO_DATA', months: null, units: null, investment: null, missing: null })

    expect(screen.getByText('nenhum lançamento marcado ainda')).toBeVisible()
  })

  it('actualVsPlannedSeasonShowsSingleTotalAndEmptyMonthlyPlan', () => {
    const seasonPlanned: ActualVsPlanned['planned'] = {
      initialInvestment: brl('260.00'),
      paybackMonths: null,
      paybackUnits: 19,
      paybackState: 'UNITS',
    }
    const { rerender } = renderWithProviders(
      <RealPaybackCards
        periodKind="SEASON"
        planned={seasonPlanned}
        real={{
          state: 'PAID_BACK',
          months: null,
          units: 19,
          investment: brl('260.00'),
          missing: null,
        }}
      />,
    )

    expect(screen.getByText('Se paga na unidade 19')).toBeVisible()
    expect(screen.getByText('Se pagou na unidade 19')).toBeVisible()

    rerender(
      <RealPaybackCards
        periodKind="SEASON"
        planned={seasonPlanned}
        real={{
          state: 'PAID_BACK',
          months: null,
          units: null,
          investment: brl('260.00'),
          missing: null,
        }}
      />,
    )
    expect(screen.getByText('Se pagou nesta temporada')).toBeVisible()

    rerender(
      <RealPaybackCards
        periodKind="SEASON"
        planned={seasonPlanned}
        real={{
          state: 'NOT_YET',
          months: null,
          units: null,
          investment: brl('260.00'),
          missing: brl('160.00'),
        }}
      />,
    )
    expect(screen.getByText(/Ainda não se pagou: faltam R\$\s160,00/)).toBeVisible()
  })
})
