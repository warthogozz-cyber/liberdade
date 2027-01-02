import { cleanup, screen } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { mockState, seedMockFamily } from '@/mocks/data'
import { renderWithProviders } from '@/shared/testing'
import { BuilderHubPage } from './BuilderHubPage'

afterEach(cleanup)

function seedBoards(workspaceId: string) {
  const now = '2026-11-20T12:00:00Z'
  const emptyDef = { schemaVersion: 1, variables: [], tables: [], summaries: [], chart: null }
  const emptyEval = {
    variables: {},
    tables: {},
    summaries: {},
    hasErrors: false,
    cycleNodes: [],
    hasOfficialIndicators: false,
  }
  mockState.builderBoards[workspaceId] = [
    {
      id: '0192f3a4-0000-7000-8000-00000000b001',
      title: 'Rateio da casa',
      description: 'Contas mensais',
      templateSlug: 'rateio-casa',
      schemaVersion: 1,
      definition: emptyDef,
      evaluated: emptyEval,
      archivedAt: null,
      version: 1,
      createdAt: now,
      updatedAt: now,
    },
    {
      id: '0192f3a4-0000-7000-8000-00000000b002',
      title: 'Viagem de julho',
      description: null,
      templateSlug: null,
      schemaVersion: 1,
      definition: emptyDef,
      evaluated: emptyEval,
      archivedAt: null,
      version: 1,
      createdAt: now,
      updatedAt: now,
    },
    {
      id: '0192f3a4-0000-7000-8000-00000000b003',
      title: 'Reforma antiga',
      description: null,
      templateSlug: null,
      schemaVersion: 1,
      definition: emptyDef,
      evaluated: emptyEval,
      archivedAt: now,
      version: 1,
      createdAt: now,
      updatedAt: now,
    },
  ]
}

describe('BuilderHubPage', () => {
  it('listsBoardsRespectsFreeCapAndHidesMutationsForViewer', async () => {
    const workspace = seedMockFamily()
    mockState.modules[workspace.id] = { builder: true }
    seedBoards(workspace.id)

    const { container } = renderWithProviders(<BuilderHubPage />, { path: '/mais/construtor' })

    expect(await screen.findByText('Rateio da casa')).toBeInTheDocument()
    expect(screen.getByText('Viagem de julho')).toBeInTheDocument()
    expect(screen.getByText(/Quadros arquivados/)).toBeInTheDocument()

    // 3 tour anchors present
    expect(container.querySelector('[data-tour="builder-boards"]')).not.toBeNull()
    expect(container.querySelector('[data-tour="builder-templates"]')).not.toBeNull()
    expect(container.querySelector('[data-tour="builder-formulas"]')).not.toBeNull()

    // Free cap reached (2 of 2) -> calm notice + plan link + create disabled
    expect(screen.getByText(/Limite de 2 quadros ativos/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Ver plano Família' })).toHaveAttribute(
      'href',
      '/mais/plano',
    )
    expect(screen.getByRole('button', { name: 'Novo quadro em branco' })).toBeDisabled()
  })

  it('hidesMutationButtonsForViewer', async () => {
    const workspace = seedMockFamily()
    workspace.role = 'VIEWER'
    mockState.modules[workspace.id] = { builder: true }
    seedBoards(workspace.id)

    renderWithProviders(<BuilderHubPage />, { path: '/mais/construtor' })

    expect(await screen.findByText('Rateio da casa')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Novo quadro em branco' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Duplicar' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Arquivar' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Excluir' })).not.toBeInTheDocument()
  })
})
