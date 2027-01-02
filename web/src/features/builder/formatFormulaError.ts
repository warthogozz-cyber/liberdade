import type { IntlShape } from 'react-intl'
import type { FormulaError } from './engine/types'

export function formatFormulaError(intl: IntlShape, error: FormulaError): string {
  const key = `builder.error.${error.code}` as const
  return intl.formatMessage({ id: key })
}
