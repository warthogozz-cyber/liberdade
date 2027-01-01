import { cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { mockState, seedMockFamily, type MockPrice, type MockProduct } from '@/mocks/data'
import { renderWithProviders } from '@/shared/testing'
import { ComparePage } from './ComparePage'

beforeEach(() => {
  // The API calls a price old after 60 days; the mock reads the clock, so it is fixed here.
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-11-27T12:00:00Z'))
})

afterEach(() => {
  cleanup()
  vi.useRealTimers()
})

const M1 = 'osm-n-9001'
const M2 = 'osm-n-9002'
const M3 = 'osm-n-9003'
const M5 = 'osm-n-9005'

const id = (n: number) => `00000000-0000-4000-8000-0000000d${String(n).padStart(4, '0')}`
const products: MockProduct[] = Array.from({ length: 9 }, (_, index) => ({
  id: id(index + 1),
  name: `Produto Exemplo ${index + 1}`,
  unit: 'KG',
  gtin: null,
}))

const price = (
  marketRef: string,
  n: number,
  unitPrice: string,
  observedOn = '2026-11-10',
  unit?: MockPrice['unit'],
): MockPrice => ({ marketRef, productId: id(n), unitPrice, observedOn, ...(unit ? { unit } : {}) })

/**
 * A list of nine items. Mercado Exemplo 1 has a price for all of them; Mercado Exemplo 2 for all but
 * the 8th, and the 9th is priced per unit there (so 7 items are common, 1 is missing, 1 differs).
 * Mercados Exemplo 3 and 5 price the first item only.
 */
const prices: MockPrice[] = [
  price(M1, 1, '4.9900', '2026-11-12'),
  price(M1, 2, '7.4900', '2026-01-05'),
  ...[3, 4, 5, 6, 7, 8, 9].map((n) => price(M1, n, '3.0000')),
  price(M2, 1, '5.4900'),
  ...[2, 3, 4, 5, 6, 7].map((n) => price(M2, n, '3.5000')),
  price(M2, 9, '3.0000', '2026-11-10', 'UN'),
  price(M3, 1, '6.0000'),
  price(M5, 1, '6.5000'),
]

function render(marketPrices: MockPrice[] = prices) {
  const workspace = seedMockFamily()
  mockState.modules[workspace.id] = { markets: true }
  mockState.markets[workspace.id] = {
    family: [],
    home: null,
    osmLinks: {},
    archivedOsm: [],
    products,
    prices: marketPrices,
    list: products.map((product, index) => ({
      id: `00000000-0000-4000-8000-0000000e${String(index + 1).padStart(4, '0')}`,
      productId: product.id,
      quantity: index === 0 ? '2' : '1',
      checked: false,
    })),
  }
  return renderWithProviders(<ComparePage />, {
    path: '/mais/feira/comparar',
    route: '/mais/feira/comparar',
  })
}

const box = (name: string) => screen.findByRole('checkbox', { name })

describe('ComparePage', () => {
  it('helpText', async () => {
    localStorage.setItem('liberdade.tips', 'on')
    render()

    expect(await screen.findByRole('note')).toHaveTextContent(
      'O total conta só os itens com preço em todos os mercados escolhidos.',
    )
  })

  it('suggestedPreselected', async () => {
    render()

    expect(await box('Mercado Exemplo 1')).toBeChecked()
    expect(screen.getByRole('checkbox', { name: 'Mercado Exemplo 2' })).toBeChecked()
    expect(screen.getByRole('checkbox', { name: 'Mercado Exemplo 3' })).not.toBeChecked()
    expect(screen.getByRole('checkbox', { name: 'Mercado Exemplo 5' })).not.toBeChecked()
  })

  it('oneToThreeMarkets', async () => {
    render()
    expect(await box('Mercado Exemplo 1')).toBeChecked()

    fireEvent.click(screen.getByRole('checkbox', { name: 'Mercado Exemplo 3' }))
    expect(screen.getByRole('checkbox', { name: 'Mercado Exemplo 5' })).toBeDisabled()
    // A chosen one is never disabled, so it can be taken off again.
    expect(screen.getByRole('checkbox', { name: 'Mercado Exemplo 3' })).toBeEnabled()

    fireEvent.click(screen.getByRole('checkbox', { name: 'Mercado Exemplo 3' }))
    expect(screen.getByRole('checkbox', { name: 'Mercado Exemplo 5' })).toBeEnabled()

    fireEvent.click(screen.getByRole('checkbox', { name: 'Mercado Exemplo 2' }))
    expect(screen.getByText('Escolha pelo menos dois mercados.')).toBeInTheDocument()
    expect(screen.queryByText(/Nos \d+ itens/)).not.toBeInTheDocument()
  })

  it('rowsWithDateAndOld', async () => {
    render()

    const first = (await screen.findAllByText('Produto Exemplo 1'))[0]!.closest('li') as HTMLElement
    expect(within(first).getByText('R$ 4,99 (12/11)')).toBeInTheDocument()
    expect(within(first).getByText('R$ 5,49 (10/11)')).toBeInTheDocument()
    expect(within(first).queryByText('antigo')).not.toBeInTheDocument()

    const second = screen.getAllByText('Produto Exemplo 2')[0]!.closest('li') as HTMLElement
    expect(within(second).getByText('antigo')).toBeInTheDocument()

    const eighth = screen.getByText('Produto Exemplo 8').closest('li') as HTMLElement
    expect(within(eighth).getByText('—')).toBeInTheDocument()
  })

  it('footerCounts', async () => {
    render()

    expect(await screen.findByText('Nos 7 itens que os mercados têm:')).toBeInTheDocument()
    expect(screen.getByText('1 item sem preço em Mercado Exemplo 2')).toBeInTheDocument()
    expect(screen.queryByText(/sem preço em Mercado Exemplo 1/)).not.toBeInTheDocument()
    expect(
      screen.getByText(
        '1 item com unidade diferente ficou fora do total. Ajuste a unidade em Produtos para comparar.',
      ),
    ).toBeInTheDocument()
    expect(
      screen.getByText('Preços de notas registradas pela família. Datas ao lado de cada preço.'),
    ).toBeInTheDocument()
  })

  it('totalsInChosenOrder', async () => {
    render()
    await screen.findByText('Nos 7 itens que os mercados têm:')

    // Mercado Exemplo 1 comes off and goes back on last: the order of the choosing, not of the totals.
    fireEvent.click(screen.getByRole('checkbox', { name: 'Mercado Exemplo 1' }))
    fireEvent.click(screen.getByRole('checkbox', { name: 'Mercado Exemplo 3' }))
    fireEvent.click(screen.getByRole('checkbox', { name: 'Mercado Exemplo 1' }))
    await screen.findByText('No 1 item que os mercados têm:')

    const totals = within(screen.getByRole('list', { name: 'Totais' })).getAllByRole('listitem')
    expect(totals.map((each) => each.textContent)).toEqual([
      expect.stringMatching(/^Mercado Exemplo 2.*R\$\s10,98$/),
      expect.stringMatching(/^Mercado Exemplo 3.*R\$\s12,00$/),
      expect.stringMatching(/^Mercado Exemplo 1.*R\$\s9,98$/),
    ])
    // No total stands out: they all share one look.
    expect(new Set(totals.map((each) => each.className)).size).toBe(1)
  })

  it('neutralCopy', async () => {
    const { container } = render()
    await waitFor(() => expect(screen.getByText('Nos 7 itens que os mercados têm:')).toBeVisible())

    expect(container.textContent ?? '').not.toMatch(/barato|economi|melhor|vencedor/i)
  })

  it('noCommonItemsShowsNoTotals', async () => {
    render([
      price(M1, 1, '4.9900'),
      price(M1, 2, '7.4900'),
      price(M3, 1, '6.0000'),
      price(M5, 2, '6.5000'),
    ])
    await box('Mercado Exemplo 1')
    for (const each of screen.getAllByRole('checkbox')) {
      if ((each as HTMLInputElement).checked) fireEvent.click(each)
    }
    fireEvent.click(screen.getByRole('checkbox', { name: 'Mercado Exemplo 3' }))
    fireEvent.click(screen.getByRole('checkbox', { name: 'Mercado Exemplo 5' }))

    expect(
      await screen.findByText(
        'Os mercados escolhidos não têm nenhum item em comum, então não dá para comparar o total.',
      ),
    ).toBeInTheDocument()
    expect(screen.queryByRole('list', { name: 'Totais' })).not.toBeInTheDocument()
    expect(screen.queryByText(/R\$\s0,00/)).not.toBeInTheDocument()
  })

  it('keepsTheLastResultWhileTheNextLoads', async () => {
    render()
    await screen.findByText('Nos 7 itens que os mercados têm:')

    fireEvent.click(screen.getByRole('checkbox', { name: 'Mercado Exemplo 3' }))

    expect(screen.queryByRole('status')).not.toBeInTheDocument()
    expect(screen.getByText('Nos 7 itens que os mercados têm:')).toBeInTheDocument()
    expect(await screen.findByText('No 1 item que os mercados têm:')).toBeInTheDocument()
  })

  it('showsConvertedPriceAndMismatchHint', async () => {
    const { http, HttpResponse } = await import('msw')
    const { server } = await import('@/mocks/server')
    const { API_URL } = await import('@/shared/api')
    server.use(
      http.get(`${API_URL}/v1/workspaces/:ws/markets/compare`, () =>
        HttpResponse.json({
          suggested: [M1, M2],
          markets: [
            { ref: M1, name: 'Mercado Exemplo 1', total: '20.00', missingCount: 0 },
            { ref: M2, name: 'Mercado Exemplo 2', total: '17.50', missingCount: 0 },
          ],
          commonCount: 1,
          unitMismatchCount: 1,
          items: [
            {
              productId: id(1),
              name: 'Queijo Exemplo',
              quantity: '500',
              prices: [
                {
                  ref: M1,
                  unitPrice: '0.0400',
                  unit: 'G',
                  observedOn: '2026-11-20',
                  old: false,
                  normalizedUnitPrice: '40.0000',
                  normalizedUnit: 'KG',
                },
                {
                  ref: M2,
                  unitPrice: '35.0000',
                  unit: 'KG',
                  observedOn: '2026-11-20',
                  old: false,
                  normalizedUnitPrice: null,
                  normalizedUnit: null,
                },
              ],
              common: true,
              unitMismatch: false,
            },
          ],
        }),
      ),
    )
    render()

    expect(
      await screen.findByText(/R\$\s0,04\/g · equiv\. R\$\s40,00\/kg \(20\/11\)/),
    ).toBeVisible()
    expect(screen.getByText(/R\$\s35,00 \(20\/11\)/)).toBeVisible()
    expect(
      screen.getByText(
        '1 item com unidade diferente ficou fora do total. Ajuste a unidade em Produtos para comparar.',
      ),
    ).toBeVisible()
  })

  it('rendersNeutralSplitComparisonWithTieAndDetails', async () => {
    const { http, HttpResponse } = await import('msw')
    const { server } = await import('@/mocks/server')
    const { API_URL } = await import('@/shared/api')
    const compareItems = [
      {
        productId: id(1),
        name: 'Leite Exemplo',
        quantity: '1',
        prices: [],
        common: true,
        unitMismatch: false,
      },
      {
        productId: id(2),
        name: 'Pão Exemplo',
        quantity: '1',
        prices: [],
        common: true,
        unitMismatch: false,
      },
      {
        productId: id(3),
        name: 'Café Exemplo',
        quantity: '1',
        prices: [],
        common: true,
        unitMismatch: false,
      },
    ]

    server.use(
      http.get(`${API_URL}/v1/workspaces/:ws/markets/compare`, () =>
        HttpResponse.json({
          suggested: [M1, M2],
          markets: [
            { ref: M1, name: 'Mercado Exemplo 1', total: '22.00', missingCount: 0 },
            { ref: M2, name: 'Mercado Exemplo 2', total: '21.00', missingCount: 0 },
          ],
          commonCount: 3,
          unitMismatchCount: 0,
          items: compareItems,
          splitTwoMarkets: {
            first: {
              ref: M1,
              name: 'Mercado Exemplo 1',
              itemCount: 1,
              subtotal: '4.00',
              productIds: [id(1)],
            },
            second: {
              ref: M2,
              name: 'Mercado Exemplo 2',
              itemCount: 1,
              subtotal: '6.00',
              productIds: [id(2)],
            },
            tied: {
              itemCount: 1,
              subtotal: '10.00',
              productIds: [id(3)],
            },
            combinedTotal: '20.00',
            differenceVsFirst: '2.00',
            differenceVsSecond: '1.00',
          },
        }),
      ),
    )
    render()

    const section = await screen.findByRole('region', {
      name: 'Dividir a lista entre dois mercados',
    })
    expect(
      within(section).getByText('Considerando o menor preço registrado em cada item comum.'),
    ).toBeVisible()
    expect(within(section).getByText(/Mercado Exemplo 1 \(1 item\): R\$\s4,00/)).toBeVisible()
    expect(within(section).getByText(/Mercado Exemplo 2 \(1 item\): R\$\s6,00/)).toBeVisible()
    expect(within(section).getByText(/Mesmo preço nos dois \(1 item\): R\$\s10,00/)).toBeVisible()
    expect(within(section).getByText(/Total combinado: R\$\s20,00/)).toBeVisible()
    expect(
      within(section).getByText(
        /Diferença em relação a comprar tudo em Mercado Exemplo 1: R\$\s2,00/,
      ),
    ).toBeVisible()
    expect(
      within(section).getByText(
        /Diferença em relação a comprar tudo em Mercado Exemplo 2: R\$\s1,00/,
      ),
    ).toBeVisible()
    expect(
      within(section).getByText(
        'Com base nos últimos preços registrados pela família; valores e estoque podem variar na loja.',
      ),
    ).toBeVisible()
    const details = section.querySelectorAll('details')
    expect(details).toHaveLength(3)
    expect(within(details[2] as HTMLElement).getByText('Café Exemplo')).toBeInTheDocument()

    // Zero difference case
    cleanup()
    server.use(
      http.get(`${API_URL}/v1/workspaces/:ws/markets/compare`, () =>
        HttpResponse.json({
          suggested: [M1, M2],
          markets: [
            { ref: M1, name: 'Mercado Exemplo 1', total: '10.00', missingCount: 0 },
            { ref: M2, name: 'Mercado Exemplo 2', total: '10.00', missingCount: 0 },
          ],
          commonCount: 1,
          unitMismatchCount: 0,
          items: [compareItems[2]!],
          splitTwoMarkets: {
            first: {
              ref: M1,
              name: 'Mercado Exemplo 1',
              itemCount: 0,
              subtotal: '0.00',
              productIds: [],
            },
            second: {
              ref: M2,
              name: 'Mercado Exemplo 2',
              itemCount: 0,
              subtotal: '0.00',
              productIds: [],
            },
            tied: { itemCount: 1, subtotal: '10.00', productIds: [id(3)] },
            combinedTotal: '10.00',
            differenceVsFirst: '0.00',
            differenceVsSecond: '0.00',
          },
        }),
      ),
    )
    render()
    expect(
      await screen.findByText('Não há diferença entre dividir e comprar tudo em um só mercado.'),
    ).toBeVisible()

    // Null splitTwoMarkets (3 markets or no common items) hides the section
    cleanup()
    server.use(
      http.get(`${API_URL}/v1/workspaces/:ws/markets/compare`, () =>
        HttpResponse.json({
          suggested: [M1, M2],
          markets: [
            { ref: M1, name: 'Mercado Exemplo 1', total: '10.00', missingCount: 0 },
            { ref: M2, name: 'Mercado Exemplo 2', total: '10.00', missingCount: 0 },
          ],
          commonCount: 0,
          unitMismatchCount: 0,
          items: [],
          splitTwoMarkets: null,
        }),
      ),
    )
    render()
    await screen.findByText(/nenhum item em comum/)
    expect(
      screen.queryByRole('region', { name: 'Dividir a lista entre dois mercados' }),
    ).not.toBeInTheDocument()
  })
})
