import { BOARD_LIMITS } from './limits';
import type { ErrorCode, FormulaError } from './types';

export type TokenKind =
  | 'NUMBER'
  | 'STRING'
  | 'BOOLEAN'
  | 'IDENT'
  | 'QUALIFIED_IDENT'
  | 'PLUS'
  | 'MINUS'
  | 'STAR'
  | 'SLASH'
  | 'CARET'
  | 'LPAREN'
  | 'RPAREN'
  | 'SEMICOLON'
  | 'EQ'
  | 'NEQ'
  | 'LT'
  | 'LTE'
  | 'GT'
  | 'GTE'
  | 'AND'
  | 'OR'
  | 'NOT'
  | 'EOF';

export interface Token {
  kind: TokenKind;
  text: string;
  position: number;
}

export class LexError extends Error {
  readonly error: FormulaError;

  constructor(code: ErrorCode, detail: string) {
    super(detail);
    this.name = 'LexError';
    this.error = { code, detail };
  }
}

function isDigit(c: string): boolean {
  return c >= '0' && c <= '9';
}

function isIdentStart(c: string): boolean {
  return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c === '_';
}

function isIdentPart(c: string): boolean {
  return isIdentStart(c) || isDigit(c);
}

function isWhitespace(c: string): boolean {
  return c === ' ' || c === '\t' || c === '\n' || c === '\r' || c === '\u00a0';
}

export function tokenize(source: string | null | undefined): Token[] {
  if (source == null) {
    throw new LexError('SYNTAX_ERROR', 'Fórmula vazia');
  }
  if (source.length > BOARD_LIMITS.MAX_FORMULA_LENGTH) {
    throw new LexError('LIMIT_EXCEEDED', 'Fórmula excede o limite de caracteres');
  }
  const tokens: Token[] = [];
  let i = 0;
  const len = source.length;
  while (i < len) {
    const c = source[i];
    if (isWhitespace(c)) {
      i++;
      continue;
    }
    const start = i;
    if (isDigit(c)) {
      let num = '';
      let seenSep = false;
      while (i < len) {
        const ch = source[i];
        if (isDigit(ch)) {
          num += ch;
          i++;
        } else if ((ch === '.' || ch === ',') && !seenSep) {
          if (i + 1 >= len || !isDigit(source[i + 1])) {
            throw new LexError('SYNTAX_ERROR', `Número malformado na posição ${i}`);
          }
          seenSep = true;
          num += '.';
          i++;
        } else if (ch === '.' || ch === ',') {
          throw new LexError('SYNTAX_ERROR', `Separador decimal repetido na posição ${i}`);
        } else {
          break;
        }
      }
      if (i < len && isIdentStart(source[i])) {
        throw new LexError('SYNTAX_ERROR', `Número inválido na posição ${start}`);
      }
      tokens.push({ kind: 'NUMBER', text: num, position: start });
      continue;
    }
    if (c === '"') {
      i++;
      let sb = '';
      let closed = false;
      while (i < len) {
        const ch = source[i];
        if (ch === '\\') {
          if (i + 1 >= len) {
            throw new LexError('SYNTAX_ERROR', 'Texto sem fechamento');
          }
          const next = source[i + 1];
          if (next === '"' || next === '\\') {
            sb += next;
            i += 2;
            continue;
          }
          throw new LexError('SYNTAX_ERROR', `Escape inválido em texto na posição ${i}`);
        }
        if (ch === '"') {
          i++;
          closed = true;
          break;
        }
        sb += ch;
        i++;
      }
      if (!closed) {
        throw new LexError('SYNTAX_ERROR', 'Texto sem aspas de fechamento');
      }
      if (sb.length > BOARD_LIMITS.MAX_TEXT_LENGTH) {
        throw new LexError('LIMIT_EXCEEDED', 'Texto excede o limite de caracteres');
      }
      tokens.push({ kind: 'STRING', text: sb, position: start });
      continue;
    }
    if (isIdentStart(c)) {
      while (i < len && isIdentPart(source[i])) {
        i++;
      }
      const first = source.slice(start, i);
      if (i < len && source[i] === '.') {
        i++;
        const secondStart = i;
        if (i >= len || !isIdentStart(source[i])) {
          throw new LexError('SYNTAX_ERROR', `Referência incompleta após '.' na posição ${start}`);
        }
        while (i < len && isIdentPart(source[i])) {
          i++;
        }
        const second = source.slice(secondStart, i);
        if (i < len && source[i] === '.') {
          throw new LexError('SYNTAX_ERROR', `Referência com muitos níveis na posição ${i}`);
        }
        tokens.push({
          kind: 'QUALIFIED_IDENT',
          text: `${first}.${second}`.toLowerCase(),
          position: start,
        });
        continue;
      }
      const lower = first.toLowerCase();
      switch (lower) {
        case 'e':
        case 'and':
          tokens.push({ kind: 'AND', text: lower, position: start });
          break;
        case 'ou':
        case 'or':
          tokens.push({ kind: 'OR', text: lower, position: start });
          break;
        case 'nao':
        case 'not':
          tokens.push({ kind: 'NOT', text: lower, position: start });
          break;
        case 'verdadeiro':
        case 'true':
          tokens.push({ kind: 'BOOLEAN', text: 'true', position: start });
          break;
        case 'falso':
        case 'false':
          tokens.push({ kind: 'BOOLEAN', text: 'false', position: start });
          break;
        default:
          tokens.push({ kind: 'IDENT', text: lower, position: start });
      }
      continue;
    }
    switch (c) {
      case '+':
        tokens.push({ kind: 'PLUS', text: '+', position: start });
        i++;
        break;
      case '-':
        tokens.push({ kind: 'MINUS', text: '-', position: start });
        i++;
        break;
      case '*':
        tokens.push({ kind: 'STAR', text: '*', position: start });
        i++;
        break;
      case '/':
        tokens.push({ kind: 'SLASH', text: '/', position: start });
        i++;
        break;
      case '^':
        tokens.push({ kind: 'CARET', text: '^', position: start });
        i++;
        break;
      case '(':
        tokens.push({ kind: 'LPAREN', text: '(', position: start });
        i++;
        break;
      case ')':
        tokens.push({ kind: 'RPAREN', text: ')', position: start });
        i++;
        break;
      case ';':
        tokens.push({ kind: 'SEMICOLON', text: ';', position: start });
        i++;
        break;
      case '=':
        tokens.push({ kind: 'EQ', text: '=', position: start });
        i++;
        break;
      case '!':
        if (i + 1 < len && source[i + 1] === '=') {
          tokens.push({ kind: 'NEQ', text: '!=', position: start });
          i += 2;
        } else {
          throw new LexError('SYNTAX_ERROR', `Caractere inesperado '!' na posição ${start}`);
        }
        break;
      case '<':
        if (i + 1 < len && source[i + 1] === '=') {
          tokens.push({ kind: 'LTE', text: '<=', position: start });
          i += 2;
        } else if (i + 1 < len && source[i + 1] === '>') {
          tokens.push({ kind: 'NEQ', text: '<>', position: start });
          i += 2;
        } else {
          tokens.push({ kind: 'LT', text: '<', position: start });
          i++;
        }
        break;
      case '>':
        if (i + 1 < len && source[i + 1] === '=') {
          tokens.push({ kind: 'GTE', text: '>=', position: start });
          i += 2;
        } else {
          tokens.push({ kind: 'GT', text: '>', position: start });
          i++;
        }
        break;
      default:
        throw new LexError('SYNTAX_ERROR', `Caractere não reconhecido na posição ${start}`);
    }
  }
  tokens.push({ kind: 'EOF', text: '', position: len });
  return tokens;
}
