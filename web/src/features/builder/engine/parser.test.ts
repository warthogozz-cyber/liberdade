import { describe, expect, it } from 'vitest';
import { tokenize } from './lexer';
import { ParseError, parseFormula } from './parser';

describe('FormulaLexer and FormulaParser', () => {
  it('parses precedence for NAO, unary minus vs power, and right-associative power', () => {
    // NAO x > 0 => NOT (x > 0)
    const notCmp = parseFormula('NAO x > 0');
    expect(notCmp.root.kind).toBe('unary');
    if (notCmp.root.kind === 'unary') {
      expect(notCmp.root.op).toBe('NOT');
      expect(notCmp.root.operand.kind).toBe('binary');
    }

    // -2 ^ 2 => -(2 ^ 2)
    const negPow = parseFormula('-2 ^ 2');
    expect(negPow.root.kind).toBe('unary');
    if (negPow.root.kind === 'unary') {
      expect(negPow.root.op).toBe('MINUS');
      expect(negPow.root.operand.kind).toBe('binary');
    }

    // 2 ^ -3 => 2 ^ (-3)
    const powNeg = parseFormula('2 ^ -3');
    expect(powNeg.root.kind).toBe('binary');
    if (powNeg.root.kind === 'binary') {
      expect(powNeg.root.op).toBe('POW');
      expect(powNeg.root.right.kind).toBe('unary');
    }

    // 2 ^ 3 ^ 2 => 2 ^ (3 ^ 2)
    const rightAssoc = parseFormula('2 ^ 3 ^ 2');
    expect(rightAssoc.root.kind).toBe('binary');
    if (rightAssoc.root.kind === 'binary') {
      expect(rightAssoc.root.op).toBe('POW');
      expect(rightAssoc.root.right.kind).toBe('binary');
    }
  });

  it('normalizes PT-BR decimal commas with semicolon argument separators and tracks refs', () => {
    const parsed = parseFormula('SE(contas.valor > 10,50 E taxa <= 2,5; SOMA(contas.valor); 0)');
    expect(parsed.refs).toEqual(new Set(['taxa']));
    expect(parsed.columnRefs).toEqual(new Set(['contas.valor']));

    const tokens = tokenize('10,50; 2.25; NAO(FALSO)');
    expect(tokens[0]).toMatchObject({ kind: 'NUMBER', text: '10.50' });
    expect(tokens[2]).toMatchObject({ kind: 'NUMBER', text: '2.25' });
  });

  it('enforces AST depth (> 20), AST node (> 128), and formula length (> 500) limits', () => {
    const deep = '('.repeat(22) + '1' + ')'.repeat(22);
    expect(() => parseFormula(deep)).toThrow(ParseError);
    try {
      parseFormula(deep);
    } catch (err) {
      expect((err as ParseError).error.code).toBe('LIMIT_EXCEEDED');
    }

    const manyNodes = Array.from({ length: 70 }, () => '1').join(' + ');
    try {
      parseFormula(manyNodes);
      expect.fail('expected LIMIT_EXCEEDED');
    } catch (err) {
      expect((err as ParseError).error.code).toBe('LIMIT_EXCEEDED');
    }

    const tooLong = '1' + ' + 1'.repeat(130);
    try {
      parseFormula(tooLong);
      expect.fail('expected LIMIT_EXCEEDED');
    } catch (err) {
      expect((err as ParseError).error.code).toBe('LIMIT_EXCEEDED');
    }
  });
});
