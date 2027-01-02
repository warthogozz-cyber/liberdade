import { BOARD_LIMITS } from './limits';
import type { ErrorCode, FormulaError, ValueType } from './types';

const PRECISION = 34;
const INTERNAL_PRECISION = 38;
const MAX_SERIES_ITERATIONS = 500;

export class DecimalMathError extends Error {
  readonly error: FormulaError;

  constructor(code: ErrorCode, detail: string) {
    super(detail);
    this.name = 'DecimalMathError';
    this.error = { code, detail };
  }
}

function absBigInt(n: bigint): bigint {
  return n < 0n ? -n : n;
}

function pow10(n: number): bigint {
  return 10n ** BigInt(n);
}

function digitCount(n: bigint): number {
  const a = absBigInt(n);
  return a === 0n ? 1 : a.toString().length;
}

function divHalfEven(num: bigint, den: bigint): bigint {
  const negative = (num < 0n) !== (den < 0n);
  const a = absBigInt(num);
  const b = absBigInt(den);
  let q = a / b;
  const r = a % b;
  const twiceR = r * 2n;
  if (twiceR > b || (twiceR === b && (q & 1n) === 1n)) {
    q += 1n;
  }
  return negative ? -q : q;
}

function roundToPrecision(coeff: bigint, scale: number, precision: number): Decimal {
  if (coeff === 0n) {
    return Decimal.ZERO;
  }
  const digits = digitCount(coeff);
  if (digits <= precision) {
    return new Decimal(coeff, scale);
  }
  const drop = digits - precision;
  let rounded = divHalfEven(coeff, pow10(drop));
  let newScale = scale - drop;
  if (digitCount(rounded) > precision) {
    rounded = divHalfEven(rounded, 10n);
    newScale -= 1;
  }
  return new Decimal(rounded, newScale);
}

/**
 * Deterministic decimal arithmetic mirroring Java BigDecimal + MathContext.DECIMAL128
 * (34 significant digits, HALF_EVEN) with zero IEEE-754 float usage.
 */
export class Decimal {
  static readonly ZERO = new Decimal(0n, 0);
  static readonly ONE = new Decimal(1n, 0);
  static readonly TWO = new Decimal(2n, 0);
  static readonly MAX_MAGNITUDE = new Decimal(1n, -24);

  readonly coeff: bigint;
  readonly scale: number;

  constructor(coeff: bigint, scale: number) {
    this.coeff = coeff === 0n ? 0n : coeff;
    this.scale = coeff === 0n ? 0 : scale;
  }

  static fromInt(n: number): Decimal {
    return new Decimal(BigInt(n), 0);
  }

  static parse(raw: string): Decimal {
    const trimmed = raw.trim();
    if (!trimmed) {
      throw new DecimalMathError('SYNTAX_ERROR', 'Número vazio');
    }
    const match = /^([+-])?(\d+)(?:\.(\d+))?(?:[eE]([+-]?\d+))?$/.exec(trimmed);
    if (!match) {
      throw new DecimalMathError('SYNTAX_ERROR', `Número inválido: ${raw}`);
    }
    const sign = match[1] === '-' ? -1n : 1n;
    const intPart = match[2];
    const fracPart = match[3] ?? '';
    const expPart = match[4] ? Number.parseInt(match[4], 10) : 0;
    const coeff = sign * BigInt(intPart + fracPart);
    const scale = fracPart.length - expPart;
    return new Decimal(coeff, scale);
  }

  signum(): -1 | 0 | 1 {
    if (this.coeff > 0n) return 1;
    if (this.coeff < 0n) return -1;
    return 0;
  }

  isZero(): boolean {
    return this.coeff === 0n;
  }

  absRaw(): Decimal {
    return this.coeff < 0n ? new Decimal(-this.coeff, this.scale) : this;
  }

  negateRaw(): Decimal {
    return new Decimal(-this.coeff, this.scale);
  }

  roundTo(precision: number): Decimal {
    return roundToPrecision(this.coeff, this.scale, precision);
  }

  setScale(targetScale: number): Decimal {
    if (this.coeff === 0n) {
      return new Decimal(0n, targetScale);
    }
    if (targetScale === this.scale) {
      return this;
    }
    if (targetScale > this.scale) {
      return new Decimal(this.coeff * pow10(targetScale - this.scale), targetScale);
    }
    const drop = this.scale - targetScale;
    return new Decimal(divHalfEven(this.coeff, pow10(drop)), targetScale);
  }

  stripTrailingZeros(): Decimal {
    if (this.coeff === 0n) {
      return Decimal.ZERO;
    }
    let c = this.coeff;
    let s = this.scale;
    while (c % 10n === 0n) {
      c /= 10n;
      s -= 1;
    }
    return new Decimal(c, s);
  }

  cmp(other: Decimal): -1 | 0 | 1 {
    if (this.coeff === 0n && other.coeff === 0n) return 0;
    const sa = this.signum();
    const sb = other.signum();
    if (sa !== sb) return sa < sb ? -1 : 1;
    if (this.scale === other.scale) {
      return this.coeff < other.coeff ? -1 : this.coeff > other.coeff ? 1 : 0;
    }
    if (this.scale > other.scale) {
      const scaledOther = other.coeff * pow10(this.scale - other.scale);
      return this.coeff < scaledOther ? -1 : this.coeff > scaledOther ? 1 : 0;
    }
    const scaledThis = this.coeff * pow10(other.scale - this.scale);
    return scaledThis < other.coeff ? -1 : scaledThis > other.coeff ? 1 : 0;
  }

  addPrec(other: Decimal, precision: number): Decimal {
    if (this.coeff === 0n) return other.roundTo(precision);
    if (other.coeff === 0n) return this.roundTo(precision);
    let sumCoeff: bigint;
    let commonScale: number;
    if (this.scale === other.scale) {
      sumCoeff = this.coeff + other.coeff;
      commonScale = this.scale;
    } else if (this.scale > other.scale) {
      const diff = this.scale - other.scale;
      if (diff > precision + 10 && digitCount(other.coeff) + diff > digitCount(this.coeff) + precision + 4) {
        return other.roundTo(precision);
      }
      sumCoeff = this.coeff + other.coeff * pow10(diff);
      commonScale = this.scale;
    } else {
      const diff = other.scale - this.scale;
      if (diff > precision + 10 && digitCount(this.coeff) + diff > digitCount(other.coeff) + precision + 4) {
        return this.roundTo(precision);
      }
      sumCoeff = this.coeff * pow10(diff) + other.coeff;
      commonScale = other.scale;
    }
    return roundToPrecision(sumCoeff, commonScale, precision);
  }

  subPrec(other: Decimal, precision: number): Decimal {
    return this.addPrec(other.negateRaw(), precision);
  }

  mulPrec(other: Decimal, precision: number): Decimal {
    if (this.coeff === 0n || other.coeff === 0n) return Decimal.ZERO;
    return roundToPrecision(this.coeff * other.coeff, this.scale + other.scale, precision);
  }

  divPrec(other: Decimal, precision: number): Decimal {
    if (other.coeff === 0n) {
      throw new DecimalMathError('DIV_ZERO', 'Divisão por zero');
    }
    if (this.coeff === 0n) {
      return Decimal.ZERO;
    }
    const negative = (this.coeff < 0n) !== (other.coeff < 0n);
    const a = absBigInt(this.coeff);
    const b = absBigInt(other.coeff);
    const da = digitCount(a);
    const db = digitCount(b);

    const shift = precision + db - da;
    let num: bigint;
    let den: bigint;
    let targetScale = this.scale - other.scale + shift;
    if (shift >= 0) {
      num = a * pow10(shift);
      den = b;
    } else {
      num = a;
      den = b * pow10(-shift);
    }

    const pHigh = pow10(precision);
    const pLow = pow10(precision - 1);
    while (num >= den * pHigh) {
      den *= 10n;
      targetScale -= 1;
    }
    while (num < den * pLow) {
      num *= 10n;
      targetScale += 1;
    }

    let q = divHalfEven(num, den);
    if (q >= pHigh) {
      q = divHalfEven(q, 10n);
      targetScale -= 1;
    }
    return new Decimal(negative ? -q : q, targetScale);
  }

  add(other: Decimal): Decimal {
    return checkMagnitude(this.addPrec(other, PRECISION));
  }

  sub(other: Decimal): Decimal {
    return checkMagnitude(this.subPrec(other, PRECISION));
  }

  mul(other: Decimal): Decimal {
    return checkMagnitude(this.mulPrec(other, PRECISION));
  }

  div(other: Decimal): Decimal {
    return checkMagnitude(this.divPrec(other, PRECISION));
  }

  negate(): Decimal {
    return checkMagnitude(this.negateRaw().roundTo(PRECISION));
  }

  abs(): Decimal {
    return checkMagnitude(this.absRaw().roundTo(PRECISION));
  }

  round(places: Decimal): Decimal {
    const stripped = places.stripTrailingZeros();
    if (stripped.scale > 0) {
      throw new DecimalMathError('DOMAIN_ERROR', 'Casas decimais devem ser um número inteiro entre 0 e 6');
    }
    const intVal = stripped.toBigIntExact();
    if (intVal < 0n || intVal > 6n) {
      throw new DecimalMathError('DOMAIN_ERROR', 'Casas decimais devem estar entre 0 e 6');
    }
    return checkMagnitude(this.setScale(Number(intVal)));
  }

  pow(exponent: Decimal): Decimal {
    const strippedExp = exponent.stripTrailingZeros();
    if (strippedExp.scale <= 0) {
      const intExp = strippedExp.toBigIntExact();
      if (absBigInt(intExp) > BigInt(BOARD_LIMITS.MAX_INT_EXPONENT)) {
        throw new DecimalMathError('OVERFLOW', 'Expoente fora do limite permitido');
      }
      const n = Number(intExp);
      if (this.isZero() && n <= 0) {
        throw new DecimalMathError('DOMAIN_ERROR', 'Potência indefinida para base zero');
      }
      if (n === 0) {
        return Decimal.ONE;
      }
      if (this.isZero()) {
        return Decimal.ZERO;
      }
      const positive = intPow(this, Math.abs(n));
      if (n < 0) {
        return checkMagnitude(Decimal.ONE.divPrec(positive, PRECISION));
      }
      return positive;
    }

    if (this.signum() < 0 || (this.isZero() && exponent.signum() <= 0)) {
      throw new DecimalMathError('DOMAIN_ERROR', 'Potência fracionária exige base positiva');
    }
    if (this.isZero()) {
      return Decimal.ZERO;
    }
    if (exponent.absRaw().cmp(Decimal.fromInt(BOARD_LIMITS.MAX_FRAC_EXPONENT)) > 0) {
      throw new DecimalMathError('OVERFLOW', 'Expoente fracionário fora do limite permitido');
    }
    const lnBase = lnInternal(this);
    const y = exponent.mulPrec(lnBase, INTERNAL_PRECISION);
    if (y.absRaw().cmp(MAX_EXP_ARG) > 0) {
      throw new DecimalMathError('OVERFLOW', 'Resultado fora do limite permitido');
    }
    return checkMagnitude(expInternal(y).roundTo(PRECISION));
  }

  toBigIntExact(): bigint {
    if (this.coeff === 0n) return 0n;
    if (this.scale <= 0) {
      return this.coeff * pow10(-this.scale);
    }
    const factor = pow10(this.scale);
    if (this.coeff % factor !== 0n) {
      throw new DecimalMathError('DOMAIN_ERROR', 'Valor não é um número inteiro');
    }
    return this.coeff / factor;
  }

  toPlainString(): string {
    if (this.coeff === 0n) {
      if (this.scale > 0) {
        return `0.${'0'.repeat(this.scale)}`;
      }
      return '0';
    }
    const negative = this.coeff < 0n;
    const digits = absBigInt(this.coeff).toString();
    let result: string;
    if (this.scale <= 0) {
      result = digits + '0'.repeat(-this.scale);
    } else if (digits.length <= this.scale) {
      result = `0.${'0'.repeat(this.scale - digits.length)}${digits}`;
    } else {
      const split = digits.length - this.scale;
      result = `${digits.slice(0, split)}.${digits.slice(split)}`;
    }
    return negative ? `-${result}` : result;
  }
}

const THREE_QUARTERS = Decimal.parse('0.75');
const THREE_HALVES = Decimal.parse('1.5');
const LN2 = Decimal.parse('0.6931471805599453094172321214581765680755');
const EPSILON = new Decimal(1n, 38);
const MAX_EXP_ARG = Decimal.fromInt(60);

export function checkMagnitude(value: Decimal): Decimal {
  if (value.absRaw().cmp(Decimal.MAX_MAGNITUDE) > 0) {
    throw new DecimalMathError('OVERFLOW', 'Resultado fora do limite permitido');
  }
  return value;
}

export function toPlainRaw(value: Decimal): string {
  if (value.isZero()) {
    return '0';
  }
  let stripped = value.stripTrailingZeros();
  if (stripped.scale < 0) {
    stripped = new Decimal(stripped.coeff * pow10(-stripped.scale), 0);
  }
  return stripped.toPlainString();
}

export function formatNumber(value: Decimal, type: ValueType): string {
  switch (type) {
    case 'MONEY':
    case 'PERCENT': {
      const scaled = value.setScale(2);
      return scaled.isZero() ? '0.00' : scaled.toPlainString();
    }
    case 'NUMBER': {
      const scaled = value.setScale(4);
      return toPlainRaw(scaled);
    }
    case 'TEXT':
    case 'FORMULA':
      return toPlainRaw(value);
  }
}

function intPow(base: Decimal, n: number): Decimal {
  let result = Decimal.ONE;
  let factor = base.roundTo(PRECISION);
  let exp = n;
  while (exp > 0) {
    if ((exp & 1) === 1) {
      result = checkMagnitude(result.mulPrec(factor, PRECISION));
    }
    exp >>= 1;
    if (exp > 0) {
      factor = checkMagnitude(factor.mulPrec(factor, PRECISION));
    }
  }
  return result;
}

function lnInternal(x: Decimal): Decimal {
  let m = x.roundTo(INTERNAL_PRECISION);
  let k = 0;
  while (m.cmp(THREE_HALVES) > 0) {
    m = m.divPrec(Decimal.TWO, INTERNAL_PRECISION);
    k++;
  }
  while (m.cmp(THREE_QUARTERS) < 0) {
    m = m.mulPrec(Decimal.TWO, INTERNAL_PRECISION);
    k--;
  }
  const t = m.subPrec(Decimal.ONE, INTERNAL_PRECISION).divPrec(m.addPrec(Decimal.ONE, INTERNAL_PRECISION), INTERNAL_PRECISION);
  const t2 = t.mulPrec(t, INTERNAL_PRECISION);
  let term = t;
  let sum = t;
  for (let i = 3; i < MAX_SERIES_ITERATIONS * 2; i += 2) {
    term = term.mulPrec(t2, INTERNAL_PRECISION);
    const addend = term.divPrec(Decimal.fromInt(i), INTERNAL_PRECISION);
    sum = sum.addPrec(addend, INTERNAL_PRECISION);
    if (addend.absRaw().cmp(EPSILON) < 0) {
      break;
    }
  }
  const lnM = sum.mulPrec(Decimal.TWO, INTERNAL_PRECISION);
  if (k === 0) {
    return lnM;
  }
  return lnM.addPrec(LN2.mulPrec(Decimal.fromInt(k), INTERNAL_PRECISION), INTERNAL_PRECISION);
}

function expInternal(y: Decimal): Decimal {
  const kDec = y.divPrec(LN2, INTERNAL_PRECISION).setScale(0);
  const k = Number(kDec.toBigIntExact());
  const r = y.subPrec(LN2.mulPrec(Decimal.fromInt(k), INTERNAL_PRECISION), INTERNAL_PRECISION);
  let sum = Decimal.ONE;
  let term = Decimal.ONE;
  for (let i = 1; i < MAX_SERIES_ITERATIONS; i++) {
    term = term.mulPrec(r, INTERNAL_PRECISION).divPrec(Decimal.fromInt(i), INTERNAL_PRECISION);
    sum = sum.addPrec(term, INTERNAL_PRECISION);
    if (term.absRaw().cmp(EPSILON) < 0) {
      break;
    }
  }
  if (k === 0) {
    return sum;
  }
  const scale = intPowInternal(Decimal.TWO, Math.abs(k));
  return k > 0 ? sum.mulPrec(scale, INTERNAL_PRECISION) : sum.divPrec(scale, INTERNAL_PRECISION);
}

function intPowInternal(base: Decimal, n: number): Decimal {
  let result = Decimal.ONE;
  let factor = base;
  let exp = n;
  while (exp > 0) {
    if ((exp & 1) === 1) {
      result = result.mulPrec(factor, INTERNAL_PRECISION);
    }
    exp >>= 1;
    if (exp > 0) {
      factor = factor.mulPrec(factor, INTERNAL_PRECISION);
    }
  }
  return result;
}
