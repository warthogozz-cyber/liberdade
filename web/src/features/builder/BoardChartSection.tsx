import { useId, useMemo } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'
import { registerMessages } from '@/shared/i18n'
import { EChart } from '@/shared/ui/EChart'
import { buildBoardChartOption, extractChartPoints } from './chartOptions'
import { formatDisplayValue } from './engine/format'
import type { ChartDef, EvaluatedTable, TableDef, ValueType } from './engine/types'
import { builderMessages } from './messages.pt-BR'

registerMessages(builderMessages)

interface BoardChartSectionProps {
  chart: ChartDef | null | undefined
  tables: TableDef[]
  evaluatedTables: Record<string, EvaluatedTable>
  currency: string
  canEditStructure: boolean
  onChangeChart: (next: ChartDef | null) => void
}

const focus = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'

function isNumericColumn(type: ValueType, format?: ValueType | null): boolean {
  const effective = type === 'FORMULA' ? (format ?? 'NUMBER') : type
  return effective !== 'TEXT'
}

export function BoardChartSection({
  chart,
  tables,
  evaluatedTables,
  currency,
  canEditStructure,
  onChangeChart,
}: BoardChartSectionProps) {
  const intl = useIntl()
  const headingId = useId()
  const typeId = useId()
  const titleId = useId()
  const tableId = useId()
  const labelColId = useId()
  const valueColId = useId()

  const activeTable = useMemo(
    () => (chart ? tables.find((t) => t.slug === chart.tableSlug) : tables[0]),
    [chart, tables],
  )

  const numericColumns = useMemo(
    () => (activeTable?.columns ?? []).filter((c) => isNumericColumn(c.type, c.format)),
    [activeTable],
  )

  const points = useMemo(
    () => (chart ? extractChartPoints(chart, activeTable, evaluatedTables[chart.tableSlug]) : []),
    [activeTable, chart, evaluatedTables],
  )

  const animate =
    typeof window !== 'undefined' &&
    typeof window.matchMedia === 'function' &&
    !window.matchMedia('(prefers-reduced-motion: reduce)').matches

  const option = useMemo(
    () =>
      chart && points.length > 0
        ? buildBoardChartOption(chart, points, 'currentColor', animate)
        : null,
    [animate, chart, points],
  )

  const labelColumn = activeTable?.columns.find((c) => c.slug === chart?.labelColumnSlug)
  const valueColumn = activeTable?.columns.find((c) => c.slug === chart?.valueColumnSlug)
  const valueFormat: ValueType =
    valueColumn?.type === 'FORMULA'
      ? (valueColumn.format ?? 'NUMBER')
      : (valueColumn?.type ?? 'NUMBER')

  function handleTypeChange(nextType: 'NONE' | 'BAR' | 'LINE' | 'PIE') {
    if (nextType === 'NONE') {
      onChangeChart(null)
      return
    }
    const baseTable = activeTable ?? tables[0]
    if (!baseTable) return
    const firstLabel = baseTable.columns[0]?.slug ?? ''
    const firstValue =
      baseTable.columns.find((c) => isNumericColumn(c.type, c.format))?.slug ?? firstLabel
    onChangeChart({
      type: nextType,
      title: chart?.title || intl.formatMessage({ id: 'builder.chart.defaultTitle' }),
      tableSlug: chart?.tableSlug || baseTable.slug,
      labelColumnSlug: chart?.labelColumnSlug || firstLabel,
      valueColumnSlug: chart?.valueColumnSlug || firstValue,
    })
  }

  if (!canEditStructure && (!chart || points.length === 0)) {
    return null
  }

  return (
    <section aria-labelledby={headingId} className="flex flex-col gap-4">
      <h2 id={headingId} className="text-lg font-semibold">
        <FormattedMessage id="builder.chart.heading" />
      </h2>

      {canEditStructure && tables.length > 0 && (
        <div className="grid grid-cols-1 gap-3 rounded-field border border-text-muted/30 bg-surface p-4 sm:grid-cols-2">
          <div className="flex flex-col gap-1">
            <label htmlFor={typeId} className="text-xs font-medium text-text-muted">
              <FormattedMessage id="builder.chart.typeLabel" />
            </label>
            <select
              id={typeId}
              value={chart?.type ?? 'NONE'}
              onChange={(event) =>
                handleTypeChange(event.target.value as 'NONE' | 'BAR' | 'LINE' | 'PIE')
              }
              className={`min-h-12 w-full rounded-field border border-text-muted/50 bg-surface px-3 text-base ${focus}`}
            >
              <option value="NONE">{intl.formatMessage({ id: 'builder.chart.type.NONE' })}</option>
              <option value="BAR">{intl.formatMessage({ id: 'builder.chart.type.BAR' })}</option>
              <option value="LINE">{intl.formatMessage({ id: 'builder.chart.type.LINE' })}</option>
              <option value="PIE">{intl.formatMessage({ id: 'builder.chart.type.PIE' })}</option>
            </select>
          </div>

          {chart && (
            <>
              <div className="flex flex-col gap-1">
                <label htmlFor={titleId} className="text-xs font-medium text-text-muted">
                  <FormattedMessage id="builder.chart.titleLabel" />
                </label>
                <input
                  id={titleId}
                  type="text"
                  value={chart.title}
                  onChange={(event) => onChangeChart({ ...chart, title: event.target.value })}
                  className={`min-h-12 w-full rounded-field border border-text-muted/50 bg-surface px-3 text-base ${focus}`}
                />
              </div>

              <div className="flex flex-col gap-1">
                <label htmlFor={tableId} className="text-xs font-medium text-text-muted">
                  <FormattedMessage id="builder.chart.tableLabel" />
                </label>
                <select
                  id={tableId}
                  value={chart.tableSlug}
                  onChange={(event) => {
                    const nextTable = tables.find((t) => t.slug === event.target.value)
                    if (!nextTable) return
                    const nextLabel = nextTable.columns[0]?.slug ?? ''
                    const nextValue =
                      nextTable.columns.find((c) => isNumericColumn(c.type, c.format))?.slug ??
                      nextLabel
                    onChangeChart({
                      ...chart,
                      tableSlug: nextTable.slug,
                      labelColumnSlug: nextLabel,
                      valueColumnSlug: nextValue,
                    })
                  }}
                  className={`min-h-12 w-full rounded-field border border-text-muted/50 bg-surface px-3 text-base ${focus}`}
                >
                  {tables.map((t) => (
                    <option key={t.slug} value={t.slug}>
                      {t.title}
                    </option>
                  ))}
                </select>
              </div>

              <div className="flex flex-col gap-1">
                <label htmlFor={labelColId} className="text-xs font-medium text-text-muted">
                  <FormattedMessage id="builder.chart.labelCol" />
                </label>
                <select
                  id={labelColId}
                  value={chart.labelColumnSlug}
                  onChange={(event) =>
                    onChangeChart({ ...chart, labelColumnSlug: event.target.value })
                  }
                  className={`min-h-12 w-full rounded-field border border-text-muted/50 bg-surface px-3 text-base ${focus}`}
                >
                  {(activeTable?.columns ?? []).map((c) => (
                    <option key={c.slug} value={c.slug}>
                      {c.label}
                    </option>
                  ))}
                </select>
              </div>

              <div className="flex flex-col gap-1">
                <label htmlFor={valueColId} className="text-xs font-medium text-text-muted">
                  <FormattedMessage id="builder.chart.valueCol" />
                </label>
                <select
                  id={valueColId}
                  value={chart.valueColumnSlug}
                  onChange={(event) =>
                    onChangeChart({ ...chart, valueColumnSlug: event.target.value })
                  }
                  className={`min-h-12 w-full rounded-field border border-text-muted/50 bg-surface px-3 text-base ${focus}`}
                >
                  {numericColumns.map((c) => (
                    <option key={c.slug} value={c.slug}>
                      {c.label}
                    </option>
                  ))}
                </select>
              </div>
            </>
          )}
        </div>
      )}

      {chart && option && points.length > 0 ? (
        <div className="flex flex-col gap-4 rounded-field border border-text-muted/30 bg-surface p-4">
          <EChart option={option} height={240} />
          <div className="overflow-x-auto">
            <table className="w-full border-collapse text-left text-sm">
              <caption className="mb-2 text-left text-sm font-semibold">{chart.title}</caption>
              <thead className="border-b border-text-muted/20">
                <tr>
                  <th scope="col" className="px-3 py-2 font-semibold">
                    {labelColumn?.label ?? chart.labelColumnSlug}
                  </th>
                  <th scope="col" className="px-3 py-2 text-right font-semibold">
                    {valueColumn?.label ?? chart.valueColumnSlug}
                  </th>
                </tr>
              </thead>
              <tbody>
                {points.map((point) => (
                  <tr
                    key={`${point.label}-${point.raw}`}
                    className="border-b border-text-muted/15 last:border-b-0"
                  >
                    <td className="px-3 py-2">{point.label}</td>
                    <td className="px-3 py-2 text-right tabular-nums">
                      {formatDisplayValue(point.raw, valueFormat, currency)}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      ) : chart ? (
        <p className="text-sm text-text-muted">
          <FormattedMessage id="builder.chart.empty" />
        </p>
      ) : null}
    </section>
  )
}
