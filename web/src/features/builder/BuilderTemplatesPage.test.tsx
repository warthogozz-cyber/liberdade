import { cleanup, fireEvent, screen, waitFor } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { mockState, seedMockFamily } from '@/mocks/data'
import { renderWithProviders } from '@/shared/testing'
import { BuilderTemplatesPage } from './BuilderTemplatesPage'

afterEach(cleanup)

describe('BuilderTemplatesPage', () => {
  it('rendersFiveTemplatesAndCreatesBoard', async () => {
    const workspace = seedMockFamily()
    mockState.modules[workspace.id] = { builder: true }

    const { router } = renderWithProviders(<BuilderTemplatesPage />, {
      path: '/mais/construtor/modelos',
    })

    expect(await screen.findByText('Rateio de contas da casa')).toBeInTheDocument()
    expect(screen.getByText('Orçamento de reforma ou obra')).toBeInTheDocument()
    expect(screen.getByText('Planejamento de viagem ou evento')).toBeInTheDocument()
    expect(screen.getByText('Custo anual de veículo ou pet')).toBeInTheDocument()
    expect(screen.getByText('Comparador à vista vs. financiado')).toBeInTheDocument()
    expect(screen.getByText('Uso educativo')).toBeInTheDocument()

    const useButtons = screen.getAllByRole('button', { name: 'Usar modelo' })
    expect(useButtons).toHaveLength(5)

    fireEvent.click(useButtons[0]!)

    await waitFor(() => {
      expect(router.state.location.pathname).toMatch(/^\/mais\/construtor\/[0-9a-f-]+$/)
    })
    expect(mockState.builderBoards[workspace.id]).toHaveLength(1)
  })
})
