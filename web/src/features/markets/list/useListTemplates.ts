import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  applyListTemplate,
  createListTemplate,
  deleteListTemplate,
  getListTemplates,
  marketsKeys,
  updateListTemplate,
  type CreateTemplateBody,
  type UpdateTemplateBody,
} from '@/shared/api/markets'

/** Reusable shopping list templates of the family, sorted by name. */
export function useListTemplates(ws: string | undefined) {
  return useQuery({
    queryKey: marketsKeys.templates(ws ?? ''),
    queryFn: () => getListTemplates(ws as string),
    enabled: ws !== undefined,
  })
}

export function useCreateListTemplate(ws: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: CreateTemplateBody) => createListTemplate(ws, body),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: marketsKeys.templates(ws) }),
  })
}

export function useUpdateListTemplate(ws: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (change: { id: string; body: UpdateTemplateBody }) =>
      updateListTemplate(ws, change.id, change.body),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: marketsKeys.templates(ws) }),
  })
}

export function useDeleteListTemplate(ws: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: string) => deleteListTemplate(ws, id),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: marketsKeys.templates(ws) }),
  })
}

export function useApplyListTemplate(ws: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: string) => applyListTemplate(ws, id),
    onSuccess: () => {
      const root = marketsKeys.all(ws)
      return Promise.all([
        queryClient.invalidateQueries({ queryKey: [...root, 'list'] }),
        queryClient.invalidateQueries({ queryKey: [...root, 'compare'] }),
      ])
    },
  })
}
