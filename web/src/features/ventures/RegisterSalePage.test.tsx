import { cleanup, fireEvent, screen, waitFor } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { mockState, prdExampleVenture, seedMockFamily, seedVentureFixture } from '@/mocks/data'
import type { VentureView } from '@/shared/api/ventures'
import { openOfflineDb } from '@/shared/offline/openOfflineDb'
import { renderWithProviders } from '@/shared/testing'
import { RegisterSalePage } from './RegisterSalePage'
import { readLastSale } from './saleDefaults'

const UUID_V7 = /^[0-9a-f]{8}-[0-9a-f]{4}-7[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i

beforeEach(() => {
  localStorage.clear()
})

afterEach(async () => {
  cleanup()
  const { db } = await openOfflineDb()
  await db.outbox.clear()
})

function seedVenture(overrides: Partial<VentureView> = {}) {
  const workspace = seedMockFamily()
  const base = prdExampleVenture({ status: 'ACTIVE', startedOn: '2026-10-01', ...overrides })
  const venture: VentureView = {
    ...base,
    products: overrides.products ?? [
      {
        ...base.products[0]!,
        id: '0192f3a4-0000-7000-8000-0000000003c1',
        name: 'Chocotone 250 g',
        unitPrice: { amount: '33.00', currency: 'BRL' },
        salesCount: 0,
      },
    ],
  }
  seedVentureFixture(workspace, venture)
  return { workspace, venture }
}

describe('RegisterSalePage', () => {
  it('prefillsPriceAndComputesTotalWithBigInt', async () => {
    const { venture } = seedVenture()
    renderWithProviders(<RegisterSalePage />, {
      path: '/mais/projetos/:id/vender',
      route: `/mais/projetos/${venture.id}/vender`,
    })

    const qty = await screen.findByLabelText('Quantidade')
    const price = screen.getByLabelText('Preço da unidade (R$)')
    expect(price).toHaveValue('33,00')

    fireEvent.change(qty, { target: { value: '3' } })
    expect(screen.getByText(/R\$\s*99,00/)).toBeVisible()

    fireEvent.change(price, { target: { value: '30,00' } })
    expect(screen.getByText(/R\$\s*90,00/)).toBeVisible()
  })

  it('enqueuesOfflineIncomeTransactionWithSaleFields', async () => {
    const { workspace, venture } = seedVenture()
    const { router } = renderWithProviders(<RegisterSalePage />, {
      path: '/mais/projetos/:id/vender',
      route: `/mais/projetos/${venture.id}/vender`,
    })

    fireEvent.change(await screen.findByLabelText('Quantidade'), { target: { value: '3' } })
    fireEvent.change(screen.getByLabelText('Preço da unidade (R$)'), { target: { value: '30,00' } })
    fireEvent.change(screen.getByLabelText('Forma de pagamento'), { target: { value: 'PIX' } })
    fireEvent.click(screen.getByRole('button', { name: 'Salvar venda' }))

    await waitFor(() => expect(router.state.location.pathname).toBe(`/mais/projetos/${venture.id}`))

    const { db } = await openOfflineDb()
    const items = await db.outbox.toArray()
    expect(items).toHaveLength(1)
    const item = items[0]!
    expect(item.payload.id).toMatch(UUID_V7)
    expect(item.payload).toMatchObject({
      kind: 'INCOME',
      amount: { amount: '90.00', currency: 'BRL' },
      ventureId: venture.id,
      ventureProductId: venture.products[0]!.id,
      quantity: 3,
      paymentMethod: 'PIX',
      accountId: mockState.accounts[0]!.id,
    })

    expect(readLastSale(workspace.id, venture.id)).toMatchObject({
      accountId: mockState.accounts[0]!.id,
      paymentMethod: 'PIX',
    })
  })

  it('blocksClosedProject', async () => {
    const closed = seedVenture({
      status: 'CLOSED',
      startedOn: '2026-10-01',
      closedOn: '2026-11-01',
    })
    renderWithProviders(<RegisterSalePage />, {
      path: '/mais/projetos/:id/vender',
      route: `/mais/projetos/${closed.venture.id}/vender`,
    })
    expect(
      await screen.findByText('Projeto encerrado: não é possível registrar novas vendas.'),
    ).toBeVisible()
    expect(screen.queryByRole('button', { name: 'Salvar venda' })).not.toBeInTheDocument()
  })

  it('blocksEmptyProducts', async () => {
    const empty = seedVenture({ products: [] })
    renderWithProviders(<RegisterSalePage />, {
      path: '/mais/projetos/:id/vender',
      route: `/mais/projetos/${empty.venture.id}/vender`,
    })
    expect(
      await screen.findByText('Sem produtos ainda. Acrescente um produto para registrar vendas.'),
    ).toBeVisible()
    expect(screen.getByRole('link', { name: 'Adicionar produtos' })).toHaveAttribute(
      'href',
      `/mais/projetos/${empty.venture.id}/editar`,
    )
  })
})
