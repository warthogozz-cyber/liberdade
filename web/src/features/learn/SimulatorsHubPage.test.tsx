import { cleanup, screen } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { renderWithProviders } from '@/shared/testing'
import { SimulatorPlaceholderPage } from './SimulatorPlaceholderPage'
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

  it('placeholderRendersDisclaimerAndBcbLink', () => {
    renderWithProviders(<SimulatorPlaceholderPage />, {
      path: '/mais/aprender/simuladores/:kind',
      route: '/mais/aprender/simuladores/compound',
    })

    expect(screen.getByRole('note')).toHaveTextContent(
      'Conteúdo educativo. Não é recomendação de investimento.',
    )
    expect(
      screen.getByRole('link', { name: 'Abrir Calculadora do Cidadão (BCB)' }),
    ).toHaveAttribute('href', 'https://www3.bcb.gov.br/CALCIDADAO/')
  })
})
