import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useId, useState, type SubmitEvent, type ReactNode } from 'react'
import { useNavigate } from 'react-router'
import { ApiError } from '../api/client.ts'
import { deleteAccount, sendTestNotification, updateSettings } from '../api/endpoints.ts'
import type { Profile, SettingsChange, TestNotificationResult } from '../api/types.ts'
import { Dialog } from '../components/Dialog.tsx'
import { ErrorState } from '../components/States.tsx'
import { useToast } from '../components/toast.ts'
import { Button, Card, Chip, FormError, PageHeader, Skeleton, TextField, Toggle } from '../components/ui.tsx'
import { COUNTRIES } from '../lib/countries.ts'
import { errorMessage, fieldErrors } from '../lib/errors.ts'
import { ME_KEY, useMe } from '../lib/session.ts'

/** The same rule the backend checks: only Discord's own webhook address. */
const WEBHOOK = /^https:\/\/discord\.com\/api\/webhooks\/\d{1,20}\/[A-Za-z0-9_-]{1,100}$/

function Section({ title, description, children }: { title: string; description?: ReactNode; children: ReactNode }) {
  return (
    <Card className="p-4 sm:p-6">
      <h2 className="font-semibold">{title}</h2>
      {description && <p className="mt-1 text-sm text-muted">{description}</p>}
      <div className="mt-5 space-y-5">{children}</div>
    </Card>
  )
}

/** Saves a change and puts the new profile in the cache, so every page sees it at once. */
function useSaveSettings() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (change: SettingsChange) => updateSettings(change),
    onSuccess: (profile) => client.setQueryData(ME_KEY, profile),
  })
}

function ProfileSection({ profile }: { profile: Profile }) {
  const [name, setName] = useState(profile.displayName)
  const [country, setCountry] = useState(profile.countryCode)
  const save = useSaveSettings()
  const toast = useToast()
  const countryId = useId()
  const changed = name.trim() !== profile.displayName || country !== profile.countryCode
  const errors = fieldErrors(save.error)

  const submit = (event: SubmitEvent) => {
    event.preventDefault()
    const change: SettingsChange = {}
    if (name.trim() !== profile.displayName) change.displayName = name.trim()
    if (country !== profile.countryCode) change.countryCode = country
    save.mutate(change, { onSuccess: () => toast('Profile saved.') })
  }

  return (
    <Section title="Profile and region" description={`Signed in as ${profile.email}.`}>
      <form onSubmit={submit} className="space-y-4">
        <TextField label="Name" maxLength={50} value={name} error={errors.displayName} onChange={(event) => setName(event.target.value)} />
        <div>
          <label htmlFor={countryId} className="mb-1.5 block text-sm font-medium">
            Region
          </label>
          <select
            id={countryId}
            value={country}
            onChange={(event) => setCountry(event.target.value)}
            aria-describedby={`${countryId}-hint`}
            className="h-10 w-full rounded-button border border-line-strong bg-surface px-3 text-sm"
          >
            {COUNTRIES.map((item) => (
              <option key={item.code} value={item.code}>
                {item.name}
              </option>
            ))}
          </select>
          <p id={`${countryId}-hint`} className="mt-1.5 text-xs text-muted">
            Steam prices differ by country. Games you add from now on use this region; games already on your watchlist keep theirs.
          </p>
        </div>
        {save.error && Object.keys(errors).length === 0 && <FormError message={errorMessage(save.error)} />}
        <Button type="submit" busy={save.isPending} disabled={!changed || name.trim() === ''}>
          Save profile
        </Button>
      </form>
    </Section>
  )
}

function DiscordWebhook({ profile }: { profile: Profile }) {
  const [editing, setEditing] = useState(!profile.discordWebhookConfigured)
  const [url, setUrl] = useState('')
  const [error, setError] = useState<string>()
  const save = useSaveSettings()
  const toast = useToast()

  const submit = (event: SubmitEvent) => {
    event.preventDefault()
    if (!WEBHOOK.test(url.trim())) {
      setError('Paste the webhook URL from Discord: it starts with https://discord.com/api/webhooks/.')
      return
    }
    setError(undefined)
    save.mutate(
      { discordWebhookUrl: url.trim() },
      {
        onSuccess: () => {
          setUrl('')
          setEditing(false)
          toast('Discord webhook saved. Send a test alert to check it.')
        },
        onError: (failure) => setError(fieldErrors(failure).discordWebhookUrl ?? errorMessage(failure)),
      },
    )
  }

  const remove = () =>
    save.mutate(
      { discordWebhookUrl: '' },
      {
        onSuccess: () => {
          setEditing(true)
          toast('Discord webhook removed.', 'info')
        },
        onError: (failure) => toast(errorMessage(failure), 'error'),
      },
    )

  if (!editing) {
    return (
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <p className="text-sm font-medium">Discord</p>
          <p className="mt-0.5 text-sm text-muted">
            <Chip tone="success">Webhook saved</Chip> It's stored encrypted and never shown again.
          </p>
        </div>
        <div className="flex gap-2">
          <Button variant="secondary" size="sm" onClick={() => setEditing(true)}>
            Replace
          </Button>
          <Button variant="ghost" size="sm" busy={save.isPending} onClick={remove}>
            Remove
          </Button>
        </div>
      </div>
    )
  }

  return (
    <form onSubmit={submit} className="space-y-3">
      <TextField
        label="Discord webhook URL"
        type="url"
        autoComplete="off"
        placeholder="https://discord.com/api/webhooks/…"
        value={url}
        error={error}
        hint="In Discord: Server settings → Integrations → Webhooks → New webhook → Copy webhook URL."
        onChange={(event) => setUrl(event.target.value)}
      />
      <div className="flex gap-2">
        <Button type="submit" size="sm" busy={save.isPending} disabled={url.trim() === ''}>
          Save webhook
        </Button>
        {profile.discordWebhookConfigured && (
          <Button variant="ghost" size="sm" onClick={() => setEditing(false)}>
            Cancel
          </Button>
        )}
      </div>
    </form>
  )
}

function TestAlert() {
  const [result, setResult] = useState<TestNotificationResult>()
  const test = useMutation({ mutationFn: sendTestNotification, onSuccess: setResult })
  const error = test.error
  const message =
    error instanceof ApiError && error.code === 'TOO_MANY_TEST_ALERTS' && error.retryAfterSeconds
      ? `You can send another test in ${error.retryAfterSeconds} seconds.`
      : error
        ? errorMessage(error)
        : undefined

  return (
    <div className="border-t border-line pt-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <p className="text-sm font-medium">Test your alerts</p>
          <p className="mt-0.5 text-sm text-muted">Sends a sample alert to every channel that's on, right now.</p>
        </div>
        <Button variant="secondary" busy={test.isPending} onClick={() => test.mutate()}>
          Send test alert
        </Button>
      </div>
      <div aria-live="polite" className="mt-3 space-y-2">
        <FormError message={message} />
        {result?.results.map((item) => (
          <p key={item.channel} className={`text-sm ${item.sent ? 'text-success' : 'text-danger'}`}>
            {item.channel === 'EMAIL' ? 'Email' : 'Discord'}: {item.sent ? 'sent. Check that it arrived.' : item.problem}
          </p>
        ))}
      </div>
    </div>
  )
}

function AlertsSection({ profile }: { profile: Profile }) {
  const save = useSaveSettings()
  const toast = useToast()
  const set = (change: SettingsChange, message: string) =>
    save.mutate(change, { onSuccess: () => toast(message, 'info'), onError: (error) => toast(errorMessage(error), 'error') })

  return (
    <Section title="Alert channels" description="Where LootDrop sends alerts. Turn on at least one, or alerts are only listed on the Alerts page.">
      <Toggle
        label="Email"
        description={`To ${profile.email}.`}
        checked={profile.emailAlerts}
        disabled={save.isPending}
        onChange={(emailAlerts) => set({ emailAlerts }, emailAlerts ? 'Email alerts on.' : 'Email alerts off.')}
      />
      <div className="border-t border-line pt-5">
        <DiscordWebhook profile={profile} />
      </div>
      <div className="border-t border-line pt-5">
        <Toggle
          label="Epic free games"
          description="An alert whenever Epic starts giving a new game away, on the channels above."
          checked={profile.epicAlerts}
          disabled={save.isPending}
          onChange={(epicAlerts) => set({ epicAlerts }, epicAlerts ? 'Epic alerts on.' : 'Epic alerts off.')}
        />
      </div>
      <TestAlert />
    </Section>
  )
}

function DeleteAccount() {
  const [open, setOpen] = useState(false)
  const [password, setPassword] = useState('')
  const client = useQueryClient()
  const navigate = useNavigate()
  const toast = useToast()
  const remove = useMutation({
    mutationFn: () => deleteAccount(password),
    onSuccess: () => {
      client.clear()
      client.setQueryData(ME_KEY, null)
      toast('Your account and everything in it was deleted.', 'info')
      navigate('/', { replace: true })
    },
  })
  const wrongPassword = remove.error instanceof ApiError && remove.error.code === 'WRONG_PASSWORD'

  return (
    <Section title="Delete account" description="Deletes your watchlist, alerts and settings for good, and signs you out everywhere.">
      <div>
        <Button variant="danger" onClick={() => setOpen(true)}>
          Delete my account
        </Button>
      </div>
      <Dialog open={open} onClose={() => setOpen(false)} title="Delete your account?" description="This can't be undone. Enter your password to confirm.">
        <form
          onSubmit={(event) => {
            event.preventDefault()
            remove.mutate()
          }}
          className="space-y-4"
        >
          <TextField
            label="Password"
            type="password"
            autoComplete="current-password"
            value={password}
            error={wrongPassword ? 'That password is incorrect.' : undefined}
            onChange={(event) => setPassword(event.target.value)}
          />
          {remove.error && !wrongPassword && <FormError message={errorMessage(remove.error)} />}
          <div className="flex justify-end gap-2">
            <Button variant="secondary" onClick={() => setOpen(false)}>
              Cancel
            </Button>
            <Button type="submit" variant="danger" busy={remove.isPending} disabled={password === ''}>
              Delete account
            </Button>
          </div>
        </form>
      </Dialog>
    </Section>
  )
}

export function SettingsPage() {
  const me = useMe()
  return (
    <div className="mx-auto max-w-2xl animate-rise">
      <PageHeader eyebrow="Settings" title="Your account" />
      {me.isPending ? (
        <Skeleton className="h-96 w-full rounded-card" />
      ) : me.isError || !me.data ? (
        <ErrorState error={me.error} onRetry={() => me.refetch()} />
      ) : (
        <div className="space-y-6">
          <ProfileSection profile={me.data} />
          <AlertsSection profile={me.data} />
          <DeleteAccount />
        </div>
      )}
    </div>
  )
}
