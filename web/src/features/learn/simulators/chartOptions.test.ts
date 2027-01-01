import { describe, expect, it } from 'vitest'
import {
  buildCashVsInstallmentsOption,
  buildCompoundOption,
  buildDebtVsSaveOption,
  buildReservePlannerOption,
  LEARN_CHART_PALETTE,
} from './chartOptions'

describe('simulators/chartOptions', () => {
  it('buildsPureOptionsWithAccessiblePalette', () => {
    expect(LEARN_CHART_PALETTE).toEqual(['#009689', '#3080ff', '#f54900'])

    const compound = buildCompoundOption(
      [
        {
          year: 1,
          grossBalance: '1100.00',
          totalContributed: '1000.00',
          realBalance: '1050.00',
        },
        {
          year: 2,
          grossBalance: '1210.00',
          totalContributed: '1000.00',
          realBalance: null,
        },
      ],
      '#12303a',
      false,
    )
    expect(compound.animation).toBe(false)
    const compoundSeries = compound.series as { itemStyle?: { color?: string }; name: string }[]
    expect(compoundSeries.map((s) => s.itemStyle?.color)).toEqual([
      '#009689',
      '#3080ff',
      '#f54900',
    ])

    const cash = buildCashVsInstallmentsOption(
      '1140.00',
      '1125.50',
      ['À vista', 'Parcelado (VP)'],
      '#ffffff',
      true,
    )
    expect(cash.animation).toBe(true)
    const cashData = (cash.series as { data: { itemStyle: { color: string } }[] }[])[0]!.data
    expect(cashData.map((d) => d.itemStyle.color)).toEqual(['#009689', '#3080ff'])

    const debt = buildDebtVsSaveOption(
      [
        { month: 0, payoffFirstNet: '-5000.00', payBaseAndSaveNet: '-5000.00' },
        { month: 12, payoffFirstNet: '-1200.00', payBaseAndSaveNet: '-1500.00' },
      ],
      '#12303a',
      false,
    )
    expect(debt.animation).toBe(false)
    const debtSeries = debt.series as { itemStyle?: { color?: string } }[]
    expect(debtSeries.map((s) => s.itemStyle?.color)).toEqual(['#009689', '#f54900'])

    const reserve = buildReservePlannerOption(
      [
        { month: 0, balanceWithoutReturn: '10000.00', balanceWithRealReturn: '10000.00' },
        { month: 6, balanceWithoutReturn: '13000.00', balanceWithRealReturn: '13200.00' },
      ],
      '18000.00',
      '#ffffff',
      false,
    )
    expect(reserve.animation).toBe(false)
    const reserveSeries = reserve.series as { itemStyle?: { color?: string } }[]
    expect(reserveSeries.map((s) => s.itemStyle?.color)).toEqual(['#009689', '#3080ff', '#f54900'])
  })
})
