import { useIntl } from 'react-intl'
import type { CostMode, ProductFiguresView, RecipePer } from '@/shared/api/ventures'
import { registerMessages } from '@/shared/i18n'
import { formatMoney, parseCents, typedAmount } from '@/shared/money'
import { percentText } from './figuresText'
import { venturesMessages } from './messages.pt-BR'
import {
  MAX_RECIPE_LINES,
  parseAmount,
  type DraftProduct,
  type DraftRecipeLine,
  type DraftSupply,
} from './useVentureSimulation'

registerMessages(venturesMessages)

const focus = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'
const clearOfPanel = { scrollMarginBottom: '50vh' } as const
const field = `min-h-12 w-full rounded-field border border-primary bg-surface px-3 ${focus}`
const button = `min-h-12 rounded-field px-4 font-medium disabled:opacity-50 ${focus}`
const outline = `${button} border border-primary text-primary`

interface RecipeEditorProps {
  currency: string
  product: DraftProduct
  supplies: readonly DraftSupply[]
  figures?: ProductFiguresView | undefined
  targetMarginPercent: string
  cardFeePercent: string
  errors: Record<string, string>
  idOf: (...parts: string[]) => string
  onEdit: (patch: Partial<DraftProduct>) => void
  onAddLine: () => void
  onEditLine: (lineKey: string, patch: Partial<DraftRecipeLine>) => void
  onRemoveLine: (lineKey: string) => void
}

/**
 * Per-product cost mode toggle, recipe cost sheet editor, and suggested price panel
 * (Plan 12.1 §5.2, §5.3, §5.8, Decision D5).
 */
export function RecipeEditor({
  currency,
  product,
  supplies,
  figures,
  targetMarginPercent,
  cardFeePercent,
  errors,
  idOf,
  onEdit,
  onAddLine,
  onEditLine,
  onRemoveLine,
}: RecipeEditorProps) {
  const intl = useIntl()
  const money = (apiAmount: string) => formatMoney(parseCents(apiAmount), currency, intl.locale)
  const modeId = idOf('products', product.key, 'costMode')
  const costId = idOf('products', product.key, 'cost')
  const yieldId = idOf('products', product.key, 'yield')
  const lossId = idOf('products', product.key, 'loss')
  const minutesId = idOf('products', product.key, 'minutes')
  const linesErrorId = idOf('products', product.key, 'lines')
  const priceCents = parseAmount(product.unitPrice)
  const chosenPriceText =
    priceCents !== undefined && priceCents > 0n
      ? formatMoney(priceCents, currency, intl.locale)
      : undefined
  const marginLabel = targetMarginPercent.trim() ? `${targetMarginPercent.trim()}%` : '50%'
  const feeLabel = cardFeePercent.trim() ? `${cardFeePercent.trim()}%` : '0%'

  return (
    <div className="flex flex-col gap-3">
      <div className="flex flex-col gap-1">
        <label htmlFor={modeId} className="font-medium">
          {intl.formatMessage({ id: 'ventures.recipe.mode' })}
        </label>
        <select
          id={modeId}
          value={product.costMode}
          onChange={(event) => onEdit({ costMode: event.target.value as CostMode })}
          className={field}
          style={clearOfPanel}
        >
          <option value="MANUAL">{intl.formatMessage({ id: 'ventures.recipe.modeManual' })}</option>
          <option value="RECIPE">{intl.formatMessage({ id: 'ventures.recipe.modeRecipe' })}</option>
        </select>
      </div>

      {product.costMode === 'MANUAL' ? (
        <div className="flex flex-col gap-1">
          <label htmlFor={costId} className="font-medium">
            {intl.formatMessage({ id: 'ventures.form.productCost' })}
          </label>
          <input
            id={costId}
            value={product.unitVariableCost}
            autoComplete="off"
            inputMode="decimal"
            aria-invalid={errors[costId] !== undefined}
            aria-describedby={errors[costId] ? `${costId}-error` : undefined}
            onChange={(event) => onEdit({ unitVariableCost: event.target.value })}
            className={field}
            style={clearOfPanel}
          />
          {errors[costId] && (
            <p id={`${costId}-error`} className="text-sm">
              {errors[costId]}
            </p>
          )}
        </div>
      ) : (
        <div className="flex flex-col gap-3 rounded-card border border-text-muted/20 p-3">
          <h3 className="font-medium">{intl.formatMessage({ id: 'ventures.recipe.title' })}</h3>
          {supplies.length === 0 && (
            <p className="text-sm text-text-muted">
              {intl.formatMessage({ id: 'ventures.recipe.noSupplies' })}
            </p>
          )}
          {product.recipeLines.map((line, index) => {
            const supplyFieldId = idOf('products', product.key, 'lines', line.key, 'supply')
            const qtyFieldId = idOf('products', product.key, 'lines', line.key, 'quantity')
            const perFieldId = idOf('products', product.key, 'lines', line.key, 'per')
            return (
              <div
                key={line.key}
                className="grid gap-2 border-b border-text-muted/20 pb-3 sm:grid-cols-[minmax(0,1fr)_6rem_8rem_auto] sm:items-end"
              >
                <div className="flex flex-col gap-1">
                  <label htmlFor={supplyFieldId} className="text-sm font-medium">
                    {intl.formatMessage({ id: 'ventures.recipe.supply' })}
                  </label>
                  <select
                    id={supplyFieldId}
                    value={line.supplyKey}
                    aria-invalid={errors[supplyFieldId] !== undefined}
                    onChange={(event) => onEditLine(line.key, { supplyKey: event.target.value })}
                    className={field}
                    style={clearOfPanel}
                  >
                    <option value="">
                      {intl.formatMessage({ id: 'ventures.recipe.selectSupply' })}
                    </option>
                    {supplies.map((supply, sIdx) => (
                      <option key={supply.key} value={supply.key}>
                        {supply.name.trim() ||
                          intl.formatMessage({ id: 'ventures.form.supply' }, { n: sIdx + 1 })}
                      </option>
                    ))}
                  </select>
                </div>

                <div className="flex flex-col gap-1">
                  <label htmlFor={qtyFieldId} className="text-sm font-medium">
                    {intl.formatMessage({ id: 'ventures.recipe.quantity' })}
                  </label>
                  <input
                    id={qtyFieldId}
                    value={line.quantity}
                    autoComplete="off"
                    inputMode="decimal"
                    aria-invalid={errors[qtyFieldId] !== undefined}
                    onChange={(event) => onEditLine(line.key, { quantity: event.target.value })}
                    className={field}
                    style={clearOfPanel}
                  />
                </div>

                <div className="flex flex-col gap-1">
                  <label htmlFor={perFieldId} className="text-sm font-medium">
                    {intl.formatMessage({ id: 'ventures.recipe.per' })}
                  </label>
                  <select
                    id={perFieldId}
                    value={line.per}
                    onChange={(event) =>
                      onEditLine(line.key, { per: event.target.value as RecipePer })
                    }
                    className={field}
                    style={clearOfPanel}
                  >
                    <option value="BATCH">
                      {intl.formatMessage({ id: 'ventures.recipe.perBatch' })}
                    </option>
                    <option value="UNIT">
                      {intl.formatMessage({ id: 'ventures.recipe.perUnit' })}
                    </option>
                  </select>
                </div>

                <button
                  type="button"
                  aria-label={intl.formatMessage(
                    { id: 'ventures.recipe.removeLine' },
                    { n: index + 1 },
                  )}
                  onClick={() => onRemoveLine(line.key)}
                  className={outline}
                  style={clearOfPanel}
                >
                  {intl.formatMessage({ id: 'ventures.form.remove' }, { what: '' }).trim()}
                </button>
                {(errors[supplyFieldId] || errors[qtyFieldId]) && (
                  <p className="text-sm sm:col-span-4">
                    {errors[supplyFieldId] ?? errors[qtyFieldId]}
                  </p>
                )}
              </div>
            )
          })}

          {errors[linesErrorId] && (
            <p id={`${linesErrorId}-error`} className="text-sm">
              {errors[linesErrorId]}
            </p>
          )}

          <button
            type="button"
            disabled={product.recipeLines.length >= MAX_RECIPE_LINES || supplies.length === 0}
            onClick={onAddLine}
            className={`${outline} self-start`}
            style={clearOfPanel}
          >
            {intl.formatMessage({ id: 'ventures.recipe.addLine' })}
          </button>

          <div className="grid gap-3 sm:grid-cols-3">
            <div className="flex flex-col gap-1">
              <label htmlFor={yieldId} className="font-medium">
                {intl.formatMessage({ id: 'ventures.recipe.yield' })}
              </label>
              <input
                id={yieldId}
                value={product.recipeYield}
                autoComplete="off"
                inputMode="numeric"
                aria-invalid={errors[yieldId] !== undefined}
                aria-describedby={errors[yieldId] ? `${yieldId}-error` : undefined}
                onChange={(event) => onEdit({ recipeYield: event.target.value })}
                className={field}
                style={clearOfPanel}
              />
              {errors[yieldId] && (
                <p id={`${yieldId}-error`} className="text-sm">
                  {errors[yieldId]}
                </p>
              )}
            </div>

            <div className="flex flex-col gap-1">
              <label htmlFor={lossId} className="font-medium">
                {intl.formatMessage({ id: 'ventures.recipe.loss' })}
              </label>
              <input
                id={lossId}
                value={product.lossPercent}
                autoComplete="off"
                inputMode="decimal"
                aria-invalid={errors[lossId] !== undefined}
                aria-describedby={errors[lossId] ? `${lossId}-error` : undefined}
                onChange={(event) => onEdit({ lossPercent: event.target.value })}
                className={field}
                style={clearOfPanel}
              />
              {errors[lossId] && (
                <p id={`${lossId}-error`} className="text-sm">
                  {errors[lossId]}
                </p>
              )}
            </div>

            <div className="flex flex-col gap-1">
              <label htmlFor={minutesId} className="font-medium">
                {intl.formatMessage({ id: 'ventures.recipe.minutes' })}
              </label>
              <input
                id={minutesId}
                value={product.labourMinutes}
                autoComplete="off"
                inputMode="numeric"
                aria-invalid={errors[minutesId] !== undefined}
                aria-describedby={errors[minutesId] ? `${minutesId}-error` : undefined}
                onChange={(event) => onEdit({ labourMinutes: event.target.value })}
                className={field}
                style={clearOfPanel}
              />
              {errors[minutesId] && (
                <p id={`${minutesId}-error`} className="text-sm">
                  {errors[minutesId]}
                </p>
              )}
            </div>
          </div>
        </div>
      )}

      {figures && (
        <div className="flex flex-col gap-1 rounded-card bg-surface/60 p-3 text-sm tabular-nums">
          {product.costMode === 'RECIPE' && (
            <>
              <p>
                {intl.formatMessage(
                  { id: 'ventures.recipe.unitCost' },
                  { cost: money(figures.unitCost.amount) },
                )}
              </p>
              <p>
                {intl.formatMessage(
                  { id: 'ventures.recipe.labourPerUnit' },
                  { cost: money(figures.labourPerUnit.amount) },
                )}
              </p>
            </>
          )}
          {figures.suggestedPrice !== null ? (
            <div className="flex flex-wrap items-center gap-2">
              <span>
                {intl.formatMessage(
                  { id: 'ventures.recipe.suggested' },
                  {
                    margin: marginLabel,
                    fee: feeLabel,
                    price: money(figures.suggestedPrice.amount),
                  },
                )}
              </span>
              <button
                type="button"
                onClick={() =>
                  onEdit({ unitPrice: typedAmount(parseCents(figures.suggestedPrice!.amount)) })
                }
                className={`min-h-10 rounded-field border border-primary px-3 font-medium text-primary ${focus}`}
                style={clearOfPanel}
              >
                {intl.formatMessage({ id: 'ventures.recipe.usePrice' })}
              </button>
            </div>
          ) : (
            <p className="text-text-muted">
              {intl.formatMessage({ id: 'ventures.recipe.noSuggestion' })}
            </p>
          )}
          {chosenPriceText && (
            <p className="text-text-muted">
              {intl.formatMessage(
                { id: 'ventures.recipe.yourPrice' },
                { price: chosenPriceText, margin: percentText(figures.priceMarginPercent) },
              )}
            </p>
          )}
        </div>
      )}
    </div>
  )
}
