import { useState } from 'react'
import { useIntl } from 'react-intl'
import type { SupplyKind, SupplyUnit } from '@/shared/api/ventures'
import { registerMessages } from '@/shared/i18n'
import { FeiraHint } from './FeiraHint'
import { venturesMessages } from './messages.pt-BR'
import { toMeasure, type FeiraMapping, type TypedMeasureUnit } from './supplyUnits'
import { MAX_SUPPLIES, type DraftProduct, type DraftSupply } from './useVentureSimulation'

registerMessages(venturesMessages)

const MAX_NAME_LENGTH = 40
const KINDS: readonly SupplyKind[] = ['INGREDIENT', 'PACKAGING', 'OTHER']
const TYPED_UNITS: readonly TypedMeasureUnit[] = ['g', 'kg', 'ml', 'l', 'un']

const focus = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'
const clearOfPanel = { scrollMarginBottom: '50vh' } as const
const field = `min-h-12 w-full rounded-field border border-primary bg-surface px-3 ${focus}`
const button = `min-h-12 rounded-field px-4 font-medium disabled:opacity-50 ${focus}`
const outline = `${button} border border-primary text-primary`

const defaultTyped = (unit: SupplyUnit): TypedMeasureUnit =>
  unit === 'G' ? 'g' : unit === 'ML' ? 'ml' : 'un'

interface SuppliesSectionProps {
  workspaceId: string
  currency: string
  supplies: readonly DraftSupply[]
  products: readonly DraftProduct[]
  errors: Record<string, string>
  idOf: (...parts: string[]) => string
  onAdd: () => void
  onEdit: (key: string, patch: Partial<DraftSupply>) => void
  onRemove: (key: string) => void
}

/**
 * Editable list of project supplies (ingredients, packaging, other costs), with Feira price hints
 * and client-side kg/L -> g/ml conversion (Plan 12.1 §5.1, §5.6, Decision D3).
 */
export function SuppliesSection({
  workspaceId,
  currency,
  supplies,
  products,
  errors,
  idOf,
  onAdd,
  onEdit,
  onRemove,
}: SuppliesSectionProps) {
  const intl = useIntl()
  const [typedUnits, setTypedUnits] = useState<Record<string, TypedMeasureUnit>>({})
  const [typedQuantities, setTypedQuantities] = useState<Record<string, string>>({})
  const [blocked, setBlocked] = useState<Record<string, string>>({})

  function usersOf(supplyKey: string): string[] {
    return products
      .filter(
        (product) =>
          product.costMode === 'RECIPE' &&
          product.recipeLines.some((line) => line.supplyKey === supplyKey),
      )
      .map((product, index) => product.name.trim() || `Produto ${index + 1}`)
  }

  function handleRemove(supplyKey: string) {
    const users = usersOf(supplyKey)
    if (users.length > 0) {
      setBlocked((current) => ({
        ...current,
        [supplyKey]: intl.formatMessage(
          { id: 'ventures.form.supplyInUse' },
          { products: users.join(', ') },
        ),
      }))
      return
    }
    setBlocked((current) => {
      const next = { ...current }
      delete next[supplyKey]
      return next
    })
    onRemove(supplyKey)
  }

  function handleQuantityOrUnit(supply: DraftSupply, rawQty: string, typed: TypedMeasureUnit) {
    setTypedQuantities((current) => ({ ...current, [supply.key]: rawQty }))
    setTypedUnits((current) => ({ ...current, [supply.key]: typed }))
    const converted = toMeasure(rawQty, typed)
    if (converted) {
      onEdit(supply.key, { unit: converted.unit, packageQuantity: converted.quantity })
    } else {
      const fallbackUnit: SupplyUnit =
        typed === 'g' || typed === 'kg' ? 'G' : typed === 'ml' || typed === 'l' ? 'ML' : 'UN'
      onEdit(supply.key, { unit: fallbackUnit, packageQuantity: rawQty })
    }
  }

  function handleFeiraUse(supply: DraftSupply, mapped: FeiraMapping) {
    const patch: Partial<DraftSupply> = { packagePrice: mapped.packagePrice }
    if (mapped.unit !== undefined) {
      patch.unit = mapped.unit
      setTypedUnits((current) => ({ ...current, [supply.key]: defaultTyped(mapped.unit!) }))
    }
    if (mapped.packageQuantity !== undefined) {
      patch.packageQuantity = mapped.packageQuantity
      setTypedQuantities((current) => ({ ...current, [supply.key]: mapped.packageQuantity! }))
    }
    onEdit(supply.key, patch)
  }

  return (
    <section className="flex flex-col gap-3" aria-labelledby={idOf('supplies', 'title')}>
      <h2 id={idOf('supplies', 'title')} className="text-lg font-semibold">
        {intl.formatMessage({ id: 'ventures.form.supplies' })}
      </h2>
      {supplies.map((supply, index) => {
        const legend = intl.formatMessage({ id: 'ventures.form.supply' }, { n: index + 1 })
        const nameId = idOf('supplies', supply.key, 'name')
        const kindId = idOf('supplies', supply.key, 'kind')
        const qtyId = idOf('supplies', supply.key, 'quantity')
        const unitId = idOf('supplies', supply.key, 'unit')
        const priceId = idOf('supplies', supply.key, 'price')
        const typedUnit = typedUnits[supply.key] ?? defaultTyped(supply.unit)
        const displayQty = typedQuantities[supply.key] ?? supply.packageQuantity
        const converted =
          typedUnit === 'kg' || typedUnit === 'l' ? toMeasure(displayQty, typedUnit) : undefined
        const blockMessage = blocked[supply.key]

        return (
          <fieldset
            key={supply.key}
            className="flex flex-col gap-3 rounded-card border border-text-muted/30 p-4"
          >
            <legend className="px-1 font-medium">{legend}</legend>
            <div className="flex flex-col gap-1">
              <label htmlFor={nameId} className="font-medium">
                {intl.formatMessage({ id: 'ventures.form.itemName' })}
              </label>
              <input
                id={nameId}
                value={supply.name}
                maxLength={MAX_NAME_LENGTH}
                autoComplete="off"
                aria-invalid={errors[nameId] !== undefined}
                aria-describedby={errors[nameId] ? `${nameId}-error` : undefined}
                onChange={(event) => onEdit(supply.key, { name: event.target.value })}
                className={field}
                style={clearOfPanel}
              />
              {errors[nameId] && (
                <p id={`${nameId}-error`} className="text-sm">
                  {errors[nameId]}
                </p>
              )}
              <FeiraHint
                workspaceId={workspaceId}
                currency={currency}
                name={supply.name}
                onUse={(mapped) => handleFeiraUse(supply, mapped)}
              />
            </div>

            <div className="flex flex-col gap-1">
              <label htmlFor={kindId} className="font-medium">
                {intl.formatMessage({ id: 'ventures.form.supplyKind' })}
              </label>
              <select
                id={kindId}
                value={supply.kind}
                onChange={(event) => onEdit(supply.key, { kind: event.target.value as SupplyKind })}
                className={field}
                style={clearOfPanel}
              >
                {KINDS.map((kind) => (
                  <option key={kind} value={kind}>
                    {intl.formatMessage({ id: `ventures.supplyKind.${kind}` })}
                  </option>
                ))}
              </select>
            </div>

            <div className="grid gap-3 sm:grid-cols-[minmax(0,1fr)_6.5rem_minmax(0,1fr)]">
              <div className="flex flex-col gap-1">
                <label htmlFor={qtyId} className="font-medium">
                  {intl.formatMessage({ id: 'ventures.form.supplyPackage' })}
                </label>
                <input
                  id={qtyId}
                  value={displayQty}
                  autoComplete="off"
                  inputMode="decimal"
                  aria-invalid={errors[qtyId] !== undefined}
                  aria-describedby={errors[qtyId] ? `${qtyId}-error` : undefined}
                  onChange={(event) => handleQuantityOrUnit(supply, event.target.value, typedUnit)}
                  className={field}
                  style={clearOfPanel}
                />
                {errors[qtyId] && (
                  <p id={`${qtyId}-error`} className="text-sm">
                    {errors[qtyId]}
                  </p>
                )}
              </div>

              <div className="flex flex-col gap-1">
                <label htmlFor={unitId} className="font-medium">
                  {intl.formatMessage({ id: 'ventures.form.supplyUnit' })}
                </label>
                <select
                  id={unitId}
                  value={typedUnit}
                  onChange={(event) =>
                    handleQuantityOrUnit(supply, displayQty, event.target.value as TypedMeasureUnit)
                  }
                  className={field}
                  style={clearOfPanel}
                >
                  {TYPED_UNITS.map((unit) => (
                    <option key={unit} value={unit}>
                      {intl.formatMessage({ id: `ventures.supplyUnit.${unit}` })}
                    </option>
                  ))}
                </select>
              </div>

              <div className="flex flex-col gap-1">
                <label htmlFor={priceId} className="font-medium">
                  {intl.formatMessage({ id: 'ventures.form.supplyPrice' })}
                </label>
                <input
                  id={priceId}
                  value={supply.packagePrice}
                  autoComplete="off"
                  inputMode="decimal"
                  aria-invalid={errors[priceId] !== undefined}
                  aria-describedby={errors[priceId] ? `${priceId}-error` : undefined}
                  onChange={(event) => onEdit(supply.key, { packagePrice: event.target.value })}
                  className={field}
                  style={clearOfPanel}
                />
                {errors[priceId] && (
                  <p id={`${priceId}-error`} className="text-sm">
                    {errors[priceId]}
                  </p>
                )}
              </div>
            </div>

            {converted && (
              <p className="text-sm text-text-muted">
                {intl.formatMessage(
                  { id: 'ventures.form.supplyConverted' },
                  {
                    quantity: converted.quantity,
                    unit: intl.formatMessage({
                      id: `ventures.supplyUnit.${defaultTyped(converted.unit)}`,
                    }),
                  },
                )}
              </p>
            )}

            {blockMessage && (
              <p role="alert" className="text-sm">
                {blockMessage}
              </p>
            )}

            <button
              type="button"
              aria-label={intl.formatMessage({ id: 'ventures.form.remove' }, { what: legend })}
              onClick={() => handleRemove(supply.key)}
              className={`${outline} self-start`}
              style={clearOfPanel}
            >
              {intl.formatMessage({ id: 'ventures.form.remove' }, { what: '' }).trim()}
            </button>
          </fieldset>
        )
      })}
      <button
        type="button"
        id={idOf('supplies', 'add')}
        disabled={supplies.length >= MAX_SUPPLIES}
        onClick={onAdd}
        className={`${outline} self-start`}
        style={clearOfPanel}
      >
        {intl.formatMessage({ id: 'ventures.form.addSupply' })}
      </button>
    </section>
  )
}
