import type { IntlShape } from 'react-intl'

/**
 * Formats a signed decimal percentage using the active locale (e.g. "+10,00%", "-2,50%", "0,00%").
 * Unlike unitPriceToCents, values may be negative.
 */
export function formatSignedPercent(value: string, intl: IntlShape): string {
  const num = Number(value)
  if (!Number.isFinite(num)) return value
  return `${intl.formatNumber(num, {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
    signDisplay: 'exceptZero',
  })}%`
}
