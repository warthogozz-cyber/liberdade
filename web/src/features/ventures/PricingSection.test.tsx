import { cleanup, fireEvent, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderWithProviders } from '@/shared/testing'
import { PricingSection } from './PricingSection'

afterEach(cleanup)

describe('PricingSection', () => {
  it('rendersAndUpdatesPricingFields', () => {
    const onChange = vi.fn()
    renderWithProviders(
      <PricingSection
        hourlyRate="15,00"
        cardFeePercent="3"
        targetMarginPercent="50"
        onChange={onChange}
        errors={{}}
        idOf={(...parts) => parts.join('-')}
      />,
    )

    expect(screen.getByRole('heading', { name: 'Preço e trabalho' })).toBeVisible()
    fireEvent.change(screen.getByLabelText('Valor da sua hora (R$)'), {
      target: { value: '20,00' },
    })
    fireEvent.change(screen.getByLabelText('Taxa do cartão (%)'), { target: { value: '3,5' } })
    fireEvent.change(screen.getByLabelText('Margem desejada (%)'), { target: { value: '55' } })

    expect(onChange).toHaveBeenCalledWith({ hourlyRate: '20,00' })
    expect(onChange).toHaveBeenCalledWith({ cardFeePercent: '3,5' })
    expect(onChange).toHaveBeenCalledWith({ targetMarginPercent: '55' })
  })
})
