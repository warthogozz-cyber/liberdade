import { cleanup, fireEvent, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { seedMockFamily } from '@/mocks/data'
import { renderWithProviders } from '@/shared/testing'
import { SuppliesSection } from './SuppliesSection'
import type { DraftProduct, DraftSupply } from './useVentureSimulation'

afterEach(cleanup)

const butter: DraftSupply = {
  key: 's1',
  id: 'id-1',
  name: 'Manteiga',
  kind: 'INGREDIENT',
  unit: 'G',
  packageQuantity: '500',
  packagePrice: '29,90',
}

const chocotone: DraftProduct = {
  key: 'p1',
  id: 'prod-1',
  name: 'Chocotone',
  unitPrice: '29,90',
  unitVariableCost: '11,46',
  plannedUnits: '10',
  isExample: false,
  costMode: 'RECIPE',
  recipeYield: '4',
  lossPercent: '5',
  labourMinutes: '45',
  salesCount: 0,
  recipeLines: [{ key: 'l1', id: null, supplyKey: 's1', quantity: '250', per: 'BATCH' }],
}

describe('SuppliesSection', () => {
  it('refusesToRemoveASupplyInUse', () => {
    const workspace = seedMockFamily()
    const onRemove = vi.fn()
    renderWithProviders(
      <SuppliesSection
        workspaceId={workspace.id}
        currency="BRL"
        supplies={[butter]}
        products={[chocotone]}
        errors={{}}
        idOf={(...parts) => parts.join('-')}
        onAdd={vi.fn()}
        onEdit={vi.fn()}
        onRemove={onRemove}
      />,
    )

    fireEvent.click(screen.getByRole('button', { name: 'Remover Insumo 1' }))

    expect(onRemove).not.toHaveBeenCalled()
    expect(screen.getByText('Usado em: Chocotone. Tire das fichas antes.')).toBeVisible()
    expect(screen.getByDisplayValue('Manteiga')).toBeVisible()
  })

  it('convertsKilosToGramsOnEdit', () => {
    const workspace = seedMockFamily()
    const onEdit = vi.fn()
    renderWithProviders(
      <SuppliesSection
        workspaceId={workspace.id}
        currency="BRL"
        supplies={[butter]}
        products={[]}
        errors={{}}
        idOf={(...parts) => parts.join('-')}
        onAdd={vi.fn()}
        onEdit={onEdit}
        onRemove={vi.fn()}
      />,
    )

    fireEvent.change(screen.getByLabelText('Unidade'), { target: { value: 'kg' } })
    fireEvent.change(screen.getByLabelText('Pacote'), { target: { value: '1,5' } })

    expect(onEdit).toHaveBeenLastCalledWith('s1', { unit: 'G', packageQuantity: '1500' })
    expect(screen.getByText('Salvo como 1500 g')).toBeVisible()
  })
})
