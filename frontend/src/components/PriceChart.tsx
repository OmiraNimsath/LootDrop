// The price history step chart (brief 9.1): final price solid in the accent colour, original price
// dashed. A step chart, because a price stays the same until the next change. This file pulls in
// Recharts, so the game page loads it lazily and other pages don't pay for it.
import { useEffect, useState } from 'react'
import { CartesianGrid, Line, LineChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import type { PriceHistory } from '../api/types.ts'
import { chartRows } from '../lib/chartRows.ts'
import { formatDate, formatMoney, fractionDigits } from '../lib/format.ts'

/** Recharts draws SVG with colour values, so read the theme's colours and update them when it changes. */
function useThemeColors() {
  const read = () => {
    const style = getComputedStyle(document.documentElement)
    const value = (name: string) => style.getPropertyValue(name).trim()
    return { accent: value('--accent'), faint: value('--faint'), line: value('--line'), muted: value('--muted'), surface: value('--surface') }
  }
  const [colors, setColors] = useState(read)
  useEffect(() => {
    const observer = new MutationObserver(() => setColors(read()))
    observer.observe(document.documentElement, { attributes: true, attributeFilter: ['class'] })
    return () => observer.disconnect()
  }, [])
  return colors
}

function prefersReducedMotion(): boolean {
  return window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ?? false
}

export default function PriceChart({ history, currency, until }: { history: PriceHistory; currency: string; until: number }) {
  const colors = useThemeColors()
  const rows = chartRows(history, currency, until)
  const scale = 10 ** fractionDigits(currency)
  const money = (value: number) => formatMoney(currency, Math.round(value * scale))
  const animate = !prefersReducedMotion()

  return (
    // Hidden from screen readers, which get the same prices as a table next to the chart. So the
    // chart mustn't take keyboard focus either (Recharts makes it focusable by default): a
    // focusable element inside aria-hidden would be announced as nothing.
    <div className="h-64 w-full sm:h-72" aria-hidden="true">
      <ResponsiveContainer width="100%" height="100%">
        <LineChart data={rows} margin={{ top: 8, right: 8, bottom: 0, left: 0 }} accessibilityLayer={false}>
          <CartesianGrid stroke={colors.line} vertical={false} />
          <XAxis
            dataKey="time"
            type="number"
            scale="time"
            domain={['dataMin', 'dataMax']}
            tickFormatter={(time: number) => new Date(time).toLocaleDateString('en-GB', { day: 'numeric', month: 'short' })}
            stroke={colors.muted}
            tick={{ fill: colors.muted, fontSize: 12 }}
            tickLine={false}
            axisLine={{ stroke: colors.line }}
            minTickGap={32}
          />
          <YAxis
            domain={[0, 'auto']}
            tickFormatter={money}
            tick={{ fill: colors.muted, fontSize: 12, fontFamily: 'Geist Mono Variable, monospace' }}
            tickLine={false}
            axisLine={false}
            width={72}
          />
          <Tooltip
            cursor={{ stroke: colors.faint, strokeDasharray: '3 3' }}
            contentStyle={{ background: colors.surface, border: `1px solid ${colors.line}`, borderRadius: 10, fontSize: 13 }}
            labelFormatter={(time) => formatDate(new Date(Number(time)).toISOString())}
            formatter={(value, name) => [value === null || value === undefined ? 'Not for sale' : money(Number(value)), name === 'final' ? 'Price' : 'Before discount']}
          />
          <Line type="stepAfter" dataKey="original" stroke={colors.faint} strokeWidth={1.5} strokeDasharray="5 4" dot={false} isAnimationActive={animate} connectNulls={false} />
          <Line type="stepAfter" dataKey="final" stroke={colors.accent} strokeWidth={2.25} dot={false} activeDot={{ r: 4 }} isAnimationActive={animate} connectNulls={false} />
        </LineChart>
      </ResponsiveContainer>
    </div>
  )
}
