import { useId } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'
import { formatDisplayValue } from './engine/format'
import type { ColumnDef, EvaluatedTable, TableDef } from './engine/types'
import { formatFormulaError } from './SummariesSection'

interface TableSectionProps {
  table: TableDef
  evaluated: EvaluatedTable | undefined
  currency: string
  canEditStructure: boolean
  onChangeCell: (tableSlug: string, rowId: string, colSlug: string, value: string) => void
  onAddRow: (tableSlug: string) => void
  onRemoveRow: (tableSlug: string, rowId: string) => void
  onEditColumnFormula: (tableSlug: string, column: ColumnDef) => void
}

const focus = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'

export function TableSection({
  table,
  evaluated,
  currency,
  canEditStructure,
  onChangeCell,
  onAddRow,
  onRemoveRow,
  onEditColumnFormula,
}: TableSectionProps) {
  const intl = useIntl()
  const headingId = useId()

  return (
    <section aria-labelledby={headingId} className="flex flex-col gap-3">
      <div className="flex items-center justify-between gap-2">
        <h3 id={headingId} className="text-base font-semibold">
          {table.label}{' '}
          <span className="font-mono text-xs font-normal text-text-muted">({table.slug})</span>
        </h3>
        {canEditStructure && (
          <button
            type="button"
            onClick={() => onAddRow(table.slug)}
            className={`min-h-12 rounded-field border border-primary px-3 text-sm font-medium text-primary ${focus}`}
          >
            <FormattedMessage id="builder.board.addRow" />
          </button>
        )}
      </div>

      {table.rows.length === 0 ? (
        <p className="text-sm text-text-muted">
          <FormattedMessage id="builder.board.emptyRows" />
        </p>
      ) : (
        <>
          {/* Mobile-first stacked cards (< md, zero forced horizontal scroll at 375px) */}
          <div className="flex flex-col gap-3 md:hidden">
            {table.rows.map((row, rowIndex) => (
              <div
                key={row.id}
                className="flex flex-col gap-3 rounded-field border border-text-muted/30 bg-surface p-4"
              >
                {table.columns.map((col) => {
                  const evalCell = evaluated?.rows[row.id]?.[col.slug]
                  const fieldId = `m-${table.slug}-${row.id}-${col.slug}`
                  const isFormula = col.type === 'FORMULA'
                  return (
                    <div key={col.slug} className="flex flex-col gap-1">
                      <label htmlFor={fieldId} className="text-xs font-medium text-text-muted">
                        {col.label}
                      </label>
                      {isFormula ? (
                        <p className="text-base font-semibold tabular-nums">
                          {evalCell?.error ? (
                            <span className="text-sm text-danger">
                              {formatFormulaError(intl, evalCell.error)}
                            </span>
                          ) : (
                            formatDisplayValue(
                              evalCell?.raw,
                              col.format ?? 'NUMBER',
                              currency,
                            )
                          )}
                        </p>
                      ) : (
                        <input
                          id={fieldId}
                          type="text"
                          inputMode={col.type === 'TEXT' ? 'text' : 'decimal'}
                          value={row.cells[col.slug] ?? ''}
                          onChange={(event) =>
                            onChangeCell(table.slug, row.id, col.slug, event.target.value)
                          }
                          className={`min-h-12 w-full rounded-field border border-text-muted/50 bg-surface px-3 text-base tabular-nums ${focus}`}
                        />
                      )}
                    </div>
                  )
                })}
                {canEditStructure && (
                  <button
                    type="button"
                    aria-label={`${intl.formatMessage({ id: 'builder.board.removeRow' })} ${rowIndex + 1}`}
                    onClick={() => onRemoveRow(table.slug, row.id)}
                    className={`min-h-12 self-start rounded-field border border-danger/40 px-3 text-xs font-medium text-danger ${focus}`}
                  >
                    <FormattedMessage id="builder.board.removeRow" />
                  </button>
                )}
              </div>
            ))}
          </div>

          {/* Desktop semantic table (>= md) with keyboard-scrollable region */}
          <div
            tabIndex={0}
            role="region"
            aria-labelledby={headingId}
            className="hidden overflow-x-auto rounded-field border border-text-muted/30 bg-surface md:block"
          >
            <table className="w-full border-collapse text-left text-sm">
              <thead className="border-b border-text-muted/20 bg-surface">
                <tr>
                  {table.columns.map((col) => (
                    <th key={col.slug} scope="col" className="px-3 py-2 font-semibold">
                      <div className="flex items-center gap-2">
                        <span>{col.label}</span>
                        {canEditStructure && col.type === 'FORMULA' && (
                          <button
                            type="button"
                            onClick={() => onEditColumnFormula(table.slug, col)}
                            className={`rounded px-2 py-1 text-xs font-medium text-primary underline ${focus}`}
                          >
                            <FormattedMessage id="builder.board.editFormula" />
                          </button>
                        )}
                      </div>
                    </th>
                  ))}
                  {canEditStructure && <th scope="col" className="px-3 py-2" />}
                </tr>
              </thead>
              <tbody>
                {table.rows.map((row, rowIndex) => (
                  <tr key={row.id} className="border-b border-text-muted/15 last:border-b-0">
                    {table.columns.map((col) => {
                      const evalCell = evaluated?.rows[row.id]?.[col.slug]
                      const isFormula = col.type === 'FORMULA'
                      return (
                        <td key={col.slug} className="px-3 py-2 tabular-nums">
                          {isFormula ? (
                            evalCell?.error ? (
                              <span className="text-xs font-medium text-danger">
                                {formatFormulaError(intl, evalCell.error)}
                              </span>
                            ) : (
                              formatDisplayValue(
                                evalCell?.raw,
                                col.format ?? 'NUMBER',
                                currency,
                              )
                            )
                          ) : (
                            <input
                              type="text"
                              aria-label={`${col.label} ${rowIndex + 1}`}
                              inputMode={col.type === 'TEXT' ? 'text' : 'decimal'}
                              value={row.cells[col.slug] ?? ''}
                              onChange={(event) =>
                                onChangeCell(table.slug, row.id, col.slug, event.target.value)
                              }
                              className={`min-h-12 w-full rounded-field border border-text-muted/40 bg-surface px-2 text-base tabular-nums ${focus}`}
                            />
                          )}
                        </td>
                      )
                    })}
                    {canEditStructure && (
                      <td className="px-3 py-2">
                        <button
                          type="button"
                          onClick={() => onRemoveRow(table.slug, row.id)}
                          className={`min-h-12 rounded-field border border-danger/40 px-3 text-xs font-medium text-danger ${focus}`}
                        >
                          <FormattedMessage id="builder.board.removeRow" />
                        </button>
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}
    </section>
  )
}
