import { describe, expect, it } from 'vitest';
import { formatDisplayValue, parsePtBrNumberInput } from './format';

describe('formatDisplayValue and parsePtBrNumberInput', () => {
  it('formats MONEY, PERCENT, NUMBER with U+2212 minus and large values up to 10^24', () => {
    expect(formatDisplayValue('1234.56', 'MONEY')).toBe('R$\u00a01.234,56');
    expect(formatDisplayValue('-1234.56', 'MONEY')).toBe('\u2212R$\u00a01.234,56');
    expect(formatDisplayValue('15', 'PERCENT')).toBe('15,00%');
    expect(formatDisplayValue('-0.5', 'PERCENT')).toBe('\u22120,50%');
    expect(formatDisplayValue('1234.56789', 'NUMBER')).toBe('1.234,5679');
    expect(formatDisplayValue('1000000000000000000000000', 'NUMBER')).toBe(
      '1.000.000.000.000.000.000.000.000',
    );
    expect(formatDisplayValue(null, 'MONEY')).toBe('—');
  });

  it('parses PT-BR and plain decimal inputs cleanly', () => {
    expect(parsePtBrNumberInput('1.234,56')).toBe('1234.56');
    expect(parsePtBrNumberInput('R$ 500,00')).toBe('500.00');
    expect(parsePtBrNumberInput('\u221212,5')).toBe('-12.5');
    expect(parsePtBrNumberInput('42.75')).toBe('42.75');
    expect(parsePtBrNumberInput('')).toBe('');
    expect(parsePtBrNumberInput('abc')).toBeNull();
  });
});
