import { describe, expect, it } from 'vitest'
import {
  BUILDER_CHART_PALETTE,
  buildBoardChartOption,
  extractChartPoints,
} from './chartOptions'
import type { ChartDef, EvaluatedTable, TableDef } from './engine/types'

const table: TableDef = {
  slug: 'contas',
  title: 'Contas',
  columns: [
    { slug: 'item', label: 'Conta', type: 'TEXT' },
    { slug: 'valor', label: 'Valor', type: 'MONEY' },
  ],
  rows: [
    { id: 'r1', cells: { item: 'Aluguel', valor: '2000' } },
    { id: 'r2', cells: { item: 'Erro', valor: null } },
    { id: 'r3', cells: { item: 'Luz', valor: '300' } },
  ],
}

const evaluated: EvaluatedTable = {
  rows: {
    r1: {
      item: { raw: 'Aluguel', formatted: 'Aluguel', type: 'TEXT', error: null },
      valor: { raw: '2000', formatted: '2000.00', type: 'MONEY', error: null },
    },
    r2: {
      item: { raw: 'Erro', formatted: 'Erro', type: 'TEXT', error: null },
      valor: {
        raw: null,
        formatted: null,
        type: 'MONEY',
        error: { code: 'DIV_ZERO', detail: 'Divisão por zero' },
      },
    },
    r3: {
      item: { raw: 'Luz', formatted: 'Luz', type: 'TEXT', error: null },
      valor: { raw: '300', formatted: '300.00', type: 'MONEY', error: null },
    },
  },
}

describe('builder chartOptions', () => {
  it('skips rows with formula errors and builds BAR, LINE and PIE options with accessible palette', () => {
    const barChart: ChartDef = {
      type: 'BAR',
      title: 'Contas do mês',
      tableSlug: 'contas',
      labelColumnSlug: 'item',
      valueColumnSlug: 'valor',
    }
    const points = extractChartPoints(barChart, table, evaluated)
    expect(points).toHaveLength(2)
    expect(points.map((p) => p.label)).toEqual(['Aluguel', 'Luz'])

    const barOpt = buildBoardChartOption(barChart, points, '#12303a', false)
    expect(barOpt.animation).toBe(false)
    expect(barOpt.color).toEqual([...BUILDER_CHART_PALETTE])

    const lineOpt = buildBoardChartOption({ ...barChart, type: 'LINE' }, points, '#ffffff', true)
    expect(lineOpt.animation).toBe(true)

    const pieOpt = buildBoardChartOption({ ...barChart, type: 'PIE' }, points, '#ffffff', false)
    expect(pieOpt.animation).toBe(false)
    expect(pieOpt.series).toBeDefined()
  })
})
