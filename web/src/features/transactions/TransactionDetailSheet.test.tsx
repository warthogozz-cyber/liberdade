import { cleanup, screen } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { mockState, prdExampleVenture, seedMockFamily, seedVentureFixture } from '@/mocks/data'
import type { VentureView } from '@/shared/api/ventures'
import { outboxPayload, renderWithProviders, transactionView } from '@/shared/testing'
import type { ListItem } from './listItems'
import { TransactionDetailSheet } from './TransactionDetailSheet'

afterEach(cleanup)

function seedSale(
  role: 'OWNER' | 'YOUTH' = 'OWNER',
  productId: string | null = '0192f3a4-0000-7000-8000-0000000003c1',
) {
  const workspace = seedMockFamily()
  workspace.role = role
  const base = prdExampleVenture({ status: 'ACTIVE', startedOn: '2026-10-01' })
  const venture: VentureView = {
    ...base,
    products: [
      {
        ...base.products[0]!,
        id: '0192f3a4-0000-7000-8000-0000000003c1',
        name: 'Chocotone 250 g',
        salesCount: 1,
      },
    ],
  }
  seedVentureFixture(workspace, venture)
  const incomeCategory = mockState.categories.find((each) => each.kind === 'INCOME')!
  const body = outboxPayload('0192f3a4-0000-7000-8000-0000000000aa', {
    kind: 'INCOME',
    accountId: mockState.accounts[0]!.id,
    categoryId: incomeCategory.id,
    amount: { amount: '99.00', currency: 'BRL' },
    ventureId: role === 'YOUTH' ? null : venture.id,
    ventureProductId: role === 'YOUTH' ? null : productId,
    quantity: role === 'YOUTH' ? null : 3,
  })
  const tx = transactionView(body)
  const item: ListItem = { ...tx, createdAtMs: Date.parse(tx.createdAt) }
  return { workspace, venture, item }
}

function renderSheet(workspace: ReturnType<typeof seedMockFamily>, item: ListItem) {
  renderWithProviders(
    <TransactionDetailSheet
      open
      onOpenChange={() => undefined}
      item={item}
      categories={new Map(mockState.categories.map((c) => [c.id, c]))}
      accounts={
        new Map(
          mockState.accounts.map((a) => [
            a.id,
            { ...a, balance: a.initialBalance, isReserve: false },
          ]),
        )
      }
      workspace={workspace}
      displayName="Ana Teste"
      online
      month="2026-11"
      onDelete={() => undefined}
    />,
  )
}

describe('TransactionDetailSheet', () => {
  it('showsSaleProductAndQuantity', async () => {
    const { workspace, item } = seedSale()
    renderSheet(workspace, item)

    expect(await screen.findByText('Venda: 3 × Chocotone 250 g')).toBeVisible()
  })

  it('showsRemovedProductWhenIdIsNull', async () => {
    const { workspace, item } = seedSale('OWNER', null)
    renderSheet(workspace, item)

    expect(await screen.findByText('Venda: 3 × (produto removido)')).toBeVisible()
  })

  it('hidesSaleRowForYouth', async () => {
    const { workspace, venture, item } = seedSale('YOUTH', null)
    // Even if raw item somehow carried sale fields, YOUTH never sees the row.
    renderSheet(workspace, {
      ...item,
      ventureId: venture.id,
      ventureProductId: venture.products[0]!.id,
      quantity: 3,
    })

    expect(await screen.findByRole('dialog')).toBeVisible()
    expect(screen.queryByText(/Venda:/)).not.toBeInTheDocument()
  })
})
