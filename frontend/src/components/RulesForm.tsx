import { useId } from 'react'
import { formatMoney } from '../lib/format.ts'
import type { RulesDraft } from '../lib/rules.ts'

type Props = {
  draft: RulesDraft
  onChange: (draft: RulesDraft) => void
  /** The game's currency in the person's region; null if it has no price. */
  currency: string | null
  currentPriceMinor: number | null
  comingSoon: boolean
  disabled?: boolean
}

function Check({ label, hint, checked, onChange, disabled }: { label: string; hint?: string; checked: boolean; onChange: (value: boolean) => void; disabled?: boolean }) {
  const id = useId()
  return (
    <div className="flex items-start gap-3">
      <input id={id} type="checkbox" checked={checked} disabled={disabled} onChange={(event) => onChange(event.target.checked)} className="mt-0.5 size-4 accent-[var(--accent)]" />
      <label htmlFor={id} className="text-sm">
        <span className="font-medium">{label}</span>
        {hint && <span className="block text-muted">{hint}</span>}
      </label>
    </div>
  )
}

/** The rule choices: a discount rule, a target price, on release and free to keep. */
export function RulesForm({ draft, onChange, currency, currentPriceMinor, comingSoon, disabled = false }: Props) {
  const name = useId()
  const percentId = useId()
  const targetId = useId()
  const set = (change: Partial<RulesDraft>) => onChange({ ...draft, ...change })

  return (
    <fieldset className="space-y-4" disabled={disabled}>
      <legend className="sr-only">Alert rules</legend>
      <div>
        <p className="mb-2 text-sm font-medium">Alert me when it goes on sale</p>
        <div className="space-y-2" role="radiogroup" aria-label="Discount rule">
          {(
            [
              ['any', 'Any discount'],
              ['min', 'At least'],
              ['none', 'Not for discounts'],
            ] as const
          ).map(([value, label]) => (
            <div key={value} className="flex items-center gap-3">
              <input
                id={`${name}-${value}`}
                type="radio"
                name={name}
                checked={draft.discount === value}
                onChange={() => set({ discount: value })}
                className="size-4 accent-[var(--accent)]"
              />
              <label htmlFor={`${name}-${value}`} className="text-sm">
                {label}
              </label>
              {value === 'min' && (
                <span className="flex items-center gap-1.5">
                  <label htmlFor={percentId} className="sr-only">
                    Minimum discount in percent
                  </label>
                  <input
                    id={percentId}
                    type="number"
                    min={1}
                    max={100}
                    inputMode="numeric"
                    value={draft.minPercent}
                    onChange={(event) => set({ minPercent: event.target.value, discount: 'min' })}
                    className="num h-8 w-16 rounded-button border border-line-strong bg-surface px-2 text-sm"
                  />
                  <span className="text-sm text-muted">% off</span>
                </span>
              )}
            </div>
          ))}
        </div>
      </div>

      <div className="space-y-2">
        <Check
          label="When the price drops to or below"
          hint={
            currency === null
              ? 'Not available: this game has no price in your region yet.'
              : currentPriceMinor !== null
                ? `It is ${formatMoney(currency, currentPriceMinor)} now.`
                : undefined
          }
          checked={draft.target}
          disabled={currency === null}
          onChange={(target) => set({ target })}
        />
        {draft.target && currency !== null && (
          <div className="ml-7 flex items-center gap-2">
            <label htmlFor={targetId} className="sr-only">
              Target price in {currency}
            </label>
            <span className="text-sm text-muted">{currency}</span>
            <input
              id={targetId}
              inputMode="decimal"
              placeholder="9.99"
              value={draft.targetText}
              onChange={(event) => set({ targetText: event.target.value })}
              className="num h-9 w-28 rounded-button border border-line-strong bg-surface px-3 text-sm"
            />
          </div>
        )}
      </div>

      {comingSoon && <Check label="When it's released" checked={draft.onRelease} onChange={(onRelease) => set({ onRelease })} />}
      <Check label="When it's free to keep" hint="Steam sometimes gives a paid game away for a few days." checked={draft.freeToKeep} onChange={(freeToKeep) => set({ freeToKeep })} />
    </fieldset>
  )
}
