import { cleanup, screen, within } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import type { ActualVsPlanned } from '@/shared/api/ventures'
import { registerMessages } from '@/shared/i18n'
import { renderWithProviders } from '@/shared/testing'
import { venturesMessages } from './messages.pt-BR'
import { ProductSalesTable } from './ProductSalesTable'

registerMessages(venturesMessages)

afterEach(cleanup)

const brl = (amount: string) => ({ amount, currency: 'BRL' })

function month(
  value: string,
  productSales: ActualVsPlanned['months'][number]['productSales'],
  otherIncome: string,
): ActualVsPlanned['months'][number] {
  return {
    month: value,
    income: brl('0.00'),
    expense: brl('0.00'),
    result: brl('0.00'),
    plannedIncome: null,
    plannedCost: null,
    plannedResult: null,
    comparison: null,
    difference: null,
    productSales,
    otherIncome: brl(otherIncome),
  }
}

describe('ProductSalesTable', () => {
  it('rendersSeasonProductSalesAndOtherIncome', () => {
    renderWithProviders(
      <ProductSalesTable
        periodKind="SEASON"
        months={[month('2026-11', [], '0.00')]}
        productSales={[
          {
            productId: 'p1',
            productName: 'Chocotone 250 g',
            unitsSold: 9,
            plannedUnits: 100,
            revenue: brl('297.00'),
          },
        ]}
        otherIncome={brl('50.00')}
      />,
    )

    const table = screen.getByRole('table', { name: 'Vendas por produto' })
    expect(within(table).getByText('Chocotone 250 g')).toBeVisible()
    expect(within(table).getByText('9')).toBeVisible()
    expect(within(table).getByText('100')).toBeVisible()
    expect(within(table).getByText(/R\$\s*297,00/)).toBeVisible()
    expect(within(table).getByText('Outras receitas do projeto')).toBeVisible()
    expect(within(table).getByText(/R\$\s*50,00/)).toBeVisible()
  })

  it('rendersMonthlyProductSalesByMonth', () => {
    renderWithProviders(
      <ProductSalesTable
        periodKind="MONTHLY"
        months={[
          month(
            '2026-11',
            [
              {
                productId: 'p1',
                productName: 'Brigadeiro',
                unitsSold: 4,
                plannedUnits: 300,
                revenue: brl('20.00'),
              },
            ],
            '0.00',
          ),
          month(
            '2026-10',
            [
              {
                productId: 'p1',
                productName: 'Brigadeiro',
                unitsSold: 2,
                plannedUnits: null,
                revenue: brl('10.00'),
              },
            ],
            '15.00',
          ),
        ]}
        productSales={[
          {
            productId: 'p1',
            productName: 'Brigadeiro',
            unitsSold: 6,
            plannedUnits: 300,
            revenue: brl('30.00'),
          },
        ]}
        otherIncome={brl('15.00')}
      />,
    )

    expect(screen.getByRole('table', { name: /nov\/2026/i })).toBeVisible()
    const october = screen.getByRole('table', { name: /out\/2026/i })
    expect(within(october).getByText(/R\$\s*15,00/)).toBeVisible()
    const total = screen.getByRole('table', { name: 'Total' })
    expect(within(total).getByText('6')).toBeVisible()
    expect(within(total).getByText(/R\$\s*30,00/)).toBeVisible()
  })

  it('showsZeroStateWhenNoProductsOrOtherIncome', () => {
    renderWithProviders(
      <ProductSalesTable
        periodKind="SEASON"
        months={[month('2026-11', [], '0.00')]}
        productSales={[]}
        otherIncome={brl('0.00')}
      />,
    )

    expect(
      screen.getByText('Nenhuma venda por produto nem outra receita registrada ainda.'),
    ).toBeVisible()
  })
})
