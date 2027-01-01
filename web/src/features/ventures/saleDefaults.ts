import type { AccountView, CategoryView, PaymentMethod } from '@/shared/api'

export interface LastSaleChoice {
  accountId?: string
  paymentMethod?: PaymentMethod | null
  categoryId?: string
}

export interface ResolvedSaleDefaults {
  accountId: string
  paymentMethod: PaymentMethod | null
  categoryId: string
}

const lastSaleKey = (workspaceId: string, ventureId: string) =>
  `liberdade:last-sale:${workspaceId}:${ventureId}`

/** Reads the last sale defaults stored for this venture; returns null on missing or invalid storage. */
export function readLastSale(workspaceId: string, ventureId: string): LastSaleChoice | null {
  try {
    const raw = localStorage.getItem(lastSaleKey(workspaceId, ventureId))
    if (!raw) return null
    const parsed: unknown = JSON.parse(raw)
    if (typeof parsed !== 'object' || parsed === null) return null
    const obj = parsed as Record<string, unknown>
    const result: LastSaleChoice = {}
    if (typeof obj.accountId === 'string') result.accountId = obj.accountId
    if (typeof obj.categoryId === 'string') result.categoryId = obj.categoryId
    if (obj.paymentMethod === null || typeof obj.paymentMethod === 'string') {
      result.paymentMethod = obj.paymentMethod as PaymentMethod | null
    }
    return result
  } catch {
    return null
  }
}

/** Saves the last sale account, payment method, and category for this venture. */
export function writeLastSale(
  workspaceId: string,
  ventureId: string,
  choice: LastSaleChoice,
): void {
  try {
    localStorage.setItem(lastSaleKey(workspaceId, ventureId), JSON.stringify(choice))
  } catch {
    // Storage may be unavailable in private browsing or quota-limited environments.
  }
}

/**
 * Resolves initial account, payment method, and category for "Registrar venda" (D6):
 * reuses stored choices when still active; otherwise picks the first active account and the
 * active INCOME category named "Vendas" (case-insensitive), falling back to the first active
 * INCOME category.
 */
export function resolveSaleDefaults({
  stored,
  accounts,
  incomeCategories,
}: {
  stored: LastSaleChoice | null
  accounts: readonly AccountView[]
  incomeCategories: readonly CategoryView[]
}): ResolvedSaleDefaults {
  const activeAccounts = accounts.filter((account) => account.archivedAt === null)
  const activeCategories = incomeCategories.filter((category) => category.archivedAt === null)

  const storedAccount = stored?.accountId
    ? activeAccounts.find((account) => account.id === stored.accountId)
    : undefined
  const storedCategory = stored?.categoryId
    ? activeCategories.find((category) => category.id === stored.categoryId)
    : undefined
  const vendasCategory = activeCategories.find(
    (category) => category.name.trim().toLowerCase() === 'vendas',
  )

  return {
    accountId: storedAccount?.id ?? activeAccounts[0]?.id ?? '',
    paymentMethod: stored?.paymentMethod ?? null,
    categoryId: storedCategory?.id ?? vendasCategory?.id ?? activeCategories[0]?.id ?? '',
  }
}
