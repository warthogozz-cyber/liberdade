import { DEFAULT_CURRENCY } from '@/shared/money'
import { Decimal } from './decimal'
import type { ValueType } from './types'

const MINUS_SIGN = '\u2212'

function addThousandsSeparators(intDigits: string): string {
  return intDigits.replace(/\B(?=(\d{3})+(?!\d))/g, '.')
}

/**
 * Formats an exact plain decimal string for PT-BR display without ever converting
 * to IEEE-754 Number, preserving full precision up to 10^24 and using U+2212 for negatives.
 */
export function formatDisplayValue(
  raw: string | null | undefined,
  format: ValueType,
  currency = DEFAULT_CURRENCY,
): string {
  if (raw == null || raw === '') return '—'
  if (format === 'TEXT') return raw
  if (raw === 'true') return 'Verdadeiro'
  if (raw === 'false') return 'Falso'

  let dec: Decimal
  try {
    dec = Decimal.parse(raw)
  } catch {
    return raw
  }

  let scaled: Decimal
  if (format === 'MONEY' || format === 'PERCENT') {
    scaled = dec.setScale(2)
  } else {
    scaled = dec.setScale(4).stripTrailingZeros()
    if (scaled.scale < 0) {
      scaled = scaled.setScale(0)
    }
  }

  const plain = scaled.isZero()
    ? format === 'MONEY' || format === 'PERCENT'
      ? '0.00'
      : '0'
    : scaled.toPlainString()

  const negative = plain.startsWith('-')
  const unsigned = negative ? plain.slice(1) : plain
  const [intPart, fracPart] = unsigned.split('.')
  const formattedInt = addThousandsSeparators(intPart)
  const ptNumber = fracPart !== undefined ? `${formattedInt},${fracPart}` : formattedInt
  const sign = negative ? MINUS_SIGN : ''

  if (format === 'MONEY') {
    const symbol = currency === DEFAULT_CURRENCY ? 'R$\u00a0' : `${currency}\u00a0`
    return `${sign}${symbol}${ptNumber}`
  }
  if (format === 'PERCENT') {
    return `${sign}${ptNumber}%`
  }
  return `${sign}${ptNumber}`
}

/**
 * Parses a PT-BR or standard user number input string (e.g. "1.234,56", "-42,5", "100.25")
 * into canonical plain decimal text ("1234.56"), or returns null if invalid.
 */
export function parsePtBrNumberInput(text: string): string | null {
  const cleaned = text
    .trim()
    .replace(/\u2212/g, '-')
    .replace(/^R\$\s*/i, '')
    .replace(/%$/, '')
    .replace(/\s+/g, '')
  if (!cleaned) return ''

  let normalized: string
  if (cleaned.includes(',')) {
    // PT-BR format: dots are thousands separators, comma is decimal separator
    const withoutThousands = cleaned.replace(/\./g, '')
    const parts = withoutThousands.split(',')
    if (parts.length !== 2) return null
    normalized = `${parts[0]}.${parts[1]}`
  } else {
    normalized = cleaned
  }

  try {
    const dec = Decimal.parse(normalized)
    return dec.toPlainString()
  } catch {
    return null
  }
}
