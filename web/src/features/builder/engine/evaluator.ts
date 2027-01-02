import { DependencyGraph } from './dag';
import { Decimal, DecimalMathError, formatNumber, toPlainRaw } from './decimal';
import { BOARD_LIMITS } from './limits';
import { ParseError, parseFormula, type ParsedFormula } from './parser';
import {
  isOfficialIndicatorSource,
  isRecoverableError,
  type BinaryOp,
  type BoardDefinition,
  type ColumnDef,
  type ErrorCode,
  type EvaluatedCell,
  type EvaluatedTable,
  type EvaluationResult,
  type FormulaError,
  type FormulaNode,
  type FormulaValue,
  type SummaryDef,
  type TableDef,
  type ValueType,
  type VariableDef,
} from './types';

interface EvalContext {
  resolveRef(slug: string): FormulaValue | undefined;
  resolveColumn(tableSlug: string, columnSlug: string): FormulaValue[] | undefined;
}

export class EvalBudget {
  private ops = 0;
  private readonly deadlineMs: number;

  constructor(
    private readonly maxOps: number = BOARD_LIMITS.MAX_EVAL_OPS,
    maxEvalMs: number = BOARD_LIMITS.MAX_EVAL_MS,
  ) {
    this.deadlineMs = Date.now() + maxEvalMs;
  }

  tick(): FormulaError | null {
    this.ops++;
    if (this.ops > this.maxOps) {
      return { code: 'LIMIT_EXCEEDED', detail: 'Limite de operações de cálculo excedido' };
    }
    if ((this.ops & 63) === 0 && Date.now() > this.deadlineMs) {
      return { code: 'LIMIT_EXCEEDED', detail: 'Tempo limite de cálculo excedido' };
    }
    return null;
  }
}

export function evaluateBoard(
  definition: BoardDefinition,
  budget: EvalBudget = new EvalBudget(),
): EvaluationResult {
  const variables = definition.variables ?? [];
  const tables = definition.tables ?? [];
  const summaries = definition.summaries ?? [];

  const varBySlug = new Map<string, VariableDef>();
  const tableBySlug = new Map<string, TableDef>();
  const summaryBySlug = new Map<string, SummaryDef>();
  const colByKey = new Map<string, ColumnDef>();

  let hasOfficialIndicators = false;
  for (const v of variables) {
    varBySlug.set(v.slug, v);
    if (v.mode === 'CONNECTED' && isOfficialIndicatorSource(v.binding?.source)) {
      hasOfficialIndicators = true;
    }
  }
  for (const t of tables) {
    tableBySlug.set(t.slug, t);
    for (const c of t.columns ?? []) {
      colByKey.set(`${t.slug}.${c.slug}`, c);
    }
  }
  for (const s of summaries) {
    summaryBySlug.set(s.slug, s);
  }

  const graph = new DependencyGraph();
  const parsedFormulas = new Map<string, ParsedFormula>();
  const parseErrors = new Map<string, FormulaError>();

  for (const v of variables) {
    const nodeId = varNode(v.slug);
    graph.addNode(nodeId);
    if (v.mode === 'FORMULA') {
      parseIntoGraph(
        nodeId,
        v.formula,
        null,
        varBySlug,
        summaryBySlug,
        colByKey,
        graph,
        parsedFormulas,
        parseErrors,
      );
    }
  }
  for (const t of tables) {
    for (const c of t.columns ?? []) {
      const nodeId = colNode(t.slug, c.slug);
      graph.addNode(nodeId);
      if (c.type === 'FORMULA') {
        parseIntoGraph(
          nodeId,
          c.formula,
          t,
          varBySlug,
          summaryBySlug,
          colByKey,
          graph,
          parsedFormulas,
          parseErrors,
        );
      }
    }
  }
  for (const s of summaries) {
    const nodeId = sumNode(s.slug);
    graph.addNode(nodeId);
    parseIntoGraph(
      nodeId,
      s.formula,
      null,
      varBySlug,
      summaryBySlug,
      colByKey,
      graph,
      parsedFormulas,
      parseErrors,
    );
  }

  const order = graph.sort();
  const globalValues = new Map<string, FormulaValue>();
  const columnRuntimeValues = new Map<string, FormulaValue[]>();

  const cycleError: FormulaError = { code: 'CYCLE', detail: 'Dependência circular detectada' };
  for (const cycleNode of order.cycleNodes) {
    if (cycleNode.startsWith('var:')) {
      globalValues.set(cycleNode.slice(4), { kind: 'error', error: cycleError });
    } else if (cycleNode.startsWith('sum:')) {
      globalValues.set(cycleNode.slice(4), { kind: 'error', error: cycleError });
    } else if (cycleNode.startsWith('col:')) {
      const key = cycleNode.slice(4);
      const dot = key.indexOf('.');
      const t = tableBySlug.get(key.slice(0, dot));
      const rowCount = t?.rows?.length ?? 0;
      columnRuntimeValues.set(
        key,
        Array.from({ length: rowCount }, () => ({ kind: 'error', error: cycleError })),
      );
    }
  }

  for (const nodeId of order.evaluationOrder) {
    if (nodeId.startsWith('var:')) {
      const slug = nodeId.slice(4);
      const v = varBySlug.get(slug);
      if (v) {
        globalValues.set(
          slug,
          evaluateVariable(
            v,
            nodeId,
            globalValues,
            columnRuntimeValues,
            parsedFormulas,
            parseErrors,
            budget,
          ),
        );
      }
    } else if (nodeId.startsWith('col:')) {
      const key = nodeId.slice(4);
      const dot = key.indexOf('.');
      const tableSlug = key.slice(0, dot);
      const table = tableBySlug.get(tableSlug);
      const col = colByKey.get(key);
      if (table && col) {
        columnRuntimeValues.set(
          key,
          evaluateColumn(
            table,
            col,
            nodeId,
            globalValues,
            columnRuntimeValues,
            parsedFormulas,
            parseErrors,
            budget,
          ),
        );
      }
    } else if (nodeId.startsWith('sum:')) {
      const slug = nodeId.slice(4);
      globalValues.set(
        slug,
        evaluateFormulaNode(
          nodeId,
          null,
          -1,
          globalValues,
          columnRuntimeValues,
          parsedFormulas,
          parseErrors,
          budget,
        ),
      );
    }
  }

  let hasErrors = order.cycleNodes.size > 0;

  const varCells: Record<string, EvaluatedCell> = {};
  for (const v of variables) {
    const fv = globalValues.get(v.slug) ?? { kind: 'empty' };
    const cell = toEvaluatedCell(fv, v.type);
    if (cell.error) hasErrors = true;
    varCells[v.slug] = cell;
  }

  const tableOutputs: Record<string, EvaluatedTable> = {};
  for (const t of tables) {
    const rowsOut: Record<string, Record<string, EvaluatedCell>> = {};
    const rows = t.rows ?? [];
    const cols = t.columns ?? [];
    for (let rIdx = 0; rIdx < rows.length; rIdx++) {
      const row = rows[rIdx];
      const rowCells: Record<string, EvaluatedCell> = {};
      for (const c of cols) {
        const colVals = columnRuntimeValues.get(`${t.slug}.${c.slug}`);
        const fv: FormulaValue =
          colVals && rIdx < colVals.length ? colVals[rIdx] : { kind: 'empty' };
        const targetType: ValueType = c.type === 'FORMULA' ? (c.format ?? 'NUMBER') : c.type;
        const cell = toEvaluatedCell(fv, targetType);
        if (cell.error) hasErrors = true;
        rowCells[c.slug] = cell;
      }
      rowsOut[row.id] = rowCells;
    }
    tableOutputs[t.slug] = { rows: rowsOut };
  }

  const summaryCells: Record<string, EvaluatedCell> = {};
  for (const s of summaries) {
    const fv = globalValues.get(s.slug) ?? { kind: 'empty' };
    const cell = toEvaluatedCell(fv, s.format);
    if (cell.error) hasErrors = true;
    summaryCells[s.slug] = cell;
  }

  return {
    variables: varCells,
    tables: tableOutputs,
    summaries: summaryCells,
    hasErrors,
    cycleNodes: Array.from(order.cycleNodes),
    hasOfficialIndicators,
  };
}

function parseIntoGraph(
  nodeId: string,
  formula: string | null | undefined,
  ownerTable: TableDef | null,
  varBySlug: Map<string, VariableDef>,
  summaryBySlug: Map<string, SummaryDef>,
  colByKey: Map<string, ColumnDef>,
  graph: DependencyGraph,
  parsedFormulas: Map<string, ParsedFormula>,
  parseErrors: Map<string, FormulaError>,
): void {
  try {
    const parsed = parseFormula(formula);
    parsedFormulas.set(nodeId, parsed);
    for (const ref of parsed.refs) {
      if (ownerTable && hasColumn(ownerTable, ref)) {
        graph.addDependency(nodeId, colNode(ownerTable.slug, ref));
      } else if (varBySlug.has(ref)) {
        graph.addDependency(nodeId, varNode(ref));
      } else if (summaryBySlug.has(ref)) {
        graph.addDependency(nodeId, sumNode(ref));
      }
    }
    for (const colRef of parsed.columnRefs) {
      if (colByKey.has(colRef)) {
        const dot = colRef.indexOf('.');
        graph.addDependency(nodeId, colNode(colRef.slice(0, dot), colRef.slice(dot + 1)));
      }
    }
  } catch (err) {
    if (err instanceof ParseError) {
      parseErrors.set(nodeId, err.error);
    } else {
      throw err;
    }
  }
}

function evaluateVariable(
  v: VariableDef,
  nodeId: string,
  globalValues: Map<string, FormulaValue>,
  columnRuntimeValues: Map<string, FormulaValue[]>,
  parsedFormulas: Map<string, ParsedFormula>,
  parseErrors: Map<string, FormulaError>,
  budget: EvalBudget,
): FormulaValue {
  switch (v.mode) {
    case 'MANUAL':
      return parseScalar(v.value, v.type);
    case 'FORMULA':
      return evaluateFormulaNode(
        nodeId,
        null,
        -1,
        globalValues,
        columnRuntimeValues,
        parsedFormulas,
        parseErrors,
        budget,
      );
    case 'CONNECTED':
      return resolveConnected(v);
  }
}

function resolveConnected(v: VariableDef): FormulaValue {
  const binding = v.binding;
  if (!binding) {
    return errorValue('DISCONNECTED_BINDING', 'Variável sem conexão configurada');
  }
  const snapVal = binding.snapshot?.value;
  if (snapVal != null && snapVal.trim() !== '') {
    return parseScalar(snapVal, v.type);
  }
  if (binding.fallbackValue != null && binding.fallbackValue.trim() !== '') {
    return parseScalar(binding.fallbackValue, v.type);
  }
  return errorValue('DISCONNECTED_BINDING', 'Valor conectado indisponível');
}

function evaluateColumn(
  table: TableDef,
  col: ColumnDef,
  nodeId: string,
  globalValues: Map<string, FormulaValue>,
  columnRuntimeValues: Map<string, FormulaValue[]>,
  parsedFormulas: Map<string, ParsedFormula>,
  parseErrors: Map<string, FormulaError>,
  budget: EvalBudget,
): FormulaValue[] {
  const rows = table.rows ?? [];
  if (col.type !== 'FORMULA') {
    return rows.map((row) => parseScalar(row.cells?.[col.slug], col.type));
  }
  return rows.map((_, rIdx) =>
    evaluateFormulaNode(
      nodeId,
      table,
      rIdx,
      globalValues,
      columnRuntimeValues,
      parsedFormulas,
      parseErrors,
      budget,
    ),
  );
}

function evaluateFormulaNode(
  nodeId: string,
  ownerTable: TableDef | null,
  rowIndex: number,
  globalValues: Map<string, FormulaValue>,
  columnRuntimeValues: Map<string, FormulaValue[]>,
  parsedFormulas: Map<string, ParsedFormula>,
  parseErrors: Map<string, FormulaError>,
  budget: EvalBudget,
): FormulaValue {
  const parseErr = parseErrors.get(nodeId);
  if (parseErr) {
    return { kind: 'error', error: parseErr };
  }
  const parsed = parsedFormulas.get(nodeId);
  if (!parsed) {
    return errorValue('SYNTAX_ERROR', 'Fórmula ausente');
  }
  const ctx: EvalContext = {
    resolveRef(slug: string) {
      if (ownerTable && rowIndex >= 0) {
        const sameTableCol = columnRuntimeValues.get(`${ownerTable.slug}.${slug}`);
        if (sameTableCol && rowIndex < sameTableCol.length) {
          return sameTableCol[rowIndex];
        }
      }
      return globalValues.get(slug);
    },
    resolveColumn(tableSlug: string, columnSlug: string) {
      return columnRuntimeValues.get(`${tableSlug}.${columnSlug}`);
    },
  };
  return evalNode(parsed.root, ctx, budget);
}

function evalNode(node: FormulaNode, ctx: EvalContext, budget: EvalBudget): FormulaValue {
  const budgetErr = budget.tick();
  if (budgetErr) {
    return { kind: 'error', error: budgetErr };
  }
  switch (node.kind) {
    case 'number':
      return { kind: 'number', value: node.value };
    case 'string':
      return { kind: 'text', value: node.value };
    case 'bool':
      return { kind: 'bool', value: node.value };
    case 'ref': {
      const resolved = ctx.resolveRef(node.slug);
      return resolved ?? errorValue('UNKNOWN_REF', `Referência não encontrada: ${node.slug}`);
    }
    case 'columnRef':
      return errorValue(
        'TYPE_ERROR',
        `Referência de coluna só pode ser usada em função agregadora: ${node.tableSlug}.${node.columnSlug}`,
      );
    case 'unary':
      return evalUnary(node.op, node.operand, ctx, budget);
    case 'binary':
      return evalBinary(node.op, node.left, node.right, ctx, budget);
    case 'call':
      return evalCall(node.name, node.args, ctx, budget);
  }
}

function evalUnary(
  op: 'PLUS' | 'MINUS' | 'NOT',
  operandNode: FormulaNode,
  ctx: EvalContext,
  budget: EvalBudget,
): FormulaValue {
  const operand = evalNode(operandNode, ctx, budget);
  if (operand.kind === 'error') return operand;
  switch (op) {
    case 'PLUS': {
      const n = toNumber(operand);
      return n ? { kind: 'number', value: n } : errorValue('TYPE_ERROR', "Operador '+' exige número");
    }
    case 'MINUS': {
      const n = toNumber(operand);
      if (!n) return errorValue('TYPE_ERROR', "Operador '-' exige número");
      try {
        return { kind: 'number', value: n.negate() };
      } catch (err) {
        if (err instanceof DecimalMathError) return { kind: 'error', error: err.error };
        throw err;
      }
    }
    case 'NOT':
      if (operand.kind === 'bool') return { kind: 'bool', value: !operand.value };
      return errorValue('TYPE_ERROR', "Operador 'NAO' exige valor lógico");
  }
}

function evalBinary(
  op: BinaryOp,
  leftNode: FormulaNode,
  rightNode: FormulaNode,
  ctx: EvalContext,
  budget: EvalBudget,
): FormulaValue {
  if (op === 'AND') {
    const left = evalNode(leftNode, ctx, budget);
    if (left.kind === 'error') return left;
    if (left.kind !== 'bool') return errorValue('TYPE_ERROR', "Operador 'E' exige valores lógicos");
    if (!left.value) return { kind: 'bool', value: false };
    const right = evalNode(rightNode, ctx, budget);
    if (right.kind === 'error') return right;
    if (right.kind !== 'bool') return errorValue('TYPE_ERROR', "Operador 'E' exige valores lógicos");
    return { kind: 'bool', value: right.value };
  }
  if (op === 'OR') {
    const left = evalNode(leftNode, ctx, budget);
    if (left.kind === 'error') return left;
    if (left.kind !== 'bool') return errorValue('TYPE_ERROR', "Operador 'OU' exige valores lógicos");
    if (left.value) return { kind: 'bool', value: true };
    const right = evalNode(rightNode, ctx, budget);
    if (right.kind === 'error') return right;
    if (right.kind !== 'bool') return errorValue('TYPE_ERROR', "Operador 'OU' exige valores lógicos");
    return { kind: 'bool', value: right.value };
  }

  const left = evalNode(leftNode, ctx, budget);
  if (left.kind === 'error') return left;
  const right = evalNode(rightNode, ctx, budget);
  if (right.kind === 'error') return right;

  switch (op) {
    case 'ADD':
    case 'SUB':
    case 'MUL':
    case 'DIV':
    case 'POW':
      return evalArithmetic(op, left, right);
    case 'EQ':
    case 'NEQ':
      return evalEquality(op === 'EQ', left, right);
    case 'LT':
    case 'LTE':
    case 'GT':
    case 'GTE':
      return evalOrdering(op, left, right);
  }
}

function evalArithmetic(
  op: 'ADD' | 'SUB' | 'MUL' | 'DIV' | 'POW',
  left: FormulaValue,
  right: FormulaValue,
): FormulaValue {
  const a = toNumber(left);
  const b = toNumber(right);
  if (!a || !b) return errorValue('TYPE_ERROR', 'Operação aritmética exige números');
  try {
    switch (op) {
      case 'ADD':
        return { kind: 'number', value: a.add(b) };
      case 'SUB':
        return { kind: 'number', value: a.sub(b) };
      case 'MUL':
        return { kind: 'number', value: a.mul(b) };
      case 'DIV':
        return { kind: 'number', value: a.div(b) };
      case 'POW':
        return { kind: 'number', value: a.pow(b) };
    }
  } catch (err) {
    if (err instanceof DecimalMathError) return { kind: 'error', error: err.error };
    throw err;
  }
}

function evalEquality(eq: boolean, left: FormulaValue, right: FormulaValue): FormulaValue {
  if (
    (left.kind === 'number' || left.kind === 'empty') &&
    (right.kind === 'number' || right.kind === 'empty')
  ) {
    const a = toNumber(left) ?? Decimal.ZERO;
    const b = toNumber(right) ?? Decimal.ZERO;
    const same = a.cmp(b) === 0;
    return { kind: 'bool', value: eq === same };
  }
  if (left.kind === 'text' && right.kind === 'text') {
    return { kind: 'bool', value: eq === (left.value === right.value) };
  }
  if (left.kind === 'bool' && right.kind === 'bool') {
    return { kind: 'bool', value: eq === (left.value === right.value) };
  }
  return errorValue('TYPE_ERROR', 'Comparação entre tipos incompatíveis');
}

function evalOrdering(
  op: 'LT' | 'LTE' | 'GT' | 'GTE',
  left: FormulaValue,
  right: FormulaValue,
): FormulaValue {
  const a = toNumber(left);
  const b = toNumber(right);
  if (!a || !b) return errorValue('TYPE_ERROR', 'Comparação numérica exige números');
  const cmp = a.cmp(b);
  switch (op) {
    case 'LT':
      return { kind: 'bool', value: cmp < 0 };
    case 'LTE':
      return { kind: 'bool', value: cmp <= 0 };
    case 'GT':
      return { kind: 'bool', value: cmp > 0 };
    case 'GTE':
      return { kind: 'bool', value: cmp >= 0 };
  }
}

function evalCall(
  fnName: string,
  args: FormulaNode[],
  ctx: EvalContext,
  budget: EvalBudget,
): FormulaValue {
  switch (fnName.toLowerCase()) {
    case 'soma':
    case 'sum':
      return evalAggregate(args, ctx, budget, 'SUM');
    case 'media':
    case 'average':
    case 'avg':
      return evalAggregate(args, ctx, budget, 'AVG');
    case 'min':
      return evalAggregate(args, ctx, budget, 'MIN');
    case 'max':
      return evalAggregate(args, ctx, budget, 'MAX');
    case 'contar':
    case 'count':
      return evalAggregate(args, ctx, budget, 'COUNT');
    case 'se':
    case 'if':
      return evalIf(args, ctx, budget);
    case 'arred':
    case 'round':
      return evalRound(args, ctx, budget);
    case 'abs':
      return evalAbs(args, ctx, budget);
    case 'seerro':
    case 'iferror':
      return evalIfError(args, ctx, budget);
    case 'e':
    case 'and':
      return evalLogicalAll(args, ctx, budget);
    case 'ou':
    case 'or':
      return evalLogicalAny(args, ctx, budget);
    case 'nao':
    case 'not':
      return evalLogicalNot(args, ctx, budget);
    default:
      return errorValue('SYNTAX_ERROR', `Função desconhecida: ${fnName}`);
  }
}

function evalAggregate(
  args: FormulaNode[],
  ctx: EvalContext,
  budget: EvalBudget,
  kind: 'SUM' | 'AVG' | 'MIN' | 'MAX' | 'COUNT',
): FormulaValue {
  if (args.length === 0) {
    return errorValue('SYNTAX_ERROR', 'Função agregadora exige ao menos um argumento');
  }
  const numbers: Decimal[] = [];
  for (const arg of args) {
    if (arg.kind === 'columnRef') {
      const colValues = ctx.resolveColumn(arg.tableSlug, arg.columnSlug);
      if (!colValues) {
        return errorValue('UNKNOWN_REF', `Coluna não encontrada: ${arg.tableSlug}.${arg.columnSlug}`);
      }
      for (const v of colValues) {
        const budgetErr = budget.tick();
        if (budgetErr) return { kind: 'error', error: budgetErr };
        if (v.kind === 'error') return v;
        if (v.kind === 'number') numbers.push(v.value);
      }
    } else {
      const v = evalNode(arg, ctx, budget);
      if (v.kind === 'error') return v;
      if (v.kind === 'number') {
        numbers.push(v.value);
      } else if (v.kind !== 'empty') {
        return errorValue('TYPE_ERROR', 'Argumento de função agregadora deve ser numérico');
      }
    }
  }
  if (kind === 'COUNT') {
    return { kind: 'number', value: Decimal.fromInt(numbers.length) };
  }
  if (numbers.length === 0) {
    if (kind === 'AVG') return errorValue('DIV_ZERO', 'Média sem valores numéricos');
    return { kind: 'number', value: Decimal.ZERO };
  }
  try {
    switch (kind) {
      case 'SUM': {
        let total = Decimal.ZERO;
        for (const n of numbers) total = total.add(n);
        return { kind: 'number', value: total };
      }
      case 'AVG': {
        let total = Decimal.ZERO;
        for (const n of numbers) total = total.add(n);
        return { kind: 'number', value: total.div(Decimal.fromInt(numbers.length)) };
      }
      case 'MIN': {
        let best = numbers[0];
        for (let i = 1; i < numbers.length; i++) {
          if (numbers[i].cmp(best) < 0) best = numbers[i];
        }
        return { kind: 'number', value: best };
      }
      case 'MAX': {
        let best = numbers[0];
        for (let i = 1; i < numbers.length; i++) {
          if (numbers[i].cmp(best) > 0) best = numbers[i];
        }
        return { kind: 'number', value: best };
      }
    }
  } catch (err) {
    if (err instanceof DecimalMathError) return { kind: 'error', error: err.error };
    throw err;
  }
}

function evalIf(args: FormulaNode[], ctx: EvalContext, budget: EvalBudget): FormulaValue {
  if (args.length !== 3) return errorValue('SYNTAX_ERROR', 'SE exige 3 argumentos');
  const cond = evalNode(args[0], ctx, budget);
  if (cond.kind === 'error') return cond;
  if (cond.kind !== 'bool') return errorValue('TYPE_ERROR', 'A condição de SE deve ser lógica');
  return cond.value ? evalNode(args[1], ctx, budget) : evalNode(args[2], ctx, budget);
}

function evalRound(args: FormulaNode[], ctx: EvalContext, budget: EvalBudget): FormulaValue {
  if (args.length !== 2) return errorValue('SYNTAX_ERROR', 'ARRED exige 2 argumentos');
  const val = evalNode(args[0], ctx, budget);
  if (val.kind === 'error') return val;
  const places = evalNode(args[1], ctx, budget);
  if (places.kind === 'error') return places;
  const n = toNumber(val);
  const p = toNumber(places);
  if (!n || !p) return errorValue('TYPE_ERROR', 'ARRED exige argumentos numéricos');
  try {
    return { kind: 'number', value: n.round(p) };
  } catch (err) {
    if (err instanceof DecimalMathError) return { kind: 'error', error: err.error };
    throw err;
  }
}

function evalAbs(args: FormulaNode[], ctx: EvalContext, budget: EvalBudget): FormulaValue {
  if (args.length !== 1) return errorValue('SYNTAX_ERROR', 'ABS exige 1 argumento');
  const val = evalNode(args[0], ctx, budget);
  if (val.kind === 'error') return val;
  const n = toNumber(val);
  if (!n) return errorValue('TYPE_ERROR', 'ABS exige argumento numérico');
  try {
    return { kind: 'number', value: n.abs() };
  } catch (err) {
    if (err instanceof DecimalMathError) return { kind: 'error', error: err.error };
    throw err;
  }
}

function evalIfError(args: FormulaNode[], ctx: EvalContext, budget: EvalBudget): FormulaValue {
  if (args.length !== 2) return errorValue('SYNTAX_ERROR', 'SEERRO exige 2 argumentos');
  const primary = evalNode(args[0], ctx, budget);
  if (primary.kind === 'error') {
    if (!isRecoverableError(primary.error)) return primary;
    return evalNode(args[1], ctx, budget);
  }
  return primary;
}

function evalLogicalAll(args: FormulaNode[], ctx: EvalContext, budget: EvalBudget): FormulaValue {
  if (args.length < 2) return errorValue('SYNTAX_ERROR', 'E exige ao menos 2 argumentos');
  for (const arg of args) {
    const v = evalNode(arg, ctx, budget);
    if (v.kind === 'error') return v;
    if (v.kind !== 'bool') return errorValue('TYPE_ERROR', 'E exige argumentos lógicos');
    if (!v.value) return { kind: 'bool', value: false };
  }
  return { kind: 'bool', value: true };
}

function evalLogicalAny(args: FormulaNode[], ctx: EvalContext, budget: EvalBudget): FormulaValue {
  if (args.length < 2) return errorValue('SYNTAX_ERROR', 'OU exige ao menos 2 argumentos');
  for (const arg of args) {
    const v = evalNode(arg, ctx, budget);
    if (v.kind === 'error') return v;
    if (v.kind !== 'bool') return errorValue('TYPE_ERROR', 'OU exige argumentos lógicos');
    if (v.value) return { kind: 'bool', value: true };
  }
  return { kind: 'bool', value: false };
}

function evalLogicalNot(args: FormulaNode[], ctx: EvalContext, budget: EvalBudget): FormulaValue {
  if (args.length !== 1) return errorValue('SYNTAX_ERROR', 'NAO exige 1 argumento');
  const v = evalNode(args[0], ctx, budget);
  if (v.kind === 'error') return v;
  if (v.kind !== 'bool') return errorValue('TYPE_ERROR', 'NAO exige argumento lógico');
  return { kind: 'bool', value: !v.value };
}

function parseScalar(raw: string | null | undefined, type: ValueType): FormulaValue {
  if (type === 'TEXT') {
    return { kind: 'text', value: raw ?? '' };
  }
  if (raw == null || raw.trim() === '') {
    return { kind: 'empty' };
  }
  try {
    const dec = Decimal.parse(raw.trim().replace(',', '.'));
    if (dec.absRaw().cmp(Decimal.MAX_MAGNITUDE) > 0) {
      return errorValue('OVERFLOW', 'Valor fora do limite permitido');
    }
    return { kind: 'number', value: dec };
  } catch {
    return errorValue('TYPE_ERROR', 'Valor numérico inválido');
  }
}

function toEvaluatedCell(fv: FormulaValue, targetType: ValueType): EvaluatedCell {
  switch (fv.kind) {
    case 'number':
      return {
        raw: toPlainRaw(fv.value),
        formatted: formatNumber(fv.value, targetType),
        type: targetType,
        error: null,
      };
    case 'text':
      return { raw: fv.value, formatted: fv.value, type: targetType, error: null };
    case 'bool': {
      const text = fv.value ? 'true' : 'false';
      return { raw: text, formatted: text, type: targetType, error: null };
    }
    case 'empty':
      return { raw: null, formatted: null, type: targetType, error: null };
    case 'error':
      return { raw: null, formatted: null, type: targetType, error: fv.error };
  }
}

function toNumber(value: FormulaValue): Decimal | null {
  if (value.kind === 'number') return value.value;
  if (value.kind === 'empty') return Decimal.ZERO;
  return null;
}

function errorValue(code: ErrorCode, detail: string): FormulaValue {
  return { kind: 'error', error: { code, detail } };
}

function hasColumn(table: TableDef, colSlug: string): boolean {
  return (table.columns ?? []).some((c) => c.slug === colSlug);
}

function varNode(slug: string): string {
  return `var:${slug}`;
}

function colNode(tableSlug: string, colSlug: string): string {
  return `col:${tableSlug}.${colSlug}`;
}

function sumNode(slug: string): string {
  return `sum:${slug}`;
}
