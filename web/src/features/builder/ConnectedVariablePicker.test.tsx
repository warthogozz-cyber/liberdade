import { cleanup, fireEvent, screen, waitFor } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { mockState, seedFamilyPlan, seedMockFamily } from '@/mocks/data'
import { renderWithProviders } from '@/shared/testing'
import { ConnectedVariablePicker } from './ConnectedVariablePicker'

afterEach(cleanup)

describe('ConnectedVariablePicker', () => {
  it('freePlanShowsCalmFamilyNoticeWithoutUrgency', async () => {
    const workspace = seedMockFamily()
    mockState.modules[workspace.id] = { builder: true, indicators: true }

    let disconnected = false
    renderWithProviders(
      <ConnectedVariablePicker
        ws={workspace.id}
        variableSlug="selic"
        currentBinding={null}
        onSelectSource={() => {}}
        onChangeFallback={() => {}}
        onDisconnect={() => {
          disconnected = true
        }}
      />,
      { path: '/mais/construtor/b1' },
    )

    expect(await screen.findByText('Disponível no plano Família')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Ver plano Família' })).toHaveAttribute(
      'href',
      '/mais/plano',
    )
    expect(screen.getByLabelText('Fonte conectada')).toBeDisabled()

    fireEvent.click(screen.getByRole('button', { name: 'Usar valor manual' }))
    expect(disconnected).toBe(true)
  })

  it('allowsSelectingSourceOnFamilyPlan', async () => {
    const workspace = seedMockFamily()
    seedFamilyPlan()
    mockState.modules[workspace.id] = { builder: true, indicators: true, planning: true }

    let pickedSource: string | null = null
    renderWithProviders(
      <ConnectedVariablePicker
        ws={workspace.id}
        variableSlug="selic"
        currentBinding={null}
        onSelectSource={(source) => {
          pickedSource = source
        }}
        onChangeFallback={() => {}}
        onDisconnect={() => {}}
      />,
      { path: '/mais/construtor/b1' },
    )

    const select = await screen.findByLabelText('Fonte conectada')
    await waitFor(() => expect(select).toBeEnabled())
    fireEvent.change(select, { target: { value: 'INDICATOR_SELIC_TARGET' } })
    expect(pickedSource).toBe('INDICATOR_SELIC_TARGET')
  })
})
