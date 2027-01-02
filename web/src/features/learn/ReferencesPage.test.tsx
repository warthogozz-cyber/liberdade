import { cleanup, screen } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { renderWithProviders } from '@/shared/testing'
import { OFFICIAL_REFERENCES, REFERENCES_REVIEWED_ON } from './references/catalog'
import { ReferencesPage } from './ReferencesPage'

afterEach(cleanup)

describe('ReferencesPage', () => {
  it('rendersAllSevenOfficialLinksWithDisclaimerAndSourceStamp', () => {
    renderWithProviders(<ReferencesPage />, { path: '/mais/aprender/referencias' })

    expect(screen.getByRole('note')).toHaveTextContent(
      'Conteúdo educativo. Não é recomendação de investimento.',
    )

    const [year, month, day] = REFERENCES_REVIEWED_ON.split('-')
    const brDate = `${day}/${month}/${year}`
    expect(screen.getByText(`Links conferidos em ${brDate}.`)).toBeInTheDocument()

    for (const ref of OFFICIAL_REFERENCES) {
      const links = screen.getAllByRole('link', { name: ref.title })
      expect(links.length).toBeGreaterThanOrEqual(1)
      for (const link of links) {
        expect(link).toHaveAttribute('href', ref.url)
        expect(link).toHaveAttribute('target', '_blank')
        expect(link).toHaveAttribute('rel', 'noopener noreferrer')
      }
      expect(ref.url.startsWith('https://')).toBe(true)
      expect(screen.getByText(ref.description)).toBeInTheDocument()
      expect(screen.getByText(ref.category)).toBeInTheDocument()
    }
    expect(screen.getAllByText(new RegExp(brDate)).length).toBeGreaterThanOrEqual(7)
  })
})
