import { cleanup, screen, within } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderWithProviders } from '@/shared/testing'
import { BoardChartSection } from './BoardChartSection'
import type { ChartDef, EvaluatedTable, TableDef } from './engine/types'

vi.mock('@/shared/ui/EChart', () => ({
  EChart: ({ height }: { height: number }) => (
    <div aria-hidden="true" data-chart="" style={{ height }} />
  ),
}))

afterEach(cleanup)

const table: TableDef = {
  slug: 'despesas',
  title: 'Despesas',
  columns: [
    { slug: 'item', label: 'Item', type: 'TEXT' },
    { slug: 'valor', label: 'Valor', type: 'MONEY' },
  ],
  rows: [
    { id: 'r1', cells: { item: 'Aluguel', valor: '2200' } },
    { id: 'r2', cells: { item: 'Luz', valor: '280' } },
  ],
}

const evaluatedTables: Record<string, EvaluatedTable> = {
  despesas: {
    rows: {
      r1: {
        item: { raw: 'Aluguel', formatted: 'Aluguel', type: 'TEXT', error: null },
        valor: { raw: '2200', formatted: '2200.00', type: 'MONEY', error: null },
      },
      r2: {
        item: { raw: 'Luz', formatted: 'Luz', type: 'TEXT', error: null },
        valor: { raw: '280', formatted: '280.00', type: 'MONEY', error: null },
      },
    },
  },
}

const chart: ChartDef = {
  type: 'BAR',
  title: 'Despesas por item',
  tableSlug: 'despesas',
  labelColumnSlug: 'item',
  valueColumnSlug: 'valor',
}

describe('BoardChartSection', () => {
  it('rendersAriaHiddenChartWithAccessibleEquivalentTableAndHidesControlsForViewer', () => {
    const { container } = renderWithProviders(
      <BoardChartSection
        chart={chart}
        tables={[table]}
        evaluatedTables={evaluatedTables}
        currency="BRL"
        canEditStructure={false}
        onChangeChart={() => {}}
      />,
      { path: '/mais/construtor/b1' },
    )

    expect(container.querySelector('[data-chart][aria-hidden="true"]')).not.toBeNull()
    expect(screen.queryByLabelText('Tipo de gráfico')).not.toBeInTheDocument()

    const tbl = screen.getByRole('table', { name: 'Despesas por item' })
    expect(within(tbl).getByRole('columnheader', { name: 'Item' })).toBeInTheDocument()
    expect(within(tbl).getByRole('columnheader', { name: 'Valor' })).toBeInTheDocument()
    expect(within(tbl).getByText('Aluguel')).toBeInTheDocument()
    expect(within(tbl).getByText(/R\$\s*2\.200,00/)).toBeInTheDocument()
  })
})
