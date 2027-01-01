import { cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { afterEach, describe, expect, it } from 'vitest'
import { FAKE_PRODUCTS, mockState, seedMockFamily } from '@/mocks/data'
import { server } from '@/mocks/server'
import { API_URL } from '@/shared/api'
import { renderWithProviders } from '@/shared/testing'
import { ListTemplatesPage } from './ListTemplatesPage'

afterEach(cleanup)

type Role = 'OWNER' | 'ADULT' | 'YOUTH' | 'VIEWER'

const ROOT = `${API_URL}/v1/workspaces/:ws/markets/list/templates`
const TPL_1 = '00000000-0000-4000-8000-00000000f001'

function sampleTemplate(overrides?: Partial<{ id: string; name: string }>) {
  return {
    id: overrides?.id ?? TPL_1,
    name: overrides?.name ?? 'Compra do mês',
    createdAt: '2026-11-20T12:00:00Z',
    updatedAt: '2026-11-20T12:00:00Z',
    items: [
      {
        productId: FAKE_PRODUCTS[0]!.id,
        name: FAKE_PRODUCTS[0]!.name,
        unit: FAKE_PRODUCTS[0]!.unit,
        quantity: '2',
        position: 0,
      },
      {
        productId: FAKE_PRODUCTS[1]!.id,
        name: FAKE_PRODUCTS[1]!.name,
        unit: FAKE_PRODUCTS[1]!.unit,
        quantity: '1',
        position: 1,
      },
    ],
  }
}

function render(role: Role = 'OWNER') {
  const workspace = seedMockFamily()
  workspace.role = role
  mockState.modules[workspace.id] = { markets: true }
  mockState.markets[workspace.id] = {
    family: [],
    home: null,
    osmLinks: {},
    archivedOsm: [],
  }
  return renderWithProviders(<ListTemplatesPage />, {
    path: '/mais/feira/modelos',
    route: '/mais/feira/modelos',
  })
}

describe('ListTemplatesPage', () => {
  it('helpText', async () => {
    localStorage.setItem('liberdade.tips', 'on')
    server.use(http.get(ROOT, () => HttpResponse.json({ templates: [] })))
    render()

    expect(await screen.findByRole('note')).toHaveTextContent(
      'Guarde cestas que a família repete. Aplicar copia só os itens que ainda não estão na lista.',
    )
  })

  it('youthCanApplyButCannotCreateEditOrDelete', async () => {
    let appliedId: string | null = null
    server.use(
      http.get(ROOT, () => HttpResponse.json({ templates: [sampleTemplate()] })),
      http.post(`${ROOT}/:id/apply`, ({ params }) => {
        appliedId = String(params.id)
        return HttpResponse.json({ templateId: appliedId, addedCount: 2, skippedCount: 1 })
      }),
    )
    render('YOUTH')

    expect(await screen.findByText('Compra do mês')).toBeVisible()
    expect(screen.queryByRole('button', { name: 'Novo modelo' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Editar' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Excluir' })).not.toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Aplicar na lista' }))
    expect(await screen.findByRole('status')).toHaveTextContent(
      '2 itens adicionados. 1 já estava na lista.',
    )
    expect(appliedId).toBe(TPL_1)
  })

  it('viewerOnlyReadsTemplates', async () => {
    server.use(http.get(ROOT, () => HttpResponse.json({ templates: [sampleTemplate()] })))
    render('VIEWER')

    expect(await screen.findByText('Compra do mês')).toBeVisible()
    expect(screen.queryByRole('button', { name: 'Aplicar na lista' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Novo modelo' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Editar' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Excluir' })).not.toBeInTheDocument()
  })

  it('ownerCreatesEditsAndDeletesTemplate', async () => {
    let templates = [sampleTemplate()]
    let createdBody: unknown = null
    let patchedBody: unknown = null
    let deletedId: string | null = null

    server.use(
      http.get(ROOT, () => HttpResponse.json({ templates })),
      http.post(ROOT, async ({ request }) => {
        createdBody = await request.json()
        const body = createdBody as {
          name: string
          items: Array<{ productId: string; quantity: string }>
        }
        const created = {
          id: '00000000-0000-4000-8000-00000000f002',
          name: body.name,
          createdAt: '2026-11-21T12:00:00Z',
          updatedAt: '2026-11-21T12:00:00Z',
          items: body.items.map((item, idx) => {
            const prod = FAKE_PRODUCTS.find((p) => p.id === item.productId)!
            return { ...item, name: prod.name, unit: prod.unit, position: idx }
          }),
        }
        templates = [...templates, created]
        return HttpResponse.json(created, { status: 201 })
      }),
      http.patch(`${ROOT}/:id`, async ({ params, request }) => {
        patchedBody = await request.json()
        const body = patchedBody as {
          name: string
          items: Array<{ productId: string; quantity: string }>
        }
        const target = templates.find((t) => t.id === params.id)!
        const updated = {
          ...target,
          name: body.name,
          items: body.items.map((item, idx) => {
            const prod = FAKE_PRODUCTS.find((p) => p.id === item.productId)!
            return { ...item, name: prod.name, unit: prod.unit, position: idx }
          }),
        }
        templates = templates.map((t) => (t.id === params.id ? updated : t))
        return HttpResponse.json(updated)
      }),
      http.delete(`${ROOT}/:id`, ({ params }) => {
        deletedId = String(params.id)
        templates = templates.filter((t) => t.id !== params.id)
        return new HttpResponse(null, { status: 204 })
      }),
    )

    render('OWNER')
    await screen.findByText('Compra do mês')

    // Create
    fireEvent.click(screen.getByRole('button', { name: 'Novo modelo' }))
    fireEvent.change(screen.getByLabelText('Nome do modelo'), { target: { value: 'Hortifruti' } })
    fireEvent.change(screen.getByLabelText('Produto'), { target: { value: 'leite' } })
    fireEvent.click(await screen.findByRole('button', { name: 'Leite integral' }))
    fireEvent.click(screen.getByRole('button', { name: 'Salvar modelo' }))

    await waitFor(() => expect(createdBody).not.toBeNull())
    expect(createdBody).toEqual({
      name: 'Hortifruti',
      items: [{ productId: FAKE_PRODUCTS[2]!.id, quantity: '1' }],
      fromCurrentList: false,
    })
    expect(await screen.findByText('Hortifruti')).toBeVisible()

    // Edit
    const firstCard = screen.getByText('Compra do mês').closest('li') as HTMLElement
    fireEvent.click(within(firstCard).getByRole('button', { name: 'Editar' }))
    fireEvent.change(screen.getByLabelText('Nome do modelo'), {
      target: { value: 'Compra semanal' },
    })
    fireEvent.change(screen.getByLabelText(`Quantidade de ${FAKE_PRODUCTS[0]!.name}`), {
      target: { value: '3,5' },
    })
    fireEvent.click(screen.getByRole('button', { name: 'Salvar modelo' }))

    await waitFor(() => expect(patchedBody).not.toBeNull())
    expect(patchedBody).toEqual({
      name: 'Compra semanal',
      items: [
        { productId: FAKE_PRODUCTS[0]!.id, quantity: '3.5' },
        { productId: FAKE_PRODUCTS[1]!.id, quantity: '1' },
      ],
    })
    expect(await screen.findByText('Compra semanal')).toBeVisible()

    // Delete with confirmation
    const updatedCard = screen.getByText('Compra semanal').closest('li') as HTMLElement
    fireEvent.click(within(updatedCard).getByRole('button', { name: 'Excluir' }))
    expect(
      within(updatedCard).getByText(
        'Excluir o modelo Compra semanal? Os itens na lista atual não mudam.',
      ),
    ).toBeVisible()
    fireEvent.click(within(updatedCard).getByRole('button', { name: 'Excluir modelo' }))

    await waitFor(() => expect(deletedId).toBe(TPL_1))
    await waitFor(() => expect(screen.queryByText('Compra semanal')).not.toBeInTheDocument())
  })
})
