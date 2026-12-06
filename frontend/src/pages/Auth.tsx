import { useState, type SubmitEvent, type ReactNode } from 'react'
import { Link, Navigate, useNavigate, useSearchParams } from 'react-router'
import { ApiError } from '../api/client.ts'
import { RadarMark } from '../components/Radar.tsx'
import { useToast } from '../components/toast.ts'
import { Button, Card, FormError, TextField } from '../components/ui.tsx'
import { errorMessage, fieldErrors } from '../lib/errors.ts'
import { safeNext, useMe, useRegister, useSignIn } from '../lib/session.ts'

function AuthCard({ title, subtitle, children }: { title: string; subtitle: ReactNode; children: ReactNode }) {
  return (
    <div className="mx-auto max-w-sm animate-rise py-4 sm:py-10">
      <div className="mb-6 text-center">
        <RadarMark className="mx-auto size-10" />
        <h1 className="mt-4 text-2xl font-semibold tracking-tight">{title}</h1>
        <p className="mt-1.5 text-sm text-muted">{subtitle}</p>
      </div>
      <Card className="p-5 sm:p-6">{children}</Card>
    </div>
  )
}

/** Someone already signed in has no business on these pages: send them on. */
function useAlreadySignedIn(next: string): ReactNode | null {
  const me = useMe()
  return me.data ? <Navigate to={next} replace /> : null
}

export function SignInPage() {
  const [params] = useSearchParams()
  const next = safeNext(params.get('next'))
  const navigate = useNavigate()
  const signIn = useSignIn()
  const toast = useToast()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const redirect = useAlreadySignedIn(next)
  if (redirect && !signIn.isPending && !signIn.isSuccess) return redirect

  const submit = (event: SubmitEvent) => {
    event.preventDefault()
    signIn.mutate(
      { email: email.trim(), password },
      {
        onSuccess: () => {
          toast('Welcome back.', 'info')
          navigate(next, { replace: true })
        },
      },
    )
  }

  const error = signIn.error
  const message =
    error instanceof ApiError && error.code === 'TOO_MANY_ATTEMPTS' && error.retryAfterSeconds
      ? `${error.message} Try again in ${Math.ceil(error.retryAfterSeconds / 60)} min.`
      : error
        ? errorMessage(error)
        : undefined

  return (
    <AuthCard
      title="Sign in"
      subtitle={
        <>
          New here?{' '}
          <Link to={`/register${params.get('next') ? `?next=${encodeURIComponent(next)}` : ''}`} className="rounded font-medium text-accent hover:underline">
            Create an account
          </Link>
        </>
      }
    >
      <form onSubmit={submit} className="space-y-4" noValidate>
        <FormError message={message} />
        <TextField label="Email" type="email" autoComplete="email" required value={email} onChange={(event) => setEmail(event.target.value)} />
        <TextField label="Password" type="password" autoComplete="current-password" required value={password} onChange={(event) => setPassword(event.target.value)} />
        <Button type="submit" className="w-full" busy={signIn.isPending} disabled={email.trim() === '' || password === ''}>
          Sign in
        </Button>
      </form>
    </AuthCard>
  )
}

/** The same limits the backend checks, so most mistakes show before sending. */
function validate(displayName: string, email: string, password: string): Record<string, string> {
  const errors: Record<string, string> = {}
  if (displayName.trim() === '') errors.displayName = 'Enter a name to show in LootDrop.'
  else if (displayName.trim().length > 50) errors.displayName = 'Use 50 characters or fewer.'
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) errors.email = 'Enter an email address, like you@example.com.'
  if (password.length < 10) errors.password = 'Use at least 10 characters.'
  else if (new TextEncoder().encode(password).length > 72) errors.password = 'This password is too long; use up to 72 bytes.'
  return errors
}

export function RegisterPage() {
  const [params] = useSearchParams()
  const next = safeNext(params.get('next'))
  const navigate = useNavigate()
  const register = useRegister()
  const toast = useToast()
  const [displayName, setDisplayName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [errors, setErrors] = useState<Record<string, string>>({})
  const redirect = useAlreadySignedIn(next)
  if (redirect && !register.isPending && !register.isSuccess) return redirect

  const submit = (event: SubmitEvent) => {
    event.preventDefault()
    const found = validate(displayName, email, password)
    setErrors(found)
    if (Object.keys(found).length > 0) return
    register.mutate(
      { email: email.trim(), password, displayName: displayName.trim() },
      {
        onSuccess: () => {
          toast('Your account is ready. Add your first game.')
          navigate(next, { replace: true })
        },
        onError: (error) => {
          if (error instanceof ApiError && error.code === 'EMAIL_TAKEN') {
            setErrors({ email: error.message })
          } else {
            setErrors(fieldErrors(error))
          }
        },
      },
    )
  }

  const serverFields = fieldErrors(register.error)
  const formMessage =
    register.error && !(register.error instanceof ApiError && register.error.code === 'EMAIL_TAKEN') && Object.keys(serverFields).length === 0
      ? errorMessage(register.error)
      : undefined

  return (
    <AuthCard
      title="Create your account"
      subtitle={
        <>
          Already have one?{' '}
          <Link to={`/signin${params.get('next') ? `?next=${encodeURIComponent(next)}` : ''}`} className="rounded font-medium text-accent hover:underline">
            Sign in
          </Link>
        </>
      }
    >
      <form onSubmit={submit} className="space-y-4" noValidate>
        <FormError message={formMessage} />
        <TextField label="Name" autoComplete="nickname" maxLength={50} value={displayName} error={errors.displayName} onChange={(event) => setDisplayName(event.target.value)} />
        <TextField label="Email" type="email" autoComplete="email" value={email} error={errors.email} onChange={(event) => setEmail(event.target.value)} />
        <TextField
          label="Password"
          type="password"
          autoComplete="new-password"
          value={password}
          error={errors.password ?? errors.passwordShortEnoughToHash}
          hint="At least 10 characters. A few random words work well."
          onChange={(event) => setPassword(event.target.value)}
        />
        <Button type="submit" className="w-full" busy={register.isPending}>
          Create account
        </Button>
        <p className="text-xs text-muted">LootDrop only emails you the alerts you ask for. You can delete your account at any time in settings.</p>
      </form>
    </AuthCard>
  )
}
