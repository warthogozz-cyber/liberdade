interface AccessibleTableProps {
  caption: string
  headers: readonly string[]
  rows: readonly (readonly string[])[]
}

/**
 * Accessible HTML table companion rendered alongside every simulator chart (`aria-hidden="true"`).
 */
export function AccessibleTable({ caption, headers, rows }: AccessibleTableProps) {
  return (
    <div className="overflow-x-auto rounded-field border border-text-muted/30">
      <table className="w-full border-collapse text-left text-sm">
        <caption className="border-b border-text-muted/20 px-3 py-2 text-left font-medium text-text">
          {caption}
        </caption>
        <thead>
          <tr className="border-b border-text-muted/20 bg-surface">
            {headers.map((header, index) => (
              <th
                key={`${header}-${index}`}
                scope="col"
                className={`whitespace-nowrap px-3 py-2 font-semibold text-text ${
                  index === 0 ? 'text-left' : 'text-right'
                }`}
              >
                {header}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {rows.map((row, rowIndex) => (
            <tr key={rowIndex} className="border-b border-text-muted/15 last:border-b-0">
              {row.map((cell, cellIndex) => (
                <td
                  key={cellIndex}
                  className={`whitespace-nowrap px-3 py-2 tabular-nums text-text ${
                    cellIndex === 0 ? 'text-left' : 'text-right'
                  }`}
                >
                  {cell}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
