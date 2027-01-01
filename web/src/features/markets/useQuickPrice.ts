import { useMutation, useQueryClient } from '@tanstack/react-query'
import { marketsKeys, recordQuickPrice, type QuickPriceBody } from '@/shared/api/markets'

/** Records a standalone price and invalidates prices, products, list, and comparisons. */
export function useQuickPrice(ws: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: QuickPriceBody) => recordQuickPrice(ws, body),
    onSuccess: (_data, variables) => {
      void queryClient.invalidateQueries({ queryKey: marketsKeys.prices(ws, variables.marketRef) })
      void queryClient.invalidateQueries({ queryKey: [...marketsKeys.all(ws), 'products'] })
      void queryClient.invalidateQueries({ queryKey: marketsKeys.list(ws) })
      void queryClient.invalidateQueries({ queryKey: [...marketsKeys.all(ws), 'compare'] })
    },
  })
}
