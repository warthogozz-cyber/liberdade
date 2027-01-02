import type { Decimal } from './decimal'

export type ValueType = 'MONEY' | 'PERCENT' | 'NUMBER' | 'TEXT' | 'FORMULA'
export type VariableMode = 'MANUAL' | 'FORMULA' | 'CONNECTED'
export type BindingSource =
  | 'INDICATOR_SELIC_TARGET'
  | 'INDICATOR_CDI'
  | 'INDICATOR_IPCA_12M'
  | 'LEDGER_MONTH_INCOME'
  | 'LEDGER_MONTH_EXPENSE'
  | 'LEDGER_ACTIVE_BALANCE'
  | 'PLANNING_RESERVE_BALANCE'
  | 'PLANNING_RESERVE_MONTHLY_COST'

export function isOfficialIndicatorSource(source: BindingSource | null | undefined): boolean {
  return (
    source === 'INDICATOR_SELIC_TARGET' ||
    source === 'INDICATOR_CDI' ||
    source === 'INDICATOR_IPCA_12M'
  )
}

export interface BindingSnapshot {
  value: string | null
  referenceDate: string | null
  sourceName: string | null
  sourceUrl: string | null
  stale: boolean
  unavailable: boolean
  updatedAt: string | null
}

export interface VariableBinding {
  source: BindingSource | null
  fallbackValue?: string | null
  snapshot?: BindingSnapshot | null
}

export interface VariableDef {
  slug: string
  label: string
  type: ValueType
  mode: VariableMode
  value?: string | null
  formula?: string | null
  binding?: VariableBinding | null
}

export interface ColumnDef {
  slug: string
  label: string
  type: ValueType
  format?: ValueType | null
  formula?: string | null
}

export interface RowDef {
  id: string
  cells: Record<string, string | null>
}

export interface TableDef {
  slug: string
  title: string
  columns: ColumnDef[]
  rows: RowDef[]
}

export interface SummaryDef {
  slug: string
  label: string
  format: ValueType
  formula: string
}

export interface ChartDef {
  title: string
  type: 'BAR' | 'LINE' | 'PIE'
  tableSlug: string
  labelColumnSlug: string
  valueColumnSlug: string
}

export interface BoardDefinition {
  schemaVersion: number
  currency?: string | null
  variables: VariableDef[]
  tables: TableDef[]
  summaries: SummaryDef[]
  chart?: ChartDef | null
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
  | 'LIMIT_EXCEEDED'
  | 'DISCONNECTED_BINDING'

export interface FormulaError {
  code: ErrorCode
  detail: string
}

export function isRecoverableError(error: FormulaError): boolean {
  return error.code !== 'CYCLE' && error.code !== 'LIMIT_EXCEEDED' && error.code !== 'SYNTAX_ERROR'
}

export interface EvaluatedCell {
  raw: string | null
  formatted: string | null
  type: ValueType
  error: FormulaError | null
}

export interface EvaluatedTable {
  rows: Record<string, Record<string, EvaluatedCell>>
}

export interface EvaluationResult {
  variables: Record<string, EvaluatedCell>
  tables: Record<string, EvaluatedTable>
  summaries: Record<string, EvaluatedCell>
  hasErrors: boolean
  cycleNodes: string[]
  hasOfficialIndicators: boolean
}

export type FormulaValue =
  | { kind: 'number'; value: Decimal }
  | { kind: 'text'; value: string }
  | { kind: 'bool'; value: boolean }
  | { kind: 'empty' }
  | { kind: 'error'; error: FormulaError }

export type UnaryOp = 'PLUS' | 'MINUS' | 'NOT'
export type BinaryOp =
  'ADD' | 'SUB' | 'MUL' | 'DIV' | 'POW' | 'EQ' | 'NEQ' | 'LT' | 'LTE' | 'GT' | 'GTE' | 'AND' | 'OR'

export type FormulaNode =
  | { kind: 'number'; value: Decimal }
  | { kind: 'string'; value: string }
  | { kind: 'bool'; value: boolean }
  | { kind: 'ref'; slug: string }
  | { kind: 'columnRef'; tableSlug: string; columnSlug: string }
  | { kind: 'unary'; op: UnaryOp; operand: FormulaNode }
  | { kind: 'binary'; op: BinaryOp; left: FormulaNode; right: FormulaNode }
  | { kind: 'call'; name: string; args: FormulaNode[] }
