/**
 * What the Construtor (builder) screens read and write. The `shared/api` barrel does not
 * re-export this file, so none of it weighs on the initial load.
 */
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { client, unwrap } from './client'
import { queryKeys } from './queryKeys'
import type { components } from './schema'

type Schemas = components['schemas']

export type BoardDetailView = Schemas['BoardDetailView']
export type BoardSummaryView = Schemas['BoardSummaryView']
export type BoardsListView = Schemas['BoardsListView']
export type BuilderTemplateView = Schemas['BuilderTemplateView']
export type BuilderTemplatesListView = Schemas['BuilderTemplatesListView']
export type CreateBoardRequest = Schemas['CreateBoardRequest']
export type UpdateBoardRequest = Schemas['UpdateBoardRequest']
export type ApiBoardDefinition = Schemas['BoardDefinition']
export type ApiEvaluationResult = Schemas['EvaluationResult']

/** Everything the builder module reads sits under one key, so one invalidation reaches it. */
export const builderKeys = {
  all: (ws: string) => [...queryKeys.workspace(ws), 'builder'] as const,
  boards: (ws: string) => [...builderKeys.all(ws), 'boards'] as const,
  board: (ws: string, id: string) => [...builderKeys.all(ws), 'board', id] as const,
  templates: (ws: string) => [...builderKeys.all(ws), 'templates'] as const,
}

export function listBuilderBoards(ws: string, includeArchived = true): Promise<BoardsListView> {
  return unwrap(
    client.GET('/v1/workspaces/{ws}/builder/boards', {
      params: { path: { ws }, query: { includeArchived } },
    }),
  )
}

export function useBuilderBoards(ws: string, includeArchived = true) {
  return useQuery({
    queryKey: [...builderKeys.boards(ws), includeArchived] as const,
    queryFn: () => listBuilderBoards(ws, includeArchived),
    enabled: ws !== '',
  })
}

export function getBuilderBoard(ws: string, id: string): Promise<BoardDetailView> {
  return unwrap(
    client.GET('/v1/workspaces/{ws}/builder/boards/{id}', {
      params: { path: { ws, id } },
    }),
  )
}

export function useBuilderBoard(ws: string, id: string) {
  return useQuery({
    queryKey: builderKeys.board(ws, id),
    queryFn: () => getBuilderBoard(ws, id),
    enabled: ws !== '' && id !== '',
  })
}

export function listBuilderTemplates(ws: string): Promise<BuilderTemplatesListView> {
  return unwrap(
    client.GET('/v1/workspaces/{ws}/builder/templates', {
      params: { path: { ws } },
    }),
  )
}

export function useBuilderTemplates(ws: string) {
  return useQuery({
    queryKey: builderKeys.templates(ws),
    queryFn: () => listBuilderTemplates(ws),
    enabled: ws !== '',
  })
}

export function createBuilderBoard(
  ws: string,
  body: CreateBoardRequest,
): Promise<BoardDetailView> {
  return unwrap(
    client.POST('/v1/workspaces/{ws}/builder/boards', {
      params: { path: { ws } },
      body,
    }),
  )
}

export function useCreateBuilderBoard(ws: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: CreateBoardRequest) => createBuilderBoard(ws, body),
    onSuccess: (created) => {
      queryClient.setQueryData(builderKeys.board(ws, created.id), created)
      void queryClient.invalidateQueries({ queryKey: builderKeys.boards(ws) })
    },
  })
}

export function updateBuilderBoard(
  ws: string,
  id: string,
  body: UpdateBoardRequest,
): Promise<BoardDetailView> {
  return unwrap(
    client.PUT('/v1/workspaces/{ws}/builder/boards/{id}', {
      params: { path: { ws, id } },
      body,
    }),
  )
}

export function useUpdateBuilderBoard(ws: string, id: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: UpdateBoardRequest) => updateBuilderBoard(ws, id, body),
    onSuccess: (updated) => {
      queryClient.setQueryData(builderKeys.board(ws, id), updated)
      void queryClient.invalidateQueries({ queryKey: builderKeys.boards(ws) })
    },
  })
}

export function duplicateBuilderBoard(ws: string, id: string): Promise<BoardDetailView> {
  return unwrap(
    client.POST('/v1/workspaces/{ws}/builder/boards/{id}/duplicate', {
      params: { path: { ws, id } },
    }),
  )
}

export function useDuplicateBuilderBoard(ws: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: string) => duplicateBuilderBoard(ws, id),
    onSuccess: (created) => {
      queryClient.setQueryData(builderKeys.board(ws, created.id), created)
      void queryClient.invalidateQueries({ queryKey: builderKeys.boards(ws) })
    },
  })
}

export function archiveBuilderBoard(ws: string, id: string): Promise<BoardDetailView> {
  return unwrap(
    client.POST('/v1/workspaces/{ws}/builder/boards/{id}/archive', {
      params: { path: { ws, id } },
    }),
  )
}

export function useArchiveBuilderBoard(ws: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: string) => archiveBuilderBoard(ws, id),
    onSuccess: (updated) => {
      queryClient.setQueryData(builderKeys.board(ws, updated.id), updated)
      void queryClient.invalidateQueries({ queryKey: builderKeys.boards(ws) })
    },
  })
}

export function unarchiveBuilderBoard(ws: string, id: string): Promise<BoardDetailView> {
  return unwrap(
    client.POST('/v1/workspaces/{ws}/builder/boards/{id}/unarchive', {
      params: { path: { ws, id } },
    }),
  )
}

export function useUnarchiveBuilderBoard(ws: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: string) => unarchiveBuilderBoard(ws, id),
    onSuccess: (updated) => {
      queryClient.setQueryData(builderKeys.board(ws, updated.id), updated)
      void queryClient.invalidateQueries({ queryKey: builderKeys.boards(ws) })
    },
  })
}

export async function deleteBuilderBoard(ws: string, id: string): Promise<void> {
  await unwrap(
    client.DELETE('/v1/workspaces/{ws}/builder/boards/{id}', {
      params: { path: { ws, id } },
    }),
  )
}

export function useDeleteBuilderBoard(ws: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: string) => deleteBuilderBoard(ws, id),
    onSuccess: (_data, id) => {
      queryClient.removeQueries({ queryKey: builderKeys.board(ws, id) })
      void queryClient.invalidateQueries({ queryKey: builderKeys.boards(ws) })
    },
  })
}
