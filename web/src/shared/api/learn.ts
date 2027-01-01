/**
 * What the Central "Aprender" (learn) screens read and write. The `shared/api` barrel does not
 * re-export this file, so none of it weighs on the initial load. Progress toggles require a live
 * connection and do not use the offline queue.
 */
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { client, unwrap } from './client'
import { gamificationKeys } from './gamification'
import { queryKeys } from './queryKeys'
import type { components } from './schema'

type Schemas = components['schemas']

export type LearnProgressView = Schemas['LearnProgressView']
export type TrackProgressView = Schemas['TrackProgressView']
export type LessonProgressItem = Schemas['LessonProgressItem']
export type LessonProgressView = Schemas['LessonProgressView']
export type LearnPrefillView = Schemas['LearnPrefillView']
export type PrefillRates = Schemas['PrefillRates']
export type PrefillRateItem = Schemas['PrefillRateItem']
export type PrefillReserve = Schemas['PrefillReserve']
export type PrefillPersonalInflation = Schemas['PrefillPersonalInflation']

export type SimulationKind =
  | 'compound'
  | 'cash-vs-installments'
  | 'debt-vs-save'
  | 'reserve-planner'

export interface SimulationRequestMap {
  compound: Schemas['CompoundRequest']
  'cash-vs-installments': Schemas['CashVsInstallmentsRequest']
  'debt-vs-save': Schemas['DebtVsSaveRequest']
  'reserve-planner': Schemas['ReservePlannerRequest']
}

export interface SimulationResponseMap {
  compound: Schemas['CompoundResponse']
  'cash-vs-installments': Schemas['CashVsInstallmentsResponse']
  'debt-vs-save': Schemas['DebtVsSaveResponse']
  'reserve-planner': Schemas['ReservePlannerResponse']
}

/** Everything the learn module reads sits under one key, so one invalidation reaches it. */
export const learnKeys = {
  all: (ws: string) => [...queryKeys.workspace(ws), 'learn'] as const,
  progress: (ws: string) => [...learnKeys.all(ws), 'progress'] as const,
  prefill: (ws: string) => [...learnKeys.all(ws), 'prefill'] as const,
}

/** The signed-in member's own lesson progress across the 5 tracks. */
export function getLearnProgress(ws: string): Promise<LearnProgressView> {
  return unwrap(client.GET('/v1/workspaces/{ws}/learn/progress', { params: { path: { ws } } }))
}

export function useLearnProgress(ws: string) {
  return useQuery({
    queryKey: learnKeys.progress(ws),
    queryFn: () => getLearnProgress(ws),
    enabled: ws !== '',
  })
}

/** Marks one lesson as completed for the signed-in member (idempotent on the server). */
export function markLessonDone(
  ws: string,
  trackSlug: string,
  lessonSlug: string,
): Promise<LessonProgressView> {
  return unwrap(
    client.PUT('/v1/workspaces/{ws}/learn/tracks/{trackSlug}/lessons/{lessonSlug}', {
      params: { path: { ws, trackSlug, lessonSlug } },
    }),
  )
}

export function useMarkLessonDone(ws: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ trackSlug, lessonSlug }: { trackSlug: string; lessonSlug: string }) =>
      markLessonDone(ws, trackSlug, lessonSlug),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: learnKeys.progress(ws) })
      void queryClient.invalidateQueries({ queryKey: gamificationKeys.achievements(ws) })
    },
  })
}

/** Removes the completion mark of one lesson for the signed-in member (idempotent on the server). */
export async function unmarkLessonDone(
  ws: string,
  trackSlug: string,
  lessonSlug: string,
): Promise<void> {
  await unwrap(
    client.DELETE('/v1/workspaces/{ws}/learn/tracks/{trackSlug}/lessons/{lessonSlug}', {
      params: { path: { ws, trackSlug, lessonSlug } },
    }),
  )
}

export function useUnmarkLessonDone(ws: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ trackSlug, lessonSlug }: { trackSlug: string; lessonSlug: string }) =>
      unmarkLessonDone(ws, trackSlug, lessonSlug),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: learnKeys.progress(ws) })
    },
  })
}

/** Safe optional prefill values for simulators (respects role and active modules on the server). */
export function getLearnPrefill(ws: string): Promise<LearnPrefillView> {
  return unwrap(client.GET('/v1/workspaces/{ws}/learn/prefill', { params: { path: { ws } } }))
}

export function useLearnPrefill(ws: string) {
  return useQuery({
    queryKey: learnKeys.prefill(ws),
    queryFn: () => getLearnPrefill(ws),
    enabled: ws !== '',
  })
}

/** Runs one ephemeral educational simulation on the server without persisting anything. */
export async function runLearnSimulation<K extends SimulationKind>(
  ws: string,
  kind: K,
  body: SimulationRequestMap[K],
): Promise<SimulationResponseMap[K]> {
  const response = await unwrap(
    client.POST('/v1/workspaces/{ws}/learn/simulations/{kind}', {
      params: { path: { ws, kind } },
      body,
    }),
  )
  return response as SimulationResponseMap[K]
}

export function useRunLearnSimulation<K extends SimulationKind>(ws: string, kind: K) {
  return useMutation({
    mutationFn: (body: SimulationRequestMap[K]) => runLearnSimulation(ws, kind, body),
  })
}
