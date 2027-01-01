import { describe, expect, it } from 'vitest'
import { DEFAULT_CURRENCY, DEFAULT_LOCALE } from '@/shared/money'
import {
  formatCompactAxis,
  formatLargeMoney,
  formatPercent,
  parseDecimalInput,
} from './format'

describe('simulators/format', () => {
  it('formatsExtremeCompoundTotalsWithoutPrecisionLoss', () => {
    expect(formatLargeMoney('123456789012345678901234.56', DEFAULT_CURRENCY, DEFAULT_LOCALE)).toBe(
      'R$ 123.456.789.012.345.678.901.234,56',
    )
    expect(formatLargeMoney('-123456789012345678901234.56', DEFAULT_CURRENCY, DEFAULT_LOCALE)).toBe(
      '\u2212R$ 123.456.789.012.345.678.901.234,56',
    )
    expect(formatLargeMoney('0.00', DEFAULT_CURRENCY, DEFAULT_LOCALE)).toBe('R$ 0,00')
    expect(formatLargeMoney('-0.00', DEFAULT_CURRENCY, DEFAULT_LOCALE)).toBe('R$ 0,00')
    expect(formatLargeMoney('1000', DEFAULT_CURRENCY, DEFAULT_LOCALE)).toBe('R$ 1.000,00')
    expect(formatLargeMoney('999999999.99', DEFAULT_CURRENCY, DEFAULT_LOCALE)).toBe(
      'R$ 999.999.999,99',
    )

    expect(formatCompactAxis('1500000.00')).toBe('R$ 1,5 mi')
    expect(formatCompactAxis('2000000000.00')).toBe('R$ 2 bi')
    expect(formatCompactAxis('3200000000000.00')).toBe('R$ 3,2 tri')
    expect(formatCompactAxis('123456789012345678901234.56')).toMatch(/^R\$ 10\^23$/)
    expect(formatCompactAxis('1500.00')).toBe('R$ 1,5 mil')
    expect(formatCompactAxis('-1500.00')).toBe('\u2212R$ 1,5 mil')
    expect(formatCompactAxis('450.00')).toBe('R$ 450')
    expect(formatCompactAxis('0')).toBe('R$ 0')
  })

  it('parsesPtBrDecimalInputs', () => {
    expect(parseDecimalInput('1.500,50')).toBe('1500.50')
    expect(parseDecimalInput('11,25')).toBe('11.25')
    expect(parseDecimalInput('11.25')).toBe('11.25')
    expect(parseDecimalInput('1.500')).toBe('1500')
    expect(parseDecimalInput('250')).toBe('250')
    expect(parseDecimalInput('-2,5', true)).toBe('-2.5')
    expect(parseDecimalInput('-2,5', false)).toBeNull()
    expect(parseDecimalInput('-2,5')).toBeNull()
    expect(parseDecimalInput('')).toBeNull()
    expect(parseDecimalInput('   ')).toBeNull()
    expect(parseDecimalInput('abc')).toBeNull()
    expect(parseDecimalInput('12,345')).toBeNull()
    expect(parseDecimalInput('1.2.3')).toBeNull()
  })

  it('formatsPercentWithPtBrDecimalAndUnicodeMinus', () => {
    expect(formatPercent('5.77')).toBe('5,77%')
    expect(formatPercent('-1.20')).toBe('\u22121,20%')
    expect(formatPercent('213.84')).toBe('213,84%')
    expect(formatPercent('0.00')).toBe('0,00%')
  })
})
