import { describe, expect, it } from 'vitest';
import { Decimal, DecimalMathError, formatNumber, toPlainRaw } from './decimal';

describe('Decimal exact arithmetic', () => {
  it('decimalArithmeticAvoidsFloatDriftAndHandlesHalfEven', () => {
    const sum = Decimal.parse('0.1').add(Decimal.parse('0.2'));
    expect(toPlainRaw(sum)).toBe('0.3');
    expect(formatNumber(sum, 'MONEY')).toBe('0.30');

    // HALF_EVEN banker's rounding
    expect(toPlainRaw(Decimal.parse('2.5').round(Decimal.parse('0')))).toBe('2');
    expect(toPlainRaw(Decimal.parse('3.5').round(Decimal.parse('0')))).toBe('4');
    expect(formatNumber(Decimal.parse('1.005'), 'MONEY')).toBe('1.00');
    expect(formatNumber(Decimal.parse('1.015'), 'MONEY')).toBe('1.02');

    // Negative integer power: (1 + 0.015)^(-24)
    const negPow = Decimal.parse('1.015').pow(Decimal.parse('-24'));
    expect(formatNumber(negPow, 'NUMBER')).toBe('0.6995');

    // Fractional power: (1 + 0.12)^(1/12) - 1
    const oneTwelfth = Decimal.parse('1').div(Decimal.parse('12'));
    const monthly = Decimal.parse('1.12').pow(oneTwelfth).sub(Decimal.parse('1'));
    expect(formatNumber(monthly, 'NUMBER')).toBe('0.0095');

    // Large values up to 10^24 without scientific notation or Infinity
    const maxAllowed = Decimal.parse('1000000000000000000000000');
    expect(toPlainRaw(maxAllowed)).toBe('1000000000000000000000000');
    expect(() => maxAllowed.mul(Decimal.parse('10'))).toThrow(DecimalMathError);
  });

  it('rejects division by zero, 0^0, negative base fractional pow, and invalid round scale', () => {
    expect(() => Decimal.parse('1').div(Decimal.parse('0'))).toThrowError(/Divisão por zero/);
    try {
      Decimal.parse('0').pow(Decimal.parse('0'));
      expect.fail('expected DOMAIN_ERROR');
    } catch (err) {
      expect(err).toBeInstanceOf(DecimalMathError);
      expect((err as DecimalMathError).error.code).toBe('DOMAIN_ERROR');
    }
    try {
      Decimal.parse('-2').pow(Decimal.parse('0.5'));
      expect.fail('expected DOMAIN_ERROR');
    } catch (err) {
      expect(err).toBeInstanceOf(DecimalMathError);
      expect((err as DecimalMathError).error.code).toBe('DOMAIN_ERROR');
    }
    try {
      Decimal.parse('1.23').round(Decimal.parse('7'));
      expect.fail('expected DOMAIN_ERROR');
    } catch (err) {
      expect(err).toBeInstanceOf(DecimalMathError);
      expect((err as DecimalMathError).error.code).toBe('DOMAIN_ERROR');
    }
    try {
      Decimal.parse('2').pow(Decimal.parse('601'));
      expect.fail('expected OVERFLOW');
    } catch (err) {
      expect(err).toBeInstanceOf(DecimalMathError);
      expect((err as DecimalMathError).error.code).toBe('OVERFLOW');
    }
  });
});
