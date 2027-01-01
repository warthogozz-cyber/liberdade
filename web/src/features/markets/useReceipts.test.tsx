import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, renderHook, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import type { ReactNode } from 'react'
import { describe, expect, it, vi } from 'vitest'
import { FAKE_OSM_MARKETS, mockState, seedMockFamily } from '@/mocks/data'
import { server } from '@/mocks/server'
import { API_URL } from '@/shared/api'
import { marketsKeys } from '@/shared/api/markets'
import { makeChave } from './receipt/testing/nfceFixtures'
import { useFamilyProducts, useMarketPrices, useReceiptLookup, useSaveReceipt } from './useReceipts'

function makeWrapper() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={client}>{children}</QueryClientProvider>
  )
  return { client, wrapper }
}

function seed() {
  const workspace = seedMockFamily()
  mockState.modules[workspace.id] = { markets: true }
  return workspace.id
}

describe('useReceipts hooks', () => {
  it('useReceiptLookup posts the key and returns the lookup view', async () => {
    const ws = seed()
    const { wrapper } = makeWrapper()
    const chave = makeChave({ uf: '43', aamm: '2611' })
    const { result } = renderHook(() => useReceiptLookup(ws), { wrapper })

    await act(async () => {
      await result.current.mutateAsync({ chave, version: 0 })
    })

    await waitFor(() => expect(result.current.isSuccess).toBe(true))
    expect(result.current.data).toMatchObject({
      mode: 'MANUAL',
      uf: 'RS',
      issuedMonth: '2026-11',
      market: null,
      items: [],
    })
  })

  it('useSaveReceipt invalidates marketsKeys.all on success', async () => {
    const ws = seed()
    const { client, wrapper } = makeWrapper()
    const spy = vi.spyOn(client, 'invalidateQueries')
    const chave = makeChave({ uf: '43', aamm: '2611', number: 42 })
    const ref = FAKE_OSM_MARKETS[0]!.ref
    const { result } = renderHook(() => useSaveReceipt(ws), { wrapper })

    await act(async () => {
      await result.current.mutateAsync({
        chave,
        version: 0,
        issuedOn: '2026-11-10',
        market: { ref },
        newMarket: null,
        items: [
          {
            productId: null,
            newProductName: 'Café Especial',
            unit: 'PCT',
            quantity: null,
            unitPrice: '15.00',
          },
        ],
      })
    })

    await waitFor(() => expect(result.current.isSuccess).toBe(true))
    expect(result.current.data).toMatchObject({ marketRef: ref, prices: 1 })
    expect(spy).toHaveBeenCalledWith({ queryKey: marketsKeys.all(ws) })
  })

  it('useMarketPrices stays idle without ws or ref and fetches when both are given', async () => {
    const ws = seed()
    const ref = FAKE_OSM_MARKETS[0]!.ref
    const { wrapper } = makeWrapper()

    const disabled = renderHook(() => useMarketPrices(undefined, ref), { wrapper })
    expect(disabled.result.current.fetchStatus).toBe('idle')

    const noRef = renderHook(() => useMarketPrices(ws, undefined), { wrapper })
    expect(noRef.result.current.fetchStatus).toBe('idle')

    const enabled = renderHook(() => useMarketPrices(ws, ref), { wrapper })
    await waitFor(() => expect(enabled.result.current.isSuccess).toBe(true))
    expect(enabled.result.current.data!.length).toBeGreaterThan(0)
  })

  it('useFamilyProducts stays idle without ws and sends the query when given', async () => {
    const ws = seed()
    const seen: string[] = []
    server.use(
      http.get(`${API_URL}/v1/workspaces/:ws/markets/products`, ({ request }) => {
        seen.push(new URL(request.url).searchParams.get('q') ?? '')
        return HttpResponse.json({
          products: [{ id: 'p1', name: 'Leite integral', unit: 'L', gtin: null }],
        })
      }),
    )
    const { wrapper } = makeWrapper()

    const disabled = renderHook(() => useFamilyProducts(undefined, 'leite'), { wrapper })
    expect(disabled.result.current.fetchStatus).toBe('idle')
    expect(seen).toEqual([])

    const enabled = renderHook(() => useFamilyProducts(ws, 'leite'), { wrapper })
    await waitFor(() => expect(enabled.result.current.isSuccess).toBe(true))
    expect(seen).toEqual(['leite'])
    expect(enabled.result.current.data).toEqual([
      { id: 'p1', name: 'Leite integral', unit: 'L', gtin: null },
    ])
  })
})
