import { describe, expect, it } from 'vitest'
import { formatFeiraPrice, fromFeira, parsePercent1, parseQuantity, toMeasure } from './supplyUnits'

describe('supplyUnits', () => {
  it('convertsKilosAndLitres', () => {
    expect(toMeasure('1', 'kg')).toEqual({ unit: 'G', quantity: '1000' })
    expect(toMeasure('1,5', 'l')).toEqual({ unit: 'ML', quantity: '1500' })
    expect(toMeasure('1,15', 'kg')).toEqual({ unit: 'G', quantity: '1150' })
    expect(toMeasure('500', 'g')).toEqual({ unit: 'G', quantity: '500' })
    expect(toMeasure('250,5', 'ml')).toEqual({ unit: 'ML', quantity: '250.5' })
    expect(toMeasure('12', 'un')).toEqual({ unit: 'UN', quantity: '12' })
    expect(toMeasure('abc', 'kg')).toBeUndefined()
  })

  it('mapsTheFeiraUnit', () => {
    expect(fromFeira({ unitPrice: '59.8000', unit: 'KG' })).toEqual({
      unit: 'G',
      packageQuantity: '1000',
      packagePrice: '59,80',
    })
    expect(fromFeira({ unitPrice: '8.5000', unit: 'L' })).toEqual({
      unit: 'ML',
      packageQuantity: '1000',
      packagePrice: '8,50',
    })
    expect(fromFeira({ unitPrice: '0.0500', unit: 'G' })).toEqual({
      unit: 'G',
      packageQuantity: '1',
      packagePrice: '0,05',
    })
    expect(fromFeira({ unitPrice: '0.1200', unit: 'ML' })).toEqual({
      unit: 'ML',
      packageQuantity: '1',
      packagePrice: '0,12',
    })
    expect(fromFeira({ unitPrice: '4.9900', unit: 'UN' })).toEqual({
      unit: 'UN',
      packageQuantity: '1',
      packagePrice: '4,99',
    })
    expect(fromFeira({ unitPrice: '12.0000', unit: 'DZ' })).toEqual({
      unit: 'UN',
      packageQuantity: '12',
      packagePrice: '12,00',
    })
    expect(fromFeira({ unitPrice: '24.9000', unit: 'PCT' })).toEqual({
      packagePrice: '24,90',
    })
    expect(fromFeira({ unitPrice: '39.9000', unit: 'CX' })).toEqual({
      packagePrice: '39,90',
    })
  })

  it('roundsFeiraPriceWithHalfEven', () => {
    expect(formatFeiraPrice('1.0050')).toBe('1,00')
    expect(formatFeiraPrice('1.0150')).toBe('1,02')
    expect(formatFeiraPrice('1.0060')).toBe('1,01')
  })

  it('parsesQuantitiesAndPercents', () => {
    expect(parseQuantity('250')).toBe('250')
    expect(parseQuantity('1,250')).toBe('1.250')
    expect(parseQuantity('0')).toBeUndefined()
    expect(parseQuantity('1,2345')).toBeUndefined()

    expect(parsePercent1('3,5', 20)).toBe('3.5')
    expect(parsePercent1('20', 20)).toBe('20.0')
    expect(parsePercent1('20,1', 20)).toBeUndefined()
    expect(parsePercent1('50,55', 90)).toBeUndefined()
  })
})
