import type { EChartsCoreOption } from 'echarts/core'
import type { ChartDef, EvaluatedTable, TableDef } from './engine/types'

/** Local accessible palette (contrast >= 3:1 on #ffffff and #12303a). */
export const BUILDER_CHART_PALETTE = ['#009689', '#3080ff', '#f54900', '#7c3aed'] as const

export interface ChartPoint {
  label: string
  raw: string
  numeric: number
}

export function extractChartPoints(
  chart: ChartDef,
  table: TableDef | undefined,
  evaluatedTable: EvaluatedTable | undefined,
): ChartPoint[] {
  if (!table || !evaluatedTable) return []
  const points: ChartPoint[] = []
  for (const row of table.rows) {
    const evalRow = evaluatedTable.rows[row.id]
    if (!evalRow) continue
    const labelCell = evalRow[chart.labelColumnSlug]
    const valueCell = evalRow[chart.valueColumnSlug]
    if (!valueCell || valueCell.error || valueCell.raw == null || valueCell.raw === '') continue
    const numeric = Number(valueCell.raw)
    if (!Number.isFinite(numeric)) continue
    const label = labelCell?.formatted ?? labelCell?.raw ?? row.id
    points.push({ label, raw: valueCell.raw, numeric })
  }
  return points
}

export function buildBoardChartOption(
  chart: ChartDef,
  points: readonly ChartPoint[],
  textColor: string,
  animate: boolean,
): EChartsCoreOption {
  if (chart.type === 'PIE') {
    return {
      animation: animate,
      color: [...BUILDER_CHART_PALETTE],
      textStyle: { color: textColor },
      series: [
        {
          type: 'pie',
          radius: ['35%', '70%'],
          label: { color: textColor },
          data: points.map((p) => ({ name: p.label, value: p.numeric })),
        },
      ],
    }
  }

  return {
    animation: animate,
    color: [...BUILDER_CHART_PALETTE],
    textStyle: { color: textColor },
    grid: { left: 48, right: 16, top: 16, bottom: 32 },
    xAxis: {
      type: 'category',
      data: points.map((p) => p.label),
      axisLabel: { color: textColor },
    },
    yAxis: {
      type: 'value',
      axisLabel: { color: textColor },
    },
    series: [
      {
        type: chart.type === 'LINE' ? 'line' : 'bar',
        data: points.map((p) => p.numeric),
      },
    ],
  }
}
