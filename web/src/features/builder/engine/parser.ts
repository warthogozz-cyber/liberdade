import { Decimal, DecimalMathError } from './decimal';
import { LexError, tokenize, type Token, type TokenKind } from './lexer';
import { BOARD_LIMITS } from './limits';
import type { BinaryOp, ErrorCode, FormulaError, FormulaNode } from './types';

export interface ParsedFormula {
  root: FormulaNode;
  refs: Set<string>;
  columnRefs: Set<string>;
}

export class ParseError extends Error {
  readonly error: FormulaError;

  constructor(codeOrError: ErrorCode | FormulaError, detail?: string) {
    const error =
      typeof codeOrError === 'string'
        ? { code: codeOrError, detail: detail ?? '' }
        : codeOrError;
    super(error.detail);
    this.name = 'ParseError';
    this.error = error;
  }
}

export function parseFormula(source: string | null | undefined): ParsedFormula {
  let tokens: Token[];
  try {
    tokens = tokenize(source);
  } catch (err) {
    if (err instanceof LexError) {
      throw new ParseError(err.error);
    }
    throw err;
  }
  const parser = new Parser(tokens);
  if (parser.peek().kind === 'EOF') {
    throw new ParseError('SYNTAX_ERROR', 'Fórmula vazia');
  }
  const root = parser.parseOr(1);
  if (parser.peek().kind !== 'EOF') {
    throw new ParseError('SYNTAX_ERROR', `Trecho inesperado na posição ${parser.peek().position}`);
  }
  return {
    root,
    refs: new Set(parser.refs),
    columnRefs: new Set(parser.columnRefs),
  };
}

class Parser {
  readonly refs = new Set<string>();
  readonly columnRefs = new Set<string>();
  private pos = 0;
  private nodeCount = 0;

  constructor(private readonly tokens: Token[]) {}

  parseOr(depth: number): FormulaNode {
    this.checkDepth(depth);
    let left = this.parseAnd(depth);
    while (this.peek().kind === 'OR') {
      this.advance();
      const right = this.parseAnd(depth + 1);
      left = this.countNode({ kind: 'binary', op: 'OR', left, right });
    }
    return left;
  }

  private parseAnd(depth: number): FormulaNode {
    this.checkDepth(depth);
    let left = this.parseNot(depth);
    while (this.peek().kind === 'AND') {
      this.advance();
      const right = this.parseNot(depth + 1);
      left = this.countNode({ kind: 'binary', op: 'AND', left, right });
    }
    return left;
  }

  private parseNot(depth: number): FormulaNode {
    this.checkDepth(depth);
    if (this.peek().kind === 'NOT' && this.peekNext().kind !== 'LPAREN') {
      this.advance();
      const operand = this.parseNot(depth + 1);
      return this.countNode({ kind: 'unary', op: 'NOT', operand });
    }
    return this.parseComparison(depth);
  }

  private parseComparison(depth: number): FormulaNode {
    this.checkDepth(depth);
    const left = this.parseAdditive(depth);
    const op = comparisonOp(this.peek().kind);
    if (op !== null) {
      this.advance();
      const right = this.parseAdditive(depth + 1);
      if (comparisonOp(this.peek().kind) !== null) {
        throw new ParseError('SYNTAX_ERROR', 'Comparações encadeadas não são suportadas');
      }
      return this.countNode({ kind: 'binary', op, left, right });
    }
    return left;
  }

  private parseAdditive(depth: number): FormulaNode {
    this.checkDepth(depth);
    let left = this.parseMultiplicative(depth);
    while (this.peek().kind === 'PLUS' || this.peek().kind === 'MINUS') {
      const op: BinaryOp = this.advance().kind === 'PLUS' ? 'ADD' : 'SUB';
      const right = this.parseMultiplicative(depth + 1);
      left = this.countNode({ kind: 'binary', op, left, right });
    }
    return left;
  }

  private parseMultiplicative(depth: number): FormulaNode {
    this.checkDepth(depth);
    let left = this.parseUnary(depth);
    while (this.peek().kind === 'STAR' || this.peek().kind === 'SLASH') {
      const op: BinaryOp = this.advance().kind === 'STAR' ? 'MUL' : 'DIV';
      const right = this.parseUnary(depth + 1);
      left = this.countNode({ kind: 'binary', op, left, right });
    }
    return left;
  }

  private parseUnary(depth: number): FormulaNode {
    this.checkDepth(depth);
    if (this.peek().kind === 'PLUS') {
      this.advance();
      return this.countNode({ kind: 'unary', op: 'PLUS', operand: this.parseUnary(depth + 1) });
    }
    if (this.peek().kind === 'MINUS') {
      this.advance();
      return this.countNode({ kind: 'unary', op: 'MINUS', operand: this.parseUnary(depth + 1) });
    }
    return this.parsePower(depth);
  }

  private parsePower(depth: number): FormulaNode {
    this.checkDepth(depth);
    const base = this.parsePrimary(depth);
    if (this.peek().kind === 'CARET') {
      this.advance();
      const exponent = this.parseUnary(depth + 1);
      return this.countNode({ kind: 'binary', op: 'POW', left: base, right: exponent });
    }
    return base;
  }

  private parsePrimary(depth: number): FormulaNode {
    this.checkDepth(depth);
    const token = this.peek();
    switch (token.kind) {
      case 'NUMBER': {
        this.advance();
        try {
          return this.countNode({ kind: 'number', value: Decimal.parse(token.text) });
        } catch (err) {
          if (err instanceof DecimalMathError) {
            throw new ParseError('SYNTAX_ERROR', `Número inválido na posição ${token.position}`);
          }
          throw err;
        }
      }
      case 'STRING':
        this.advance();
        return this.countNode({ kind: 'string', value: token.text });
      case 'BOOLEAN':
        this.advance();
        return this.countNode({ kind: 'bool', value: token.text === 'true' });
      case 'QUALIFIED_IDENT': {
        this.advance();
        const dot = token.text.indexOf('.');
        const tableSlug = token.text.slice(0, dot);
        const columnSlug = token.text.slice(dot + 1);
        this.columnRefs.add(token.text);
        return this.countNode({ kind: 'columnRef', tableSlug, columnSlug });
      }
      case 'IDENT':
      case 'AND':
      case 'OR':
      case 'NOT': {
        if (this.peekNext().kind === 'LPAREN') {
          return this.parseCall(depth);
        }
        if (token.kind !== 'IDENT') {
          throw new ParseError('SYNTAX_ERROR', `Operador inesperado na posição ${token.position}`);
        }
        this.advance();
        this.refs.add(token.text);
        return this.countNode({ kind: 'ref', slug: token.text });
      }
      case 'LPAREN': {
        this.advance();
        const inner = this.parseOr(depth + 1);
        if (this.peek().kind !== 'RPAREN') {
          throw new ParseError('SYNTAX_ERROR', `Parêntese ')' esperado na posição ${this.peek().position}`);
        }
        this.advance();
        return inner;
      }
      default:
        throw new ParseError('SYNTAX_ERROR', `Expressão inesperada na posição ${token.position}`);
    }
  }

  private parseCall(depth: number): FormulaNode {
    const name = this.advance();
    this.advance(); // consume '('
    const args: FormulaNode[] = [];
    if (this.peek().kind !== 'RPAREN') {
      args.push(this.parseOr(depth + 1));
      while (this.peek().kind === 'SEMICOLON') {
        this.advance();
        args.push(this.parseOr(depth + 1));
      }
    }
    if (this.peek().kind !== 'RPAREN') {
      throw new ParseError('SYNTAX_ERROR', `Parêntese ')' esperado na posição ${this.peek().position}`);
    }
    this.advance();
    return this.countNode({ kind: 'call', name: name.text, args });
  }

  private checkDepth(depth: number): void {
    if (depth > BOARD_LIMITS.MAX_AST_DEPTH) {
      throw new ParseError('LIMIT_EXCEEDED', 'Fórmula muito aninhada');
    }
  }

  private countNode<T extends FormulaNode>(node: T): T {
    this.nodeCount++;
    if (this.nodeCount > BOARD_LIMITS.MAX_AST_NODES) {
      throw new ParseError('LIMIT_EXCEEDED', 'Fórmula excede o limite de operações');
    }
    return node;
  }

  peek(): Token {
    return this.tokens[this.pos];
  }

  private peekNext(): Token {
    return this.pos + 1 < this.tokens.length
      ? this.tokens[this.pos + 1]
      : this.tokens[this.tokens.length - 1];
  }

  private advance(): Token {
    const current = this.tokens[this.pos];
    if (this.pos < this.tokens.length - 1) {
      this.pos++;
    }
    return current;
  }
}

function comparisonOp(kind: TokenKind): BinaryOp | null {
  switch (kind) {
    case 'EQ':
      return 'EQ';
    case 'NEQ':
      return 'NEQ';
    case 'LT':
      return 'LT';
    case 'LTE':
      return 'LTE';
    case 'GT':
      return 'GT';
    case 'GTE':
      return 'GTE';
    default:
      return null;
  }
}
