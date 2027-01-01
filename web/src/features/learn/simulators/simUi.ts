/** Shared style constants and tiny pure helpers for the 4 educational simulator forms. */
export const simFocus =
  'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'

export const simInput =
  `min-h-12 w-full rounded-field border border-text-muted/40 bg-surface px-3 text-base text-text tabular-nums ${simFocus}`

export const simButton =
  `min-h-12 cursor-pointer rounded-field bg-primary px-5 text-base font-medium text-on-primary disabled:cursor-not-allowed disabled:opacity-60 ${simFocus}`

export const simCard = 'flex flex-col gap-3 rounded-card border border-text-muted/25 bg-surface p-4'

/** Reads the active theme's text token so ECharts axis labels match light and dark modes. */
export function readChartTextColor(): string {
  if (typeof window === 'undefined') return '#444444'
  return (
    getComputedStyle(document.documentElement).getPropertyValue('--color-text').trim() || '#444444'
  )
}

/** Converts an API dot-decimal string (e.g. `"11.25"`) into PT-BR comma display (`"11,25"`). */
export function toPtBrInput(decimal: string): string {
  return decimal.replace('.', ',')
}

/** Extracts a calm error message from a failed simulation mutation, or falls back. */
export function simulatorErrorDetail(error: unknown, fallback: string): string {
  if (typeof error === 'object' && error !== null && 'detail' in error) {
    const detail = (error as { detail?: unknown }).detail
    if (typeof detail === 'string' && detail.trim() !== '') return detail
  }
  return fallback
}
