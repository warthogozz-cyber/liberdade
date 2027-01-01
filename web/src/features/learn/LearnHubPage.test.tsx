import { cleanup, screen, within } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { mockState, seedMockFamily } from '@/mocks/data'
import { renderWithProviders } from '@/shared/testing'
import { LearnHubPage } from './LearnHubPage'

afterEach(cleanup)

describe('LearnHubPage', () => {
  it('youthSeesAllowanceTrackFirstAndKeepsLearningAccess', async () => {
    const workspace = seedMockFamily()
    workspace.role = 'YOUTH'
    mockState.modules[workspace.id] = { learn: true }
    renderWithProviders(<LearnHubPage />, { path: '/mais/aprender' })

    expect(await screen.findByText('Em destaque para você')).toBeInTheDocument()
    const youthTracks = screen.getByRole('region', { name: 'Trilhas de aprendizagem' })
    const youthHeadings = within(youthTracks)
      .getAllByRole('heading', { level: 3 })
      .map((el) => el.textContent)
    expect(youthHeadings[0]).toBe('Mesada e meu primeiro dinheiro')
    expect(youthHeadings).toHaveLength(5)

    cleanup()

    workspace.role = 'OWNER'
    renderWithProviders(<LearnHubPage />, { path: '/mais/aprender' })

    const ownerTracks = await screen.findByRole('region', { name: 'Trilhas de aprendizagem' })
    const ownerHeadings = within(ownerTracks)
      .getAllByRole('heading', { level: 3 })
      .map((el) => el.textContent)
    expect(ownerHeadings[0]).toBe('Organizar o mês sem aperto')
    expect(ownerHeadings[4]).toBe('Mesada e meu primeiro dinheiro')
  })

  it('rendersDisclaimerTourAnchorsAndProgress', async () => {
    const workspace = seedMockFamily()
    mockState.modules[workspace.id] = { learn: true }
    mockState.learnProgress[workspace.id] = {
      'organizar-o-mes': {
        'olhar-entradas-e-saidas': '2026-12-28T12:00:00Z',
        'separar-fixos-e-variaveis': '2026-12-28T12:10:00Z',
      },
      'mesada-e-jovens': {
        'combinar-a-mesada': '2026-12-28T12:20:00Z',
      },
    }
    const { container } = renderWithProviders(<LearnHubPage />, { path: '/mais/aprender' })

    expect(screen.getByRole('note')).toHaveTextContent(
      'Conteúdo educativo. Não é recomendação de investimento.',
    )
    expect(await screen.findByText('3 de 25 lições feitas')).toBeInTheDocument()
    expect(container.querySelector('[data-tour="learn-tracks"]')).not.toBeNull()
    expect(container.querySelector('[data-tour="learn-simulators"]')).not.toBeNull()
    expect(container.querySelector('[data-tour="learn-references"]')).not.toBeNull()
    expect(screen.getByRole('link', { name: /Simuladores educativos/ })).toHaveAttribute(
      'href',
      '/mais/aprender/simuladores',
    )
    expect(screen.getByRole('link', { name: /Referências oficiais/ })).toHaveAttribute(
      'href',
      '/mais/aprender/referencias',
    )
    expect(screen.getByRole('link', { name: /Glossário/ })).toHaveAttribute(
      'href',
      '/mais/aprender/glossario',
    )
  })
})
