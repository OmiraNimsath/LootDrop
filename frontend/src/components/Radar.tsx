// LootDrop's radar motif: concentric rings with a sweep. Used in the logo, the empty states and
// behind the landing hero. The sweep turns slowly, except for people who asked for less motion.

export function RadarMark({ className = 'size-7' }: { className?: string }) {
  return (
    <svg viewBox="0 0 32 32" className={className} aria-hidden="true" fill="none">
      <circle cx="16" cy="16" r="13" className="stroke-accent" strokeOpacity=".35" strokeWidth="1.6" />
      <circle cx="16" cy="16" r="7" className="stroke-accent" strokeOpacity=".6" strokeWidth="1.6" />
      <path d="M16 16 L16 3 A13 13 0 0 1 27.26 9.5 Z" className="fill-accent" fillOpacity=".3" />
      <path d="M16 16 L27.26 9.5" className="stroke-accent" strokeWidth="2" strokeLinecap="round" />
      <circle cx="22" cy="20" r="2" className="fill-deal" />
    </svg>
  )
}

/** A larger, animated radar for empty states. */
export function RadarIllustration({ className = 'size-28' }: { className?: string }) {
  return (
    <svg viewBox="0 0 120 120" className={className} aria-hidden="true" fill="none">
      <circle cx="60" cy="60" r="56" className="stroke-line-strong" strokeWidth="1.5" />
      <circle cx="60" cy="60" r="38" className="stroke-line-strong" strokeWidth="1.5" />
      <circle cx="60" cy="60" r="20" className="stroke-line-strong" strokeWidth="1.5" />
      <path d="M60 4 V116 M4 60 H116" className="stroke-line" strokeWidth="1" />
      <g className="origin-center animate-sweep" style={{ transformBox: 'view-box' }}>
        <path d="M60 60 L60 4 A56 56 0 0 1 108.5 32 Z" className="fill-accent" fillOpacity=".18" />
        <path d="M60 60 L108.5 32" className="stroke-accent" strokeWidth="2" strokeLinecap="round" />
      </g>
      <circle cx="82" cy="44" r="4" className="fill-deal" />
      <circle cx="40" cy="80" r="3" className="fill-accent" fillOpacity=".7" />
    </svg>
  )
}
