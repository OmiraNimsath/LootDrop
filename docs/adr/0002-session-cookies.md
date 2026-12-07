# 0002. Server-side sessions in a cookie, not JWTs

Status: Accepted (December 2026)

## Context

Users sign in with an email address and a password. After that, the browser must prove who it is
on every API call. The two common ways are:

- **A session cookie:** the server stores the session, and the browser holds only a random ID in
  a cookie.
- **A JWT:** the server signs a token with the user's identity, and the browser sends it back
  (usually in an `Authorization` header). The server stores nothing.

LootDrop's web app and API share one origin: CloudFront serves the web app at `/` and forwards
`/api/*` to the API (locally, the Vite dev server does the same). So cookies need no special
cross-site setup, and no CORS is needed.

## Decision

Use **Spring Security sessions, stored in PostgreSQL by Spring Session JDBC**, with an
`HttpOnly`, `Secure`, `SameSite=Lax` cookie.

- Signing in creates the session and gives it a new ID, so an ID planted before sign-in is
  useless (session fixation).
- Every POST, PATCH and DELETE must carry a **CSRF token**. Spring puts it in a cookie that
  JavaScript can read (`XSRF-TOKEN`), and the web app copies it into the `X-XSRF-TOKEN` header,
  which another site can't do.
- Too many failed sign-ins for one email address, or from one IP address, are refused with 429
  for a while (`LoginAttemptLimiter`).

## Consequences

- JavaScript never sees the session ID, so a cross-site scripting bug can't steal it. A JWT kept
  in `localStorage` can be stolen that way.
- Signing out, changing a password and deleting an account take effect at once, because the
  server deletes the session. A JWT stays valid until it expires, unless you add a deny list,
  which is a session store again.
- Any API task can serve any request, because sessions live in the database, not in one task's
  memory. Load balancer stickiness isn't needed.
- Each authenticated request reads the session from PostgreSQL. At LootDrop's scale that is
  nothing; at a much larger scale the store could move to Redis without changing the app's code.
- CSRF protection has to stay on, and the web app must send the header. The frontend's API
  client does this in one place.
- A separate mobile app or third-party client would want tokens instead. That isn't planned;
  if it happens, a token endpoint can be added next to the sessions.
