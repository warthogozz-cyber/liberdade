import { cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { mockState, seedMockFamily } from '@/mocks/data'
import { renderWithProviders } from '@/shared/testing'
import { TrackPage } from './TrackPage'

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
  Object.defineProperty(navigator, 'onLine', { value: true, configurable: true })
})

function renderTrack(slug: string) {
  return renderWithProviders(<TrackPage />, {
    path: '/mais/aprender/trilhas/:slug',
    route: `/mais/aprender/trilhas/${slug}`,
  })
}

describe('TrackPage', () => {
  it('togglesLessonProgressOnline', async () => {
    const workspace = seedMockFamily()
    mockState.modules[workspace.id] = { learn: true }
    renderTrack('organizar-o-mes')

    const lesson = await screen.findByRole('article', { name: 'Olhar entradas e saídas' })
    const markButton = within(lesson).getByRole('button', { name: 'Marcar como feita' })
    fireEvent.click(markButton)

    await waitFor(() =>
      expect(within(lesson).getByRole('button', { name: 'Feita' })).toHaveAttribute(
        'aria-pressed',
        'true',
      ),
    )
    expect(
      mockState.learnProgress[workspace.id]?.['organizar-o-mes']?.['olhar-entradas-e-saidas'],
    ).toBeDefined()

    fireEvent.click(within(lesson).getByRole('button', { name: 'Feita' }))

    await waitFor(() =>
      expect(within(lesson).getByRole('button', { name: 'Marcar como feita' })).toHaveAttribute(
        'aria-pressed',
        'false',
      ),
    )
    expect(mockState.learnProgress[workspace.id]?.['organizar-o-mes']).toBeUndefined()
  })

  it('lessonToggleShowsCalmNoticeWhenOffline', async () => {
    const workspace = seedMockFamily()
    mockState.modules[workspace.id] = { learn: true }
    Object.defineProperty(navigator, 'onLine', { value: false, configurable: true })
    const fetchSpy = vi.spyOn(globalThis, 'fetch')

    renderTrack('organizar-o-mes')

    const lesson = await screen.findByRole('article', { name: 'Olhar entradas e saídas' })
    fetchSpy.mockClear()
    fireEvent.click(within(lesson).getByRole('button', { name: 'Marcar como feita' }))

    expect(
      await screen.findByText('Sem conexão. Marcar lições como feitas volta com o sinal.'),
    ).toBeInTheDocument()
    const writeCalls = fetchSpy.mock.calls.filter(([, init]) => {
      const method = (init?.method ?? 'GET').toUpperCase()
      return method === 'PUT' || method === 'DELETE'
    })
    expect(writeCalls).toHaveLength(0)
  })

  it('showsDisclaimerOnlyOnFixedIncomeAndHidesAdultLinksForYouth', async () => {
    const workspace = seedMockFamily()
    workspace.role = 'OWNER'
    mockState.modules[workspace.id] = { learn: true, planning: true }

    renderTrack('renda-fixa-basico')
    expect(await screen.findByRole('note')).toHaveTextContent(
      'Conteúdo educativo. Não é recomendação de investimento.',
    )

    cleanup()

    workspace.role = 'YOUTH'
    renderTrack('organizar-o-mes')
    expect(
      await screen.findByRole('heading', { level: 1, name: 'Organizar o mês sem aperto' }),
    ).toBeInTheDocument()
    expect(screen.queryByRole('note')).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Abrir Orçamento' })).not.toBeInTheDocument()
    expect(screen.getByText(/não é recomendação de investimento/i)).toBeInTheDocument()

    cleanup()

    workspace.role = 'OWNER'
    renderTrack('organizar-o-mes')
    expect(await screen.findByRole('link', { name: 'Abrir Orçamento' })).toHaveAttribute(
      'href',
      '/planejar/orcamento',
    )
  })
})
