import { Link } from 'react-router'
import type { Alert, AlertType, Delivery } from '../api/types.ts'
import { formatDateTime, timeAgo } from '../lib/format.ts'
import { Chip } from './ui.tsx'

const TYPE_LABEL: Record<AlertType, string> = {
  DISCOUNT_STARTED: 'Sale',
  TARGET_REACHED: 'Target price',
  FREE_TO_KEEP: 'Free to keep',
  RELEASED: 'Released',
  EPIC_FREE_GAME: 'Epic free game',
}

const TYPE_DOT: Record<AlertType, string> = {
  DISCOUNT_STARTED: 'bg-deal',
  TARGET_REACHED: 'bg-deal',
  FREE_TO_KEEP: 'bg-success',
  RELEASED: 'bg-accent',
  EPIC_FREE_GAME: 'bg-success',
}

const CHANNEL: Record<Delivery['channel'], string> = { EMAIL: 'Email', DISCORD: 'Discord' }

function DeliveryChip({ delivery }: { delivery: Delivery }) {
  const channel = CHANNEL[delivery.channel]
  if (delivery.status === 'SENT') return <Chip tone="success">{channel} sent</Chip>
  if (delivery.status === 'FAILED') return <Chip tone="danger">{channel} failed</Chip>
  return <Chip>{delivery.attempts > 0 ? `${channel} retrying` : `${channel} sending`}</Chip>
}

/** A timeline of alerts, newest first, with what happened on each channel. */
export function AlertList({ alerts, now, showGame = true }: { alerts: Alert[]; now: number; showGame?: boolean }) {
  return (
    <ol className="relative space-y-3 border-l border-line pl-5">
      {alerts.map((alert) => {
        const problems = alert.deliveries.filter((delivery) => delivery.problem !== null)
        return (
          <li key={alert.id} className="relative">
            <span aria-hidden="true" className={`absolute top-2 -left-[25px] size-2.5 rounded-full ring-4 ring-bg ${TYPE_DOT[alert.type]}`} />
            <div className="rounded-card border border-line bg-surface p-4">
              <div className="flex flex-wrap items-start justify-between gap-x-4 gap-y-1">
                <h3 className="font-medium">
                  {showGame && alert.gameId !== null ? (
                    <Link to={`/games/${alert.gameId}`} className="rounded hover:underline">
                      {alert.title}
                    </Link>
                  ) : showGame && alert.storeUrl ? (
                    <a href={alert.storeUrl} target="_blank" rel="noreferrer" className="rounded hover:underline">
                      {alert.title}
                    </a>
                  ) : (
                    alert.title
                  )}
                </h3>
                <time dateTime={alert.createdAt} title={formatDateTime(alert.createdAt)} className="num text-xs text-muted">
                  {timeAgo(alert.createdAt, now)}
                </time>
              </div>
              {alert.details.length > 0 && (
                <dl className="mt-2 flex flex-wrap gap-x-4 gap-y-1 text-sm">
                  {alert.details.map((detail) => (
                    <div key={detail.label} className="flex gap-1.5">
                      <dt className="text-muted">{detail.label}</dt>
                      <dd className="num">{detail.value}</dd>
                    </div>
                  ))}
                </dl>
              )}
              <div className="mt-3 flex flex-wrap items-center gap-1.5">
                <Chip tone="accent">{TYPE_LABEL[alert.type]}</Chip>
                {alert.deliveries.map((delivery) => (
                  <DeliveryChip key={delivery.channel} delivery={delivery} />
                ))}
              </div>
              {problems.map((delivery) => (
                <p key={delivery.channel} className="mt-2 text-sm text-danger">
                  {delivery.problem}
                </p>
              ))}
            </div>
          </li>
        )
      })}
    </ol>
  )
}
