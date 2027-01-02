import type { EChartsCoreOption } from 'echarts/core'
import { formatCompactAxis } from './format'

// Pure on purpose: no DOM and no runtime import of `echarts`, so options are plain data.
// Local WCAG-checked palette (>= 3:1 contrast against both #ffffff and #12303a, D2):
export const LEARN_CHART_PALETTE = [
  '#009689', // teal 600
  '#3080ff', // blue 500
  '#f54900', // orange 600
] as const

const [COLOR_TEAL, COLOR_BLUE, COLOR_ORANGE] = LEARN_CHART_PALETTE

export interface CompoundChartRow {
  year: number
  grossBalance: string
  totalContributed: string
  realBalance?: string | null
}

export interface DebtChartRow {
  month: number
  payoffFirstNet: string
  payBaseAndSaveNet: string
}

export interface ReserveChartRow {
  month: number
  balanceWithoutReturn: string
  balanceWithRealReturn?: string | null
}

function axisStyle(textColor: string) {
  return {
    axisLabel: { color: textColor },
    axisLine: { lineStyle: { color: textColor, opacity: 0.4 } },
    splitLine: { lineStyle: { color: textColor, opacity: 0.15 } },
  }
}

function numericOrNull(value: string | null | undefined): number | null {
  if (value === null || value === undefined) return null
  const parsed = Number(value)
  return Number.isFinite(parsed) ? parsed : null
}

function compactAxisFormatter(value: unknown): string {
  return formatCompactAxis(String(value))
}

/** Line chart option for the compound interest simulator (gross, contributed and optional real). */
export function buildCompoundOption(
  rows: readonly CompoundChartRow[],
  textColor: string,
  animate: boolean,
): EChartsCoreOption {
  const hasReal = rows.some((row) => row.realBalance !== null && row.realBalance !== undefined)
  const series: Record<string, unknown>[] = [
    {
      name: 'Saldo bruto',
      type: 'line',
      showSymbol: false,
      itemStyle: { color: COLOR_TEAL },
      lineStyle: { color: COLOR_TEAL, width: 2 },
      data: rows.map((row) => numericOrNull(row.grossBalance)),
    },
    {
      name: 'Total aportado',
      type: 'line',
      showSymbol: false,
      itemStyle: { color: COLOR_BLUE },
      lineStyle: { color: COLOR_BLUE, width: 2 },
      data: rows.map((row) => numericOrNull(row.totalContributed)),
    },
  ]

  if (hasReal) {
    series.push({
      name: 'Poder de compra real',
      type: 'line',
      showSymbol: false,
      itemStyle: { color: COLOR_ORANGE },
      lineStyle: { color: COLOR_ORANGE, width: 2, type: 'dashed' },
      data: rows.map((row) => numericOrNull(row.realBalance)),
    })
  }

  return {
    animation: animate,
    grid: { top: 20, right: 16, bottom: 28, left: 12, containLabel: true },
    xAxis: {
      type: 'category',
      data: rows.map((row) => String(row.year)),
      ...axisStyle(textColor),
    },
    yAxis: {
      type: 'value',
      ...axisStyle(textColor),
      axisLabel: { color: textColor, formatter: compactAxisFormatter },
    },
    series,
  }
}

/** Comparative bar chart option for cash vs. installments present value. */
export function buildCashVsInstallmentsOption(
  cashPrice: string,
  installmentsPv: string,
  labels: readonly [string, string],
  textColor: string,
  animate: boolean,
): EChartsCoreOption {
  return {
    animation: animate,
    grid: { top: 20, right: 16, bottom: 28, left: 12, containLabel: true },
    xAxis: {
      type: 'category',
      data: [labels[0], labels[1]],
      ...axisStyle(textColor),
    },
    yAxis: {
      type: 'value',
      ...axisStyle(textColor),
      axisLabel: { color: textColor, formatter: compactAxisFormatter },
    },
    series: [
      {
        type: 'bar',
        barMaxWidth: 56,
        data: [
          { value: numericOrNull(cashPrice), itemStyle: { color: COLOR_TEAL } },
          { value: numericOrNull(installmentsPv), itemStyle: { color: COLOR_BLUE } },
        ],
      },
    ],
  }
}

/** Line chart option comparing net position (savings minus debt) for both debt-vs-save paths. */
export function buildDebtVsSaveOption(
  seriesRows: readonly DebtChartRow[],
  textColor: string,
  animate: boolean,
): EChartsCoreOption {
  return {
    animation: animate,
    grid: { top: 20, right: 16, bottom: 28, left: 12, containLabel: true },
    xAxis: {
      type: 'category',
      data: seriesRows.map((row) => String(row.month)),
      ...axisStyle(textColor),
    },
    yAxis: {
      type: 'value',
      ...axisStyle(textColor),
      axisLabel: { color: textColor, formatter: compactAxisFormatter },
    },
    series: [
      {
        name: 'Quitar primeiro',
        type: 'line',
        showSymbol: false,
        itemStyle: { color: COLOR_TEAL },
        lineStyle: { color: COLOR_TEAL, width: 2 },
        data: seriesRows.map((row) => numericOrNull(row.payoffFirstNet)),
      },
      {
        name: 'Pagar base e guardar',
        type: 'line',
        showSymbol: false,
        itemStyle: { color: COLOR_ORANGE },
        lineStyle: { color: COLOR_ORANGE, width: 2, type: 'dashed' },
        data: seriesRows.map((row) => numericOrNull(row.payBaseAndSaveNet)),
      },
    ],
  }
}

/** Line chart option showing reserve growth toward the target amount. */
export function buildReservePlannerOption(
  seriesRows: readonly ReserveChartRow[],
  targetAmount: string,
  textColor: string,
  animate: boolean,
): EChartsCoreOption {
  const hasRealReturn = seriesRows.some(
    (row) => row.balanceWithRealReturn !== null && row.balanceWithRealReturn !== undefined,
  )
  const targetNumeric = numericOrNull(targetAmount)
  const series: Record<string, unknown>[] = [
    {
      name: 'Sem rendimento',
      type: 'line',
      showSymbol: false,
      itemStyle: { color: COLOR_TEAL },
      lineStyle: { color: COLOR_TEAL, width: 2 },
      data: seriesRows.map((row) => numericOrNull(row.balanceWithoutReturn)),
    },
  ]

  if (hasRealReturn) {
    series.push({
      name: 'Com retorno real',
      type: 'line',
      showSymbol: false,
      itemStyle: { color: COLOR_BLUE },
      lineStyle: { color: COLOR_BLUE, width: 2 },
      data: seriesRows.map((row) => numericOrNull(row.balanceWithRealReturn)),
    })
  }

  series.push({
    name: 'Meta da reserva',
    type: 'line',
    showSymbol: false,
    itemStyle: { color: COLOR_ORANGE },
    lineStyle: { color: COLOR_ORANGE, width: 2, type: 'dashed' },
    data: seriesRows.map(() => targetNumeric),
  })

  return {
    animation: animate,
    grid: { top: 20, right: 16, bottom: 28, left: 12, containLabel: true },
    xAxis: {
      type: 'category',
      data: seriesRows.map((row) => String(row.month)),
      ...axisStyle(textColor),
    },
    yAxis: {
      type: 'value',
      ...axisStyle(textColor),
      axisLabel: { color: textColor, formatter: compactAxisFormatter },
    },
    series,
  }
}
