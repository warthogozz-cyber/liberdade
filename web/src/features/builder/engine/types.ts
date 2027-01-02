import type { Decimal } from './decimal';

export type ValueType = 'MONEY' | 'PERCENT' | 'NUMBER' | 'TEXT' | 'FORMULA';
export type VariableMode = 'MANUAL' | 'FORMULA' | 'CONNECTED';
export type BindingSource =
  | 'MONTHLY_INCOME'
  | 'MONTHLY_EXPENSES'
  | 'RESERVE_TOTAL'
  | 'PERSONAL_INFLATION_12M'
  | 'BCB_SELIC'
  | 'BCB_IPCA_12M';

export interface BindingSnapshot {
  value: string | null;
  refreshedAt: string | null;
  referenceDate: string | null;
}

export interface VariableBinding {
  source: BindingSource;
  fallbackValue: string | null;
  snapshot: BindingSnapshot | null;
}

export interface VariableDef {
  id: string;
  slug: string;
  label: string;
  type: ValueType;
  mode: VariableMode;
  value: string | null;
  formula: string | null;
  binding: VariableBinding | null;
}

export interface ColumnDef {
  id: string;
  slug: string;
  label: string;
  type: ValueType;
  formula: string | null;
}

export interface RowDef {
  id: string;
  cells: Record<string, string | null>;
}

export interface TableDef {
  id: string;
  slug: string;
  label: string;
  columns: ColumnDef[];
  rows: RowDef[];
}

export interface SummaryDef {
  id: string;
  slug: string;
  label: string;
  format: ValueType;
  formula: string;
}

export interface ChartDef {
  id: string;
  title: string;
  type: string;
  tableSlug: string;
  labelColumnSlug: string;
  valueColumnSlug: string;
}

export interface BoardDefinition {
  schemaVersion: number;
  currency: string;
  variables: VariableDef[];
  tables: TableDef[];
  summaries: SummaryDef[];
  charts: ChartDef[];
}

export type ErrorCode =
  | 'DIV_ZERO'
  | 'CYCLE'
  | 'SYNTAX_ERROR'
  | 'UNKNOWN_REF'
  | 'TYPE_ERROR'
  | 'ARITY_ERROR'
  | 'DOMAIN_ERROR'
  | 'OVERFLOW'
  | 'LIMIT_EXCEEDED';

export interface FormulaError {
  code: ErrorCode;
  detail: string;
}

export function isRecoverableError(error: FormulaError): boolean {
  return (
    error.code !== 'CYCLE' &&
    error.code !== 'LIMIT_EXCEEDED' &&
    error.code !== 'SYNTAX_ERROR'
  );
}

export interface EvaluatedCell {
  raw: string | null;
  formatted: string | null;
  error: FormulaError | null;
}

export interface EvaluatedTable {
  slug: string;
  rows: Array<Record<string, EvaluatedCell>>;
}

export interface EvaluationResult {
  variables: Record<string, EvaluatedCell>;
  tables: Record<string, EvaluatedTable>;
  summaries: Record<string, EvaluatedCell>;
  hasErrors: boolean;
  cycleNodes: string[];
  hasOfficialIndicators: boolean;
}

export type FormulaValue =
  | { kind: 'number'; value: Decimal }
  | { kind: 'text'; value: string }
  | { kind: 'bool'; value: boolean }
  | { kind: 'empty' }
  | { kind: 'error'; error: FormulaError };

export type UnaryOp = 'PLUS' | 'MINUS' | 'NOT';
export type BinaryOp =
  | 'ADD'
  | 'SUB'
  | 'MUL'
  | 'DIV'
  | 'POW'
  | 'EQ'
  | 'NEQ'
  | 'LT'
  | 'LTE'
  | 'GT'
  | 'GTE'
  | 'AND'
  | 'OR';

export type FormulaNode =
  | { kind: 'number'; value: Decimal }
  | { kind: 'string'; value: string }
  | { kind: 'bool'; value: boolean }
  | { kind: 'ref'; slug: string }
  | { kind: 'columnRef'; tableSlug: string; columnSlug: string }
  | { kind: 'unary'; op: UnaryOp; operand: FormulaNode }
  | { kind: 'binary'; op: BinaryOp; left: FormulaNode; right: FormulaNode }
  | { kind: 'call'; name: string; args: FormulaNode[] };
