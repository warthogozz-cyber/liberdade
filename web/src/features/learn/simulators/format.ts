import { DEFAULT_CURRENCY, DEFAULT_LOCALE } from '@/shared/money'

const MINUS = '\u2212'

interface LocaleParts {
  symbol: string
  group: string
  decimal: string
}

const partsCache = new Map<string, LocaleParts>()

function getLocaleParts(currency: string, locale: string): LocaleParts {
  const key = `${locale}|${currency}`
  const cached = partsCache.get(key)
  if (cached) return cached

  const sample = new Intl.NumberFormat(locale, {
    style: 'currency',
    currency,
  }).formatToParts(1234.5)

  const parts: LocaleParts = {
    symbol: sample.find((part) => part.type === 'currency')?.value ?? currency,
    group: sample.find((part) => part.type === 'group')?.value ?? '.',
    decimal: sample.find((part) => part.type === 'decimal')?.value ?? ',',
  }
  partsCache.set(key, parts)
  return parts
}

function groupDigits(intPart: string, groupSep: string): string {
  return intPart.replace(/\B(?=(\d{3})+(?!\d))/g, groupSep)
}

function expandDecimal(
  raw: string,
): { negative: boolean; intPart: string; fracPart: string } | null {
  const trimmed = raw.trim()
  if (!trimmed) return null

  const negative = trimmed.startsWith('-') || trimmed.startsWith(MINUS)
  const unsigned = negative ? trimmed.slice(1) : trimmed

  // Handle scientific notation (e.g. from ECharts axis tick callbacks on extreme 10^24 values).
  const sciMatch = /^(\d+)(?:\.(\d+))?[eE]([+-]?\d+)$/.exec(unsigned)
  if (sciMatch) {
    const whole = sciMatch[1]!
    const frac = sciMatch[2] ?? ''
    const exponent = Number.parseInt(sciMatch[3]!, 10)
    if (!Number.isFinite(exponent) || Math.abs(exponent) > 200) return null
    const digits = whole + frac
    const decimalPos = whole.length + exponent
    if (decimalPos <= 0) {
      return { negative, intPart: '0', fracPart: '0'.repeat(-decimalPos) + digits }
    }
    if (decimalPos >= digits.length) {
      return { negative, intPart: digits + '0'.repeat(decimalPos - digits.length), fracPart: '' }
    }
    return {
      negative,
      intPart: digits.slice(0, decimalPos).replace(/^0+(?=\d)/, ''),
      fracPart: digits.slice(decimalPos),
    }
  }

  const plainMatch = /^(\d+)(?:\.(\d+))?$/.exec(unsigned)
  if (!plainMatch) return null
  return {
    negative,
    intPart: plainMatch[1]!.replace(/^0+(?=\d)/, ''),
    fracPart: plainMatch[2] ?? '',
  }
}

/**
 * Parses a user-entered decimal string (accepting PT-BR comma or dot decimal and dot thousands
 * grouping) into normalized dot-decimal text suitable for the API, or `null` if invalid.
 */
export function parseDecimalInput(text: string, allowNegative = false): string | null {
  const trimmed = text.trim()
  if (!trimmed) return null

  let negative = false
  let body = trimmed
  if (body.startsWith('-') || body.startsWith(MINUS)) {
    if (!allowNegative) return null
    negative = true
    body = body.slice(1).trim()
  }
  if (!body) return null

  let normalized: string
  if (body.includes(',')) {
    if (!/^(\d{1,3}(\.\d{3})*|\d+)(,\d{1,2})?$/.test(body)) return null
    normalized = body.replaceAll('.', '').replace(',', '.')
  } else if (body.includes('.')) {
    if (/^\d{1,3}(\.\d{3})+$/.test(body)) {
      normalized = body.replaceAll('.', '')
    } else if (/^\d+\.\d{1,2}$/.test(body)) {
      normalized = body
    } else {
      return null
    }
  } else {
    if (!/^\d+$/.test(body)) return null
    normalized = body
  }

  const [rawInt = '0', rawFrac] = normalized.split('.')
  const intPart = rawInt.replace(/^0+(?=\d)/, '')
  const result = rawFrac !== undefined ? `${intPart}.${rawFrac}` : intPart
  const isZero = /^0+(\.0+)?$/.test(result)
  if (isZero) return result
  return negative ? `-${result}` : result
}

/**
 * Pure string-based currency formatter for arbitrarily large decimal amounts (e.g. `10^24` from
 * 50-year compounding). Never converts to `Number`, never overflows cents, never emits `e+N`.
 */
export function formatLargeMoney(
  decimal: string,
  currency: string = DEFAULT_CURRENCY,
  locale: string = DEFAULT_LOCALE,
): string {
  const parsed = expandDecimal(decimal)
  if (!parsed) return decimal

  const parts = getLocaleParts(currency, locale)
  const fracPart = parsed.fracPart.padEnd(2, '0').slice(0, 2)
  const isZero = parsed.intPart === '0' && fracPart === '00'
  const sign = parsed.negative && !isZero ? MINUS : ''
  const grouped = groupDigits(parsed.intPart, parts.group)
  return `${sign}${parts.symbol} ${grouped}${parts.decimal}${fracPart}`
}

/** Formats a decimal percentage string (e.g. `"5.77"` → `"5,77%"`, negatives with U+2212). */
export function formatPercent(decimal: string, locale: string = DEFAULT_LOCALE): string {
  const parsed = expandDecimal(decimal)
  if (!parsed) return decimal

  const parts = getLocaleParts(DEFAULT_CURRENCY, locale)
  const fracPart = parsed.fracPart.padEnd(2, '0').slice(0, 2)
  const isZero = parsed.intPart === '0' && fracPart === '00'
  const sign = parsed.negative && !isZero ? MINUS : ''
  const grouped = groupDigits(parsed.intPart, parts.group)
  return `${sign}${grouped}${parts.decimal}${fracPart}%`
}

/** Formats a plain decimal string (e.g. `"3.3"` → `"3,3"`), preserving its decimal scale. */
export function formatPlainDecimal(decimal: string, locale: string = DEFAULT_LOCALE): string {
  const parsed = expandDecimal(decimal)
  if (!parsed) return decimal

  const parts = getLocaleParts(DEFAULT_CURRENCY, locale)
  const isZero = parsed.intPart === '0' && /^0*$/.test(parsed.fracPart)
  const sign = parsed.negative && !isZero ? MINUS : ''
  const grouped = groupDigits(parsed.intPart, parts.group)
  return parsed.fracPart
    ? `${sign}${grouped}${parts.decimal}${parsed.fracPart}`
    : `${sign}${grouped}`
}

const COMPACT_SCALES: readonly { minDigits: number; suffix: string }[] = [
  { minDigits: 13, suffix: 'tri' },
  { minDigits: 10, suffix: 'bi' },
  { minDigits: 7, suffix: 'mi' },
  { minDigits: 4, suffix: 'mil' },
]

/**
 * Compact axis label formatter for simulator charts (`mil`, `mi`, `bi`, `tri`, or `10^N` from
 * `10^15` upward) so Y-axis ticks stay legible without clipping or scientific notation.
 */
export function formatCompactAxis(
  decimal: string,
  currency: string = DEFAULT_CURRENCY,
  locale: string = DEFAULT_LOCALE,
): string {
  const parsed = expandDecimal(decimal)
  if (!parsed) return decimal

  const parts = getLocaleParts(currency, locale)
  const isZero = parsed.intPart === '0' && /^0*$/.test(parsed.fracPart)
  if (isZero) return `${parts.symbol} 0`

  const sign = parsed.negative ? MINUS : ''
  const digits = parsed.intPart.length

  if (digits > 15) {
    return `${sign}${parts.symbol} 10^${digits - 1}`
  }

  const scale = COMPACT_SCALES.find((entry) => digits >= entry.minDigits)
  if (!scale) {
    return `${sign}${parts.symbol} ${parsed.intPart}`
  }

  const shift = scale.minDigits - 1
  const whole = parsed.intPart.slice(0, digits - shift)
  const dec = parsed.intPart.slice(digits - shift, digits - shift + 1)
  const value =
    dec === '0' ? `${whole} ${scale.suffix}` : `${whole}${parts.decimal}${dec} ${scale.suffix}`
  return `${sign}${parts.symbol} ${value}`
}
