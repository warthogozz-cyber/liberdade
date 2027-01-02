import { cleanup, fireEvent, screen, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { mockState, seedMockFamily } from '@/mocks/data'
import { server } from '@/mocks/server'
import { renderWithProviders } from '@/shared/testing'
import { BoardPage } from './BoardPage'

const BOARD_ID = '0192f3a4-0000-7000-8000-00000000b101'

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
})

function seedRateioBoard(workspaceId: string) {
  const now = '2026-11-20T12:00:00Z'
  mockState.builderBoards[workspaceId] = [
    {
      id: BOARD_ID,
      title: 'Rateio da casa',
      description: 'Contas mensais',
      templateSlug: 'rateio-casa',
      schemaVersion: 1,
      definition: {
        schemaVersion: 1,
        variables: [
          {
            slug: 'pessoas',
            label: 'Pessoas na casa',
            type: 'NUMBER',
            mode: 'MANUAL',
            value: '2',
            formula: null,
            binding: null,
          },
        ],
        tables: [
          {
            slug: 'contas',
            title: 'Contas do mês',
            columns: [
              { slug: 'item', label: 'Conta', type: 'TEXT', format: 'TEXT', formula: null },
              { slug: 'valor', label: 'Valor', type: 'MONEY', format: 'MONEY', formula: null },
            ],
            rows: [
              { id: 'r1', cells: { item: 'Aluguel', valor: '2000' } },
              { id: 'r2', cells: { item: 'Luz', valor: '400' } },
            ],
          },
        ],
        summaries: [
          {
            slug: 'total_casa',
            label: 'Total das contas',
            format: 'MONEY',
            formula: 'SOMA(contas.valor)',
          },
          {
            slug: 'por_pessoa_igual',
            label: 'Divisão igual',
            format: 'MONEY',
            formula: 'SEERRO(total_casa / pessoas; 0)',
          },
        ],
        chart: null,
      },
      evaluated: {
        variables: {},
        tables: {},
        summaries: {},
        hasErrors: false,
        cycleNodes: [],
        hasOfficialIndicators: false,
      },
      archivedAt: null,
      version: 3,
      createdAt: now,
      updatedAt: now,
    },
  ]
}

function renderBoard() {
  return renderWithProviders(<BoardPage />, {
    path: '/mais/construtor/:id',
    route: `/mais/construtor/${BOARD_ID}`,
  })
}

describe('BoardPage', () => {
  it('recalculatesInstantlyOnEditAndSavesWithVersion', async () => {
    const workspace = seedMockFamily()
    mockState.modules[workspace.id] = { builder: true }
    seedRateioBoard(workspace.id)

    let sentVersion: number | undefined
    server.use(
      http.put(
        `*/v1/workspaces/${workspace.id}/builder/boards/${BOARD_ID}`,
        async ({ request }) => {
          const body = (await request.json()) as {
            version: number
            title: string
            definition: unknown
          }
          sentVersion = body.version
          const current = mockState.builderBoards[workspace.id]![0]!
          const updated = { ...current, title: body.title, version: current.version + 1 }
          mockState.builderBoards[workspace.id] = [updated]
          return HttpResponse.json(updated)
        },
      ),
    )

    renderBoard()

    // Initial: 2400 / 2 = R$ 1.200,00
    expect(await screen.findByText(/R\$\s*1\.200,00/)).toBeInTheDocument()

    // Edit pessoas from 2 -> 4: recalculates synchronously to R$ 600,00 without network
    const pessoasInput = screen.getByRole('textbox', { name: /Pessoas na casa/ })
    fireEvent.change(pessoasInput, { target: { value: '4' } })
    expect(screen.getByText(/R\$\s*600,00/)).toBeInTheDocument()

    // Save sends PUT with current version 3
    fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(sentVersion).toBe(3))
    expect(await screen.findByText('Alterações salvas.')).toBeInTheDocument()
  })

  it('viewerWhatIfSimulatesInMemoryWithoutWriteRequestsAndResets', async () => {
    const workspace = seedMockFamily()
    workspace.role = 'VIEWER'
    mockState.modules[workspace.id] = { builder: true }
    seedRateioBoard(workspace.id)

    let writeCalled = false
    server.use(
      http.put(`*/v1/workspaces/${workspace.id}/builder/boards/${BOARD_ID}`, () => {
        writeCalled = true
        return HttpResponse.json({}, { status: 500 })
      }),
      http.post(`*/v1/workspaces/${workspace.id}/builder/*`, () => {
        writeCalled = true
        return HttpResponse.json({}, { status: 500 })
      }),
    )

    renderBoard()

    expect(await screen.findByText(/R\$\s*1\.200,00/)).toBeInTheDocument()
    expect(
      screen.getByText(
        'Modo simulação — suas alterações ficam só neste aparelho e não mudam o quadro da família.',
      ),
    ).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Salvar' })).not.toBeInTheDocument()

    // Edit variable in memory -> updates to R$ 600,00
    const pessoasInput = screen.getByRole('textbox', { name: /Pessoas na casa/ })
    fireEvent.change(pessoasInput, { target: { value: '4' } })
    expect(screen.getByText(/R\$\s*600,00/)).toBeInTheDocument()
    expect(writeCalled).toBe(false)

    // Reset back to family values
    fireEvent.click(screen.getByRole('button', { name: 'Voltar aos valores da família' }))
    expect(screen.getByText(/R\$\s*1\.200,00/)).toBeInTheDocument()
    expect(writeCalled).toBe(false)
  })

  it('handles409ConflictAndOfflineGracefully', async () => {
    const workspace = seedMockFamily()
    mockState.modules[workspace.id] = { builder: true }
    seedRateioBoard(workspace.id)

    let putCalls = 0
    server.use(
      http.put(`*/v1/workspaces/${workspace.id}/builder/boards/${BOARD_ID}`, () => {
        putCalls++
        return HttpResponse.json(
          {
            type: 'https://liberdade.app/errors/builder.version-conflict',
            title: 'Conflict',
            status: 409,
            detail: 'Este quadro mudou em outro aparelho.',
            code: 'builder.version-conflict',
          },
          { status: 409 },
        )
      }),
    )

    renderBoard()
    expect(await screen.findByText(/R\$\s*1\.200,00/)).toBeInTheDocument()

    // Simulate offline: does not send PUT and preserves edited draft
    vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(false)
    fireEvent(window, new Event('offline'))

    const pessoasInput = screen.getByRole('textbox', { name: /Pessoas na casa/ })
    fireEvent.change(pessoasInput, { target: { value: '4' } })
    fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(
      await screen.findByText(
        'Sem conexão. Suas alterações continuam na tela e podem ser salvas quando o sinal voltar.',
      ),
    ).toBeInTheDocument()
    expect(putCalls).toBe(0)
    expect(screen.getByText(/R\$\s*600,00/)).toBeInTheDocument()

    // Back online -> 409 conflict banner with reload button
    vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(true)
    fireEvent(window, new Event('online'))
    fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByText('Este quadro mudou em outro aparelho.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Recarregar versão atual' })).toBeInTheDocument()
    expect(putCalls).toBe(1)
  })

  it('showsClearInlineErrorForCycleAndDivZero', async () => {
    const workspace = seedMockFamily()
    mockState.modules[workspace.id] = { builder: true }
    const now = '2026-11-20T12:00:00Z'
    mockState.builderBoards[workspace.id] = [
      {
        id: BOARD_ID,
        title: 'Quadro com erros',
        description: null,
        templateSlug: null,
        schemaVersion: 1,
        definition: {
          schemaVersion: 1,
          variables: [
            {
              slug: 'a',
              label: 'A',
              type: 'NUMBER',
              mode: 'FORMULA',
              value: null,
              formula: 'b + 1',
              binding: null,
            },
            {
              slug: 'b',
              label: 'B',
              type: 'NUMBER',
              mode: 'FORMULA',
              value: null,
              formula: 'a + 1',
              binding: null,
            },
          ],
          tables: [],
          summaries: [
            { slug: 'div', label: 'Divisão', format: 'NUMBER', formula: '1 / 0' },
            { slug: 'ok', label: 'Saudável', format: 'NUMBER', formula: '40 + 2' },
          ],
          chart: null,
        },
        evaluated: {
          variables: {},
          tables: {},
          summaries: {},
          hasErrors: true,
          cycleNodes: ['var:a', 'var:b'],
          hasOfficialIndicators: false,
        },
        archivedAt: null,
        version: 1,
        createdAt: now,
        updatedAt: now,
      },
    ]

    renderBoard()

    expect(await screen.findByText('Divisão por zero')).toBeInTheDocument()
    expect(screen.getAllByText('Dependência circular').length).toBeGreaterThanOrEqual(2)
    expect(screen.getByText('42')).toBeInTheDocument()
  })

  it('officialIndicatorBindingShowsSourceStampAndDisclaimerAndWorksOffline', async () => {
    const workspace = seedMockFamily()
    mockState.modules[workspace.id] = { builder: true, indicators: true }
    const now = '2026-11-24T11:30:02Z'
    mockState.builderBoards[workspace.id] = [
      {
        id: BOARD_ID,
        title: 'Simulação com Selic',
        description: null,
        templateSlug: null,
        schemaVersion: 1,
        definition: {
          schemaVersion: 1,
          variables: [
            {
              slug: 'selic',
              label: 'Selic',
              type: 'PERCENT',
              mode: 'CONNECTED',
              value: null,
              formula: null,
              binding: {
                source: 'INDICATOR_SELIC_TARGET',
                fallbackValue: '10.00',
                snapshot: {
                  value: '15.00',
                  referenceDate: '2026-11-24',
                  sourceName: 'Banco Central do Brasil',
                  sourceUrl: 'https://www.bcb.gov.br',
                  updatedAt: now,
                  stale: true,
                  unavailable: false,
                },
              },
            },
          ],
          tables: [],
          summaries: [
            {
              slug: 'dobro_selic',
              label: 'Dobro da Selic',
              format: 'PERCENT',
              formula: 'selic * 2',
            },
          ],
          chart: null,
        },
        evaluated: {
          variables: {},
          tables: {},
          summaries: {},
          hasErrors: false,
          cycleNodes: [],
          hasOfficialIndicators: true,
        },
        archivedAt: null,
        version: 1,
        createdAt: now,
        updatedAt: now,
      },
    ]

    vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(false)
    renderBoard()

    expect(
      await screen.findByText('Conteúdo educativo. Não é recomendação de investimento.'),
    ).toBeInTheDocument()
    expect(screen.getByText('Banco Central do Brasil')).toBeInTheDocument()
    expect(screen.getByText('desatualizado')).toBeInTheDocument()
    expect(screen.getByText('30,00%')).toBeInTheDocument()
    expect(screen.getByText(/Último valor salvo em/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Atualizar valores conectados' })).toBeDisabled()
  })
})
