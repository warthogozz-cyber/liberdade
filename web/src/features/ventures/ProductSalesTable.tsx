import { useIntl } from 'react-intl'
import { useFormatMoney } from '@/shared/api'
import type { ActualVsPlanned, PeriodKind, ProductSaleView } from '@/shared/api/ventures'
import { parseCents } from '@/shared/money'
import type { venturesMessages } from './messages.pt-BR'

interface Props {
  periodKind?: PeriodKind
  months: ActualVsPlanned['months']
  productSales: readonly ProductSaleView[]
  otherIncome: ActualVsPlanned['otherIncome']
}

const cell =
  'px-3 py-2 text-right tabular-nums max-md:flex max-md:justify-between max-md:gap-3 max-md:px-0 max-md:py-1 max-md:before:font-normal max-md:before:text-text-muted max-md:before:content-[attr(data-label)]'
const rowHead =
  'px-3 py-2 text-left font-medium max-md:block max-md:px-0 max-md:pb-1 max-md:text-base'

/** Product sales breakdown for actual-vs-planned: single table for SEASON, per-month for MONTHLY. */
export function ProductSalesTable({
  periodKind = 'MONTHLY',
  months,
  productSales,
  otherIncome,
}: Props) {
  const intl = useIntl()
  const formatMoney = useFormatMoney()
  const money = (value: { amount: string }) => formatMoney(parseCents(value.amount))
  const label = (id: keyof typeof venturesMessages) => intl.formatMessage({ id })
  const none = label('ventures.real.none')

  function monthLabel(month: string): string {
    const short = intl.formatDate(`${month}-01T00:00:00Z`, { month: 'short', timeZone: 'UTC' })
    return `${short.replace(/\.$/, '')}/${month.slice(0, 4)}`
  }

  const hasAny =
    productSales.length > 0 ||
    parseCents(otherIncome.amount) !== 0n ||
    months.some(
      (month) => month.productSales.length > 0 || parseCents(month.otherIncome.amount) !== 0n,
    )

  if (!hasAny) {
    return (
      <section
        aria-label={label('ventures.real.productSales')}
        className="rounded-card bg-surface p-4 text-sm text-text-muted"
      >
        <h2 className="mb-1 text-base font-semibold text-text">
          {label('ventures.real.productSales')}
        </h2>
        <p>{label('ventures.real.noProductSales')}</p>
      </section>
    )
  }

  const renderTable = (
    caption: string,
    sales: readonly ProductSaleView[],
    other: { amount: string },
  ) => (
    <table className="w-full border-collapse text-sm max-md:block">
      <caption className="mb-2 text-left font-semibold">{caption}</caption>
      <thead className="max-md:sr-only">
        <tr>
          <th scope="col" className="px-3 py-2 text-left font-medium">
            {label('ventures.real.product')}
          </th>
          <th scope="col" className="px-3 py-2 text-right font-medium">
            {label('ventures.real.unitsSold')}
          </th>
          <th scope="col" className="px-3 py-2 text-right font-medium">
            {label('ventures.real.plannedUnits')}
          </th>
          <th scope="col" className="px-3 py-2 text-right font-medium">
            {label('ventures.real.revenue')}
          </th>
        </tr>
      </thead>
      <tbody className="max-md:flex max-md:flex-col max-md:gap-2">
        {sales.map((item) => (
          <tr
            key={item.productId}
            className="border-t border-border max-md:block max-md:rounded-card max-md:border max-md:p-3"
          >
            <th scope="row" className={rowHead}>
              {item.productName}
            </th>
            <td className={cell} data-label={label('ventures.real.unitsSold')}>
              {item.unitsSold}
            </td>
            <td className={cell} data-label={label('ventures.real.plannedUnits')}>
              {item.plannedUnits ?? none}
            </td>
            <td className={cell} data-label={label('ventures.real.revenue')}>
              {money(item.revenue)}
            </td>
          </tr>
        ))}
        <tr className="border-t border-border font-medium max-md:block max-md:rounded-card max-md:border max-md:p-3">
          <th scope="row" className={rowHead}>
            {label('ventures.real.otherIncome')}
          </th>
          <td className={cell} data-label={label('ventures.real.unitsSold')}>
            {none}
          </td>
          <td className={cell} data-label={label('ventures.real.plannedUnits')}>
            {none}
          </td>
          <td className={cell} data-label={label('ventures.real.revenue')}>
            {money(other)}
          </td>
        </tr>
      </tbody>
    </table>
  )

  if (periodKind === 'SEASON') {
    return (
      <section aria-label={label('ventures.real.productSales')} className="flex flex-col gap-3">
        {renderTable(label('ventures.real.productSales'), productSales, otherIncome)}
      </section>
    )
  }

  return (
    <section aria-label={label('ventures.real.productSales')} className="flex flex-col gap-4">
      <h2 className="text-base font-semibold">{label('ventures.real.productSales')}</h2>
      {months.map((month) => (
        <div key={month.month}>
          {renderTable(monthLabel(month.month), month.productSales, month.otherIncome)}
        </div>
      ))}
      {renderTable(label('ventures.real.total'), productSales, otherIncome)}
    </section>
  )
}
