import { describe, expect, it } from 'vitest'
import type { AccountView, CategoryView } from '@/shared/api'
import { readLastSale, resolveSaleDefaults, writeLastSale } from './saleDefaults'

function account(id: string, name: string, archivedAt: string | null = null): AccountView {
  return {
    id,
    name,
    type: 'CHECKING',
    currency: 'BRL',
    initialBalance: { amount: '0.00', currency: 'BRL' },
    balance: { amount: '0.00', currency: 'BRL' },
    ownerMembershipId: null,
    isReserve: false,
    archivedAt,
  }
}

function category(id: string, name: string, archivedAt: string | null = null): CategoryView {
  return {
    id,
    parentId: null,
    kind: 'INCOME',
    name,
    icon: null,
    color: null,
    isFixed: false,
    archivedAt,
  }
}

describe('saleDefaults', () => {
  it('picksVendasCategoryOnFirstSale', () => {
    const result = resolveSaleDefaults({
      stored: null,
      accounts: [account('a1', 'Carteira'), account('a2', 'Banco')],
      incomeCategories: [category('c1', 'Salário'), category('c2', 'vendas')],
    })

    expect(result).toEqual({
      accountId: 'a1',
      paymentMethod: null,
      categoryId: 'c2',
    })
  })

  it('fallsBackToFirstIncomeCategoryWithoutVendas', () => {
    const result = resolveSaleDefaults({
      stored: null,
      accounts: [account('a1', 'Carteira')],
      incomeCategories: [category('c1', 'Salário'), category('c2', 'Bônus')],
    })

    expect(result).toEqual({
      accountId: 'a1',
      paymentMethod: null,
      categoryId: 'c1',
    })
  })

  it('reusesLastSaleWhenStillActive', () => {
    writeLastSale('ws-1', 'v-1', {
      accountId: 'a2',
      paymentMethod: 'PIX',
      categoryId: 'c2',
    })
    const stored = readLastSale('ws-1', 'v-1')
    const result = resolveSaleDefaults({
      stored,
      accounts: [account('a1', 'Carteira'), account('a2', 'Banco')],
      incomeCategories: [category('c1', 'Salário'), category('c2', 'Extra')],
    })

    expect(result).toEqual({
      accountId: 'a2',
      paymentMethod: 'PIX',
      categoryId: 'c2',
    })
  })

  it('ignoresArchivedStoredAccount', () => {
    const result = resolveSaleDefaults({
      stored: { accountId: 'a-old', paymentMethod: 'CASH', categoryId: 'c-old' },
      accounts: [account('a-old', 'Antiga', '2026-10-01T00:00:00Z'), account('a2', 'Ativa')],
      incomeCategories: [
        category('c-old', 'Arquivada', '2026-10-01T00:00:00Z'),
        category('c2', 'Vendas'),
      ],
    })

    expect(result).toEqual({
      accountId: 'a2',
      paymentMethod: 'CASH',
      categoryId: 'c2',
    })
  })
})
