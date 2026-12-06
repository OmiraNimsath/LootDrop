import type { WatchRules, WatchRulesInput } from '../api/types.ts'
import { minorToInput, parseMoney } from './format.ts'

// When to alert, as the person edits it: text fields stay text until saved, so typing "12." works.
export type RulesDraft = {
  discount: 'none' | 'any' | 'min'
  minPercent: string
  target: boolean
  targetText: string
  onRelease: boolean
  freeToKeep: boolean
}

export function newRulesDraft(comingSoon: boolean): RulesDraft {
  return { discount: 'any', minPercent: '50', target: false, targetText: '', onRelease: comingSoon, freeToKeep: true }
}

export function draftFromRules(rules: WatchRules): RulesDraft {
  return {
    discount: rules.minDiscountPercent !== null ? 'min' : rules.anyDiscount ? 'any' : 'none',
    minPercent: String(rules.minDiscountPercent ?? 50),
    target: rules.targetPriceMinor !== null,
    targetText: rules.targetPriceMinor !== null && rules.targetCurrency ? minorToInput(rules.targetCurrency, rules.targetPriceMinor) : '',
    onRelease: rules.onRelease,
    freeToKeep: rules.freeToKeep,
  }
}

/** The rules to send, or the reason they can't be sent yet, in words for the person. */
export function rulesFromDraft(draft: RulesDraft, currency: string | null): { rules: WatchRulesInput } | { error: string } {
  const rules: WatchRulesInput = {
    anyDiscount: draft.discount === 'any',
    minDiscountPercent: null,
    targetPriceMinor: null,
    onRelease: draft.onRelease,
    freeToKeep: draft.freeToKeep,
  }
  if (draft.discount === 'min') {
    const percent = Number(draft.minPercent)
    if (!Number.isInteger(percent) || percent < 1 || percent > 100) {
      return { error: 'Enter a discount between 1 and 100%.' }
    }
    rules.minDiscountPercent = percent
  }
  if (draft.target) {
    if (currency === null) {
      return { error: 'This game has no price yet, so a target price can’t be set.' }
    }
    const minor = parseMoney(draft.targetText, currency)
    if (minor === null) {
      return { error: `Enter a target price in ${currency}, like 9.99.` }
    }
    rules.targetPriceMinor = minor
  }
  if (draft.discount === 'none' && !draft.target && !draft.onRelease && !draft.freeToKeep) {
    return { error: 'Choose at least one rule, or LootDrop has nothing to alert you about.' }
  }
  return { rules }
}
