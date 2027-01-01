import { act, cleanup, renderHook, waitFor } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { http, HttpResponse } from 'msw'
import type { ReactNode } from 'react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { mockState, seedMockFamily } from '@/mocks/data'
import { server } from '@/mocks/server'
import { API_URL } from './config'
import { gamificationKeys } from './gamification'
import {
  learnKeys,
  useLearnPrefill,
  useLearnProgress,
  useMarkLessonDone,
  useRunLearnSimulation,
  useUnmarkLessonDone,
} from './learn'

afterEach(cleanup)

function createWrapper() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  const invalidateSpy = vi.spyOn(client, 'invalidateQueries')
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={client}>{children}</QueryClientProvider>
  )
  return { wrapper, invalidateSpy }
}

describe('shared/api/learn', () => {
  it('buildsWorkspaceScopedKeys', () => {
    expect(learnKeys.all('ws1')).toEqual(['ws', 'ws1', 'learn'])
    expect(learnKeys.progress('ws1')).toEqual(['ws', 'ws1', 'learn', 'progress'])
    expect(learnKeys.prefill('ws1')).toEqual(['ws', 'ws1', 'learn', 'prefill'])
  })

  it('readsProgressAndPrefill', async () => {
    const workspace = seedMockFamily()
    mockState.modules[workspace.id] = { learn: true, indicators: true, planning: true }
    mockState.learnProgress[workspace.id] = {
      'organizar-o-mes': { 'olhar-entradas-e-saidas': '2026-12-28T18:00:00Z' },
    }
    const { wrapper } = createWrapper()

    const progress = renderHook(() => useLearnProgress(workspace.id), { wrapper })
    await waitFor(() => expect(progress.result.current.isSuccess).toBe(true))
    expect(progress.result.current.data?.totalLessons).toBe(25)
    expect(progress.result.current.data?.totalCompleted).toBe(1)

    const prefill = renderHook(() => useLearnPrefill(workspace.id), { wrapper })
    await waitFor(() => expect(prefill.result.current.isSuccess).toBe(true))
    expect(prefill.result.current.data?.rates).not.toBeNull()
  })

  it('marksAndUnmarksLessonAndInvalidatesProgressAndAchievements', async () => {
    const workspace = seedMockFamily()
    mockState.modules[workspace.id] = { learn: true }
    const { wrapper, invalidateSpy } = createWrapper()

    const mark = renderHook(() => useMarkLessonDone(workspace.id), { wrapper })
    await act(async () => {
      const view = await mark.result.current.mutateAsync({
        trackSlug: 'organizar-o-mes',
        lessonSlug: 'olhar-entradas-e-saidas',
      })
      expect(view.trackSlug).toBe('organizar-o-mes')
      expect(view.lessonSlug).toBe('olhar-entradas-e-saidas')
    })

    expect(invalidateSpy).toHaveBeenCalledWith({ queryKey: learnKeys.progress(workspace.id) })
    expect(invalidateSpy).toHaveBeenCalledWith({
      queryKey: gamificationKeys.achievements(workspace.id),
    })

    invalidateSpy.mockClear()

    const unmark = renderHook(() => useUnmarkLessonDone(workspace.id), { wrapper })
    await act(async () => {
      await unmark.result.current.mutateAsync({
        trackSlug: 'organizar-o-mes',
        lessonSlug: 'olhar-entradas-e-saidas',
      })
    })

    expect(invalidateSpy).toHaveBeenCalledWith({ queryKey: learnKeys.progress(workspace.id) })
    expect(mockState.learnProgress[workspace.id]?.['organizar-o-mes']).toBeUndefined()
  })

  it('runsLearnSimulationViaPost', async () => {
    const workspace = seedMockFamily()
    mockState.modules[workspace.id] = { learn: true }
    const fakeResponse = {
      grossTotal: '1100.00',
      totalContributed: '1000.00',
      interestEarned: '100.00',
      realTotal: null,
      annualRealRatePercent: null,
      yearlyRows: [],
    }
    server.use(
      http.post(`${API_URL}/v1/workspaces/:ws/learn/simulations/:kind`, () =>
        HttpResponse.json(fakeResponse),
      ),
    )
    const { wrapper } = createWrapper()

    const sim = renderHook(() => useRunLearnSimulation(workspace.id, 'compound'), { wrapper })
    await act(async () => {
      const result = await sim.result.current.mutateAsync({
        initialAmount: '1000.00',
        monthlyContribution: '0.00',
        annualRatePercent: '10.00',
        years: 1,
        annualInflationPercent: null,
      })
      expect(result.grossTotal).toBe('1100.00')
    })
  })
})
