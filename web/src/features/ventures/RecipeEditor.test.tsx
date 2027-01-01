import { cleanup, fireEvent, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { ProductFiguresView } from '@/shared/api/ventures'
import { renderWithProviders } from '@/shared/testing'
import { RecipeEditor } from './RecipeEditor'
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

const product: DraftProduct = {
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

const figures: ProductFiguresView = {
  unitCost: { amount: '11.46', currency: 'BRL' },
  margin: { amount: '17.54', currency: 'BRL' },
  marginPercent: '58.7',
  priceCoversCost: true,
  breakEvenUnits: 0,
  labourPerUnit: { amount: '2.81', currency: 'BRL' },
  marginPayingLabour: { amount: '14.73', currency: 'BRL' },
  suggestedPrice: { amount: '30.50', currency: 'BRL' },
  priceMarginPercent: '49.3',
}

describe('RecipeEditor', () => {
  it('showsTheSuggestionAndUsesIt', () => {
    const onEdit = vi.fn()
    renderWithProviders(
      <RecipeEditor
        currency="BRL"
        product={product}
        supplies={[butter]}
        figures={figures}
        targetMarginPercent="50"
        cardFeePercent="3"
        errors={{}}
        idOf={(...parts) => parts.join('-')}
        onEdit={onEdit}
        onAddLine={vi.fn()}
        onEditLine={vi.fn()}
        onRemoveLine={vi.fn()}
      />,
    )

    expect(screen.getByText(/Custo da unidade.*11,46/)).toBeVisible()
    expect(screen.getByText(/Mão de obra por unidade.*2,81/)).toBeVisible()
    expect(screen.getByText(/Preço sugerido \(50% \+ cartão 3%\).*30,50/)).toBeVisible()
    expect(screen.getByText(/Seu preço.*29,90.*49,3%/)).toBeVisible()

    fireEvent.click(screen.getByRole('button', { name: 'Usar este preço' }))
    expect(onEdit).toHaveBeenCalledWith({ unitPrice: '30,50' })
  })

  it('explainsWhenThereIsNoSuggestion', () => {
    renderWithProviders(
      <RecipeEditor
        currency="BRL"
        product={product}
        supplies={[butter]}
        figures={{ ...figures, suggestedPrice: null }}
        targetMarginPercent="90"
        cardFeePercent="10"
        errors={{}}
        idOf={(...parts) => parts.join('-')}
        onEdit={vi.fn()}
        onAddLine={vi.fn()}
        onEditLine={vi.fn()}
        onRemoveLine={vi.fn()}
      />,
    )

    expect(
      screen.getByText('Sem preço sugerido: taxa do cartão e margem somam 100% ou mais.'),
    ).toBeVisible()
    expect(screen.queryByRole('button', { name: 'Usar este preço' })).not.toBeInTheDocument()
  })
})
