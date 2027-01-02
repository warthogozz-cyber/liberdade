import { cleanup, fireEvent, screen } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { renderWithProviders } from '@/shared/testing'
import { GlossaryPage } from './GlossaryPage'

afterEach(cleanup)

describe('GlossaryPage', () => {
  it('glossarySearchIgnoresAccentsAndCase', () => {
    const { container } = renderWithProviders(<GlossaryPage />, {
      path: '/mais/aprender/glossario',
    })

    expect(container.querySelectorAll('dt')).toHaveLength(28)
    expect(screen.getByText('28 termos')).toBeInTheDocument()

    const search = screen.getByRole('searchbox', { name: 'Buscar termo ou explicação' })

    fireEvent.change(search, { target: { value: 'credito' } })
    const creditoTerms = [...container.querySelectorAll('dt')].map((el) => el.textContent)
    expect(creditoTerms).toContain('FGC')
    expect(creditoTerms).toContain('LCI e LCA')
    expect(creditoTerms).toContain('Rotativo do cartão')

    fireEvent.change(search, { target: { value: 'liquidez' } })
    expect(screen.getByText('Liquidez')).toBeInTheDocument()

    fireEvent.change(search, { target: { value: 'IPCA' } })
    expect(screen.getByText('IPCA')).toBeInTheDocument()

    fireEvent.change(search, { target: { value: 'xyzzy' } })
    expect(container.querySelectorAll('dt')).toHaveLength(0)
    expect(screen.getByText('Nenhum termo encontrado para esta busca.')).toBeInTheDocument()
  })

  it('hasNoFixedDisclaimer', () => {
    renderWithProviders(<GlossaryPage />, { path: '/mais/aprender/glossario' })

    expect(screen.queryByRole('note')).not.toBeInTheDocument()
    expect(screen.getByText(/não é recomendação de investimento/i)).toBeInTheDocument()
  })
})
