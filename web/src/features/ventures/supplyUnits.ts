export type SupplyUnit = 'G' | 'ML' | 'UN'
export type TypedMeasureUnit = 'kg' | 'g' | 'l' | 'ml' | 'un'

export interface FeiraPriceInput {
  unitPrice: string
  unit: string
}

export interface FeiraMapping {
  unit?: SupplyUnit
  packageQuantity?: string
  packagePrice: string
}

/**
 * Multiplies a PT-BR decimal string (e.g. "1,5") by 1000 using integer math so "1,15" becomes
 * "1150" without floating-point noise. Returns undefined when the text does not parse.
 */
function timesThousand(text: string): string | undefined {
  const clean = text.trim()
  if (!/^\d+([.,]\d{1,3})?$/.test(clean)) return undefined
  const [whole = '0', frac = ''] = clean.split(/[.,]/)
  const scaled = BigInt(whole) * 1000n + BigInt(frac.padEnd(3, '0'))
  return scaled.toString()
}

/**
 * Converts a typed package quantity and display unit into the API unit (G, ML, or UN).
 * Kilograms and litres multiply by 1000; other units pass through normalized with a dot.
 */
export function toMeasure(
  quantity: string,
  typed: TypedMeasureUnit,
): { unit: SupplyUnit; quantity: string } | undefined {
  const clean = quantity.trim()
  if (typed === 'kg') {
    const grams = timesThousand(clean)
    return grams === undefined ? undefined : { unit: 'G', quantity: grams }
  }
  if (typed === 'l') {
    const ml = timesThousand(clean)
    return ml === undefined ? undefined : { unit: 'ML', quantity: ml }
  }
  if (!/^\d+([.,]\d{1,3})?$/.test(clean)) return undefined
  const normalized = clean.replace(',', '.')
  const unit: SupplyUnit = typed === 'g' ? 'G' : typed === 'ml' ? 'ML' : 'UN'
  return { unit, quantity: normalized }
}

/**
 * Formats a decimal API price (up to 4 decimals, e.g. "59.8000") as PT-BR typed cents ("59,80"),
 * rounding to 2 decimals with HALF_EVEN.
 */
export function formatFeiraPrice(apiPrice: string): string {
  const clean = apiPrice.trim()
  if (!/^\d+(\.\d+)?$/.test(clean)) return ''
  const [whole = '0', rawFrac = ''] = clean.split('.')
  const frac = rawFrac.padEnd(4, '0').slice(0, 4)
  const tenThousandths = BigInt(whole) * 10_000n + BigInt(frac)
  let cents = tenThousandths / 100n
  const remainder = tenThousandths % 100n
  if (remainder > 50n || (remainder === 50n && cents % 2n === 1n)) {
    cents += 1n
  }
  const intPart = cents / 100n
  const decPart = String(cents % 100n).padStart(2, '0')
  return `${intPart},${decPart}`
}

/**
 * Maps a Feira lastPrice onto supply fields (Decision D9):
 * KG -> 1000 G, L -> 1000 ML, G -> 1 G, ML -> 1 ML, UN -> 1 UN, DZ -> 12 UN.
 * CX and PCT copy only the price.
 */
export function fromFeira(lastPrice: FeiraPriceInput): FeiraMapping {
  const packagePrice = formatFeiraPrice(lastPrice.unitPrice)
  switch (lastPrice.unit) {
    case 'KG':
      return { unit: 'G', packageQuantity: '1000', packagePrice }
    case 'L':
      return { unit: 'ML', packageQuantity: '1000', packagePrice }
    case 'G':
      return { unit: 'G', packageQuantity: '1', packagePrice }
    case 'ML':
      return { unit: 'ML', packageQuantity: '1', packagePrice }
    case 'UN':
      return { unit: 'UN', packageQuantity: '1', packagePrice }
    case 'DZ':
      return { unit: 'UN', packageQuantity: '12', packagePrice }
    default:
      return { packagePrice }
  }
}

/** Converts a PT-BR decimal quantity ("1,5" or "500") to API text ("1.5" or "500"), or undefined. */
export function parseQuantity(text: string): string | undefined {
  const clean = text.trim()
  if (!/^\d+([.,]\d{1,3})?$/.test(clean)) return undefined
  const normalized = clean.replace(',', '.')
  const [whole = '0', frac = ''] = normalized.split('.')
  const value = BigInt(whole) * 1000n + BigInt(frac.padEnd(3, '0'))
  if (value <= 0n || value > 999_999_999_999n) return undefined
  return normalized
}

/** Converts a PT-BR percentage with at most 1 decimal ("3,5" or "50") to API text ("3.5"), or undefined. */
export function parsePercent1(text: string, max: number): string | undefined {
  const clean = text.trim()
  if (!/^\d+([.,]\d)?$/.test(clean)) return undefined
  const normalized = clean.replace(',', '.')
  const [whole = '0', frac = '0'] = normalized.split('.')
  const tenths = Number(whole) * 10 + Number(frac)
  if (tenths < 0 || tenths > max * 10) return undefined
  return `${Number(whole)}.${frac}`
}
