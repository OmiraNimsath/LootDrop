// Button styles, shared by <Button>, <LinkButton> and the few links and buttons styled like them.

export type Variant = 'primary' | 'secondary' | 'ghost' | 'danger' | 'dangerGhost'
export type Size = 'sm' | 'md' | 'lg' | 'icon'

const VARIANTS: Record<Variant, string> = {
  primary: 'bg-accent text-accent-ink hover:brightness-110 shadow-soft',
  secondary: 'border border-line-strong bg-surface text-fg hover:bg-raised',
  ghost: 'text-muted hover:bg-raised hover:text-fg',
  danger: 'bg-danger text-bg hover:brightness-110',
  dangerGhost: 'text-danger hover:bg-danger/10',
}

const SIZES: Record<Size, string> = {
  sm: 'h-8 px-3 text-sm',
  md: 'h-10 px-4 text-sm',
  lg: 'h-11 px-5 text-sm',
  // A square button holding only an icon; it needs an aria-label.
  icon: 'size-8',
}

// Each size and variant sets its own padding, height and colours, so `extra` must not set them again:
// two Tailwind classes for the same property don't apply in the order written.
export function buttonClass(variant: Variant = 'primary', size: Size = 'md', extra = ''): string {
  return [
    'inline-flex shrink-0 items-center justify-center gap-2 rounded-button font-medium whitespace-nowrap transition',
    'disabled:pointer-events-none disabled:opacity-50',
    VARIANTS[variant],
    SIZES[size],
    extra,
  ].join(' ')
}
