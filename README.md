# LootDrop

[![CI](https://github.com/lootdrop-org/LootDrop/actions/workflows/ci.yml/badge.svg?branch=develop)](https://github.com/lootdrop-org/LootDrop/actions/workflows/ci.yml?query=branch%3Adevelop)
[![CodeQL](https://github.com/lootdrop-org/LootDrop/actions/workflows/codeql.yml/badge.svg?branch=develop)](https://github.com/lootdrop-org/LootDrop/actions/workflows/codeql.yml?query=branch%3Adevelop)
[![Infrastructure](https://github.com/lootdrop-org/LootDrop/actions/workflows/infra.yml/badge.svg?branch=main)](https://github.com/lootdrop-org/LootDrop/actions/workflows/infra.yml?query=branch%3Amain)
[![Deploy](https://github.com/lootdrop-org/LootDrop/actions/workflows/deploy.yml/badge.svg?branch=main)](https://github.com/lootdrop-org/LootDrop/actions/workflows/deploy.yml?query=branch%3Amain)

LootDrop watches PC game prices and tells you when to buy.

- **Steam:** add a game by pasting its store link or searching by name, then set rules. LootDrop checks prices on a schedule and alerts you when the game goes on sale, drops below your target price, releases, or becomes free to keep. Every watched game gets a price history chart.
- **Epic Games Store:** a weekly alert when new free games go live, plus a look at what's coming next.
- **Notifications:** Discord (webhook) and email.

> Status: feature complete and tested. The AWS infrastructure and the release pipeline are written and checked in CI, and are waiting for their first apply ([infra/README.md](infra/README.md)).

| Watchlist | A game's price history and alert rules |
|---|---|
| ![The watchlist: game cards with the current price, discount and last check](docs/screenshots/watchlist.png) | ![A game page: current price, a step chart of its price history, and the alert rules](docs/screenshots/game.png) |
| **Epic free games (dark theme)** | **Signed out** |
| ![This week's free Epic game with a countdown, in the dark theme](docs/screenshots/free-games-dark.png) | ![The landing page: paste a Steam link to check its price](docs/screenshots/landing.png) |

Also: [the watchlist in the dark theme](docs/screenshots/watchlist-dark.png) and [on a phone](docs/screenshots/watchlist-mobile.png). Taken from a local run with live Steam and Epic data on 7 December 2026, so each price history starts that day.

## How it works

```mermaid
flowchart LR
  browser([Browser]) -- HTTPS --> cdn[CloudFront]
  cdn -- "everything else" --> site[("S3: the web app")]
  cdn -- "/api/*" --> lb[Load balancer]
  lb --> api["API (ECS Fargate)"]
  api --> db[("PostgreSQL (RDS)")]

  subgraph worker["Worker (ECS Fargate, same image)"]
    scheduler[Scheduler] --> checks[["SQS: price-checks"]]
    checks --> checker[Price checker]
    relay[Outbox relay] --> outq[["SQS: notifications"]]
    outq --> notifier[Notifier]
    epic[Epic job]
  end

  checker -- "batched price requests" --> steam[Steam store API]
  checker -- "new price + alerts, one transaction" --> db
  db -- "new alerts" --> relay
  epic --> epicfeed[Epic free games feed]
  notifier --> discord[Discord webhooks]
  notifier --> ses[Amazon SES email]
```

- **One image, two roles.** The backend is one Spring Boot app. ECS runs it twice per environment: as the **API** (the `api` profile) behind the load balancer, and as the **worker** (the `worker` profile), which does the background work. Locally, Docker Compose does the same.
- **One origin.** CloudFront serves the web app and forwards `/api/*` to the API, so the browser sees one site: session cookies just work and no CORS is needed ([ADR 0002](docs/adr/0002-session-cookies.md)).
- **Price checks.** Every minute the scheduler queues the games that are due (each is checked every 6 hours, per country). Workers take batches off the queue, ask Steam for up to 50 prices in one request, and store a price only when it changed ([ADR 0003](docs/adr/0003-change-only-price-snapshots.md)).
- **Alerts.** A change that matches someone's rule is saved as an alert in the same database transaction as the price, and a relay moves saved alerts to a second queue to be sent by email and Discord. An alert can't be lost or sent for a change that wasn't saved, and a duplicate message doesn't send twice ([ADR 0004](docs/adr/0004-sqs-and-transactional-outbox.md)).
- **Failures are contained.** Calls to Steam go through a rate limiter, retries and a circuit breaker (Resilience4j), so LootDrop stays polite and stops asking while Steam is down. A failed check is tried again later, waiting longer each time. A message that fails 5 times moves to a dead-letter queue and raises an alarm.

The choices behind the AWS layout, and what each one costs, are in [docs/adr](docs/adr/README.md).

## Stack

| Area | Choice |
|---|---|
| Backend | Java 25, Spring Boot 4.2, Spring Security with Spring Session JDBC, Spring Data JPA, PostgreSQL 18 with Flyway, AWS SDK v2 (SQS, SES), Resilience4j, ShedLock, Micrometer, springdoc-openapi |
| Frontend | React 19, TypeScript, Vite, Tailwind CSS 4, React Router, TanStack Query, Recharts |
| Tests | JUnit 5, Mockito, AssertJ, Testcontainers (PostgreSQL), ElasticMQ, WireMock with recorded Steam and Epic responses, JaCoCo; Vitest and React Testing Library |
| Infrastructure | Terraform on AWS (`ap-south-1`): ECS Fargate on ARM64 (Graviton), RDS PostgreSQL, SQS, SES, CloudFront and S3, CloudWatch |
| CI/CD | GitHub Actions with OIDC to AWS, CodeQL, Dependabot, Trivy |

## Project layout

```
backend/    Spring Boot API and worker (one app, two profiles), with its Dockerfile
frontend/   React web app
infra/      Terraform: bootstrap, shared, staging, production (see infra/README.md)
docs/       Architecture decision records and the runbook
local/      Configuration for the local queue emulator
.github/    Workflows, composite actions, their scripts, Dependabot
```

## Run locally

You need **Docker** and **Node.js 26+**.

```bash
# 1. Once: create your local settings (git-ignored)
cp .env.example .env

# 2. Start the API, the worker, PostgreSQL, the queue emulator and the email catcher
#    (the API creates its tables on startup)
docker compose up --build -d

# 3. Start the frontend dev server, then open the URL it prints
cd frontend
npm install
npm run dev
```

| Service | Address |
|---|---|
| Frontend (Vite) | http://localhost:5173 (Vite picks the next free port if 5173 is taken) |
| API | http://localhost:8080/api, for example `/api/actuator/health` and `/api/epic/free-games` |
| PostgreSQL | `localhost:5432`, database, user and password `lootdrop` |
| Queues (ElasticMQ) | http://localhost:19325 shows each queue and its message count |
| Alert emails (Mailpit) | http://localhost:18025 shows every email the app sent; none leave your computer |

The Vite dev server forwards `/api` requests to the API, so the browser sees one origin, as it will in production.

The **worker** is the same image as the API, started with the `worker` profile. Every minute it finds games whose price check is due and queues them; it then reads the queue, asks Steam for the prices in batches, and records them. Locally the queues run in [ElasticMQ](https://github.com/softwaremill/elasticmq), an open-source SQS emulator with the same API, so the code is the same as on AWS.

When a price check finds a change that matches someone's alert rule (a sale starts, the target price is reached, the game is released or free to keep), the worker writes the alert to the `notification` table in the same transaction as the new price: a **transactional outbox**, so an alert can't be lost between the two. Every few seconds it moves new alerts to the notifications queue, and sends each one by email and to the user's Discord webhook. Each rule alerts once when its condition starts to hold, and again only after the condition stopped holding (the sale ended), so a long sale doesn't send an alert at every check. Locally, emails go to [Mailpit](https://mailpit.axllent.org/) instead of Amazon SES.

Every 3 hours the worker also reads Epic's public free games feed. The free games page shows what is free now and what comes next, and each newly free game is announced once to users who turned Epic alerts on. Epic has no public price API for other games, so LootDrop tracks prices on Steam only.

**Port already in use?** Change `API_PORT`, `POSTGRES_PORT`, `ELASTICMQ_PORT` or `MAILPIT_UI_PORT` in `.env`. Docker Compose and Vite both read that file, so nothing else needs to change.

Stop everything with `docker compose down`. Add `--volumes` to also delete the database.

### Backend without Docker

With **JDK 25+** installed you can run the API directly. Maven comes with the project (`mvnw`). The API still needs PostgreSQL, so start only that container:

```bash
docker compose up -d postgres
cd backend
export LOOTDROP_ENCRYPTION_KEY=<the value from .env>
./mvnw spring-boot:run
```

The API won't start without `LOOTDROP_ENCRYPTION_KEY`, the key it uses to encrypt Discord webhook URLs before storing them. The value in `.env.example` is for local development only. It connects to `localhost:5432` by default. If you changed `POSTGRES_PORT` in `.env`, export it in your shell too.

### Database changes

The schema is created by [Flyway](https://documentation.red-gate.com/flyway) migrations in `backend/src/main/resources/db/migration/`, applied in version order when the API starts. To change the schema, add a new `V<next number>__<description>.sql` file. Never edit a migration that has already been merged: Flyway records a checksum of each applied file and refuses to start if one changes. Hibernate checks on startup that the Java entities match the tables, and stops with an error if they don't.

### Checks

These are the same commands CI runs. Backend tests start a throwaway PostgreSQL with [Testcontainers](https://testcontainers.com/), so **Docker must be running**.

| Where | Command | What it does |
|---|---|---|
| `backend/` | `./mvnw verify` | compile, run all tests, check that the domain and service code is at least 80% covered (JaCoCo), package the jar |
| `frontend/` | `npm run lint` | lint with oxlint |
| `frontend/` | `npm run typecheck` | TypeScript type check |
| `frontend/` | `npm test` | unit tests with Vitest |
| `frontend/` | `npm run build` | production build into `dist/` |

### Accessibility

Controls are labelled and show a visible focus ring, animations stop when the device asks for reduced motion, and the price chart is also available as a table. Checked on 7 December 2026: Lighthouse accessibility scores 100 on every page, and [axe-core](https://github.com/dequelabs/axe-core) finds no WCAG 2.1 A or AA violations on any page in the light or the dark theme.

### API documentation

The API describes itself with OpenAPI. With the API running, open http://localhost:8080/api/swagger-ui.html (use your `API_PORT`) to read every endpoint and try it out. Sign in through the web app first to call the endpoints that need an account.

## Deploy

LootDrop runs on AWS in `ap-south-1` (Mumbai), with a **staging** and a **production** environment. All of it is Terraform in [`infra/`](infra/), and GitHub Actions applies and deploys it. Nobody runs Terraform against the environments from their own computer.

- **First-time setup** (once, about an hour): apply `infra/bootstrap` from your computer, add its outputs as repository variables, create the `staging` and `production` GitHub environments, and release to `main`. Step by step in [infra/README.md](infra/README.md#first-time-setup).
- **A release** is a merge into `main` (Git Flow, below). The **Infrastructure** workflow applies any Terraform changes, and the **Deploy** workflow builds the image once, deploys and smoke-tests staging, then waits for a reviewer before deploying the same image to production.
- **A rollback** is the Deploy workflow run by hand with the commit SHA of an earlier release.
- **Operations** (alarms, rollbacks, scaling staging to zero, tearing down) are in the [runbook](docs/runbook.md).

## CI/CD

Every workflow is in [`.github/workflows`](.github/workflows). Actions are pinned to commit SHAs, and every job gets only the permissions it needs.

| Workflow | Runs on | What it does |
|---|---|---|
| **CI** | pull requests, pushes to `develop` and `main` | Runs only what changed (path filters). Backend: `mvnw verify` with Testcontainers and the coverage gate. Frontend: lint, type check, tests, build. Terraform: format, validate, tflint. Builds the backend image on ARM64 and fails on critical vulnerabilities (Trivy). Test and coverage reports are uploaded, with a summary on the run. |
| **CodeQL** | pull requests, `develop`, `main`, weekly | Security analysis of the Java, TypeScript and workflow code. |
| **Dependency review** | pull requests | Fails a pull request that adds a dependency with a known high or critical vulnerability. |
| **Infrastructure** | pull requests touching `infra/`, releases | Posts each stack's `terraform plan` on the pull request. On a release, applies `shared`, then `staging`, then `production` after approval. |
| **Deploy** | releases, or by hand | Builds and scans the image once, tagged with the commit SHA. Deploys staging: database migrations as a one-off ECS task, then the API and worker, then the web app to S3 and CloudFront, then a smoke test. Then production, after approval. |
| **Drift check** | nightly | Plans every stack against `main`, and opens an issue if AWS no longer matches the code. |
| **Dependabot** | weekly | Update pull requests for Maven, npm, Docker, GitHub Actions and Terraform. |

Some of the GitHub Actions features they show: reusable workflows ([`_deploy-env.yml`](.github/workflows/_deploy-env.yml), [`_terraform-checks.yml`](.github/workflows/_terraform-checks.yml)), composite actions ([`smoke-test`](.github/actions/smoke-test), [`terraform`](.github/actions/terraform)), sign-in to AWS with OpenID Connect and no stored keys, environments with required reviewers, matrices, concurrency groups, caching, artifacts, job summaries, and scheduled and manual triggers.

## Costs

Roughly what LootDrop costs on AWS per month in `ap-south-1`, with both environments running and demo-level traffic (estimates from AWS's public prices, December 2026):

| What | US$ a month | Why |
|---|---|---|
| Load balancer | ~19 | One, shared by both environments ([ADR 0006](docs/adr/0006-cloudfront-to-load-balancer.md)). |
| Public IPv4 addresses | ~22 | AWS charges for each one: two for the load balancer, one per running task ([ADR 0001](docs/adr/0001-no-nat-gateway.md)). |
| ECS Fargate (ARM64) | ~18 | Four small tasks: API and worker in each environment. Staging and the production worker use Fargate Spot, which costs about 70% less. |
| RDS PostgreSQL | ~15 | One `db.t4g.micro`, single-AZ, shared by both environments ([ADR 0005](docs/adr/0005-one-database-instance.md)). |
| CloudWatch metrics and alarms | ~7 | The app's own metrics (checks, failures, alerts, Steam latency) and the alarms on them. |
| Secrets Manager, ECR, logs | ~3 | |
| CloudFront, S3, SQS, SES | ~0–1 | Within AWS's always-free allowances at this traffic. |
| **Total** | **~70–85** | About US$15 less with staging scaled to zero. |

That is more than the brief's target of US$30 a month. The load balancer, the public IPv4 addresses and the database cost about US$55 before anything runs, and AWS began charging for public IPv4 addresses in 2024. A NAT gateway would have added about US$40 more ([ADR 0001](docs/adr/0001-no-nat-gateway.md)). To spend less:

- **Scale staging to zero** when it isn't needed: one repository variable ([runbook](docs/runbook.md#save-money)).
- **Tear down between demos.** Everything comes back with one release, from Terraform ([runbook](docs/runbook.md#tear-everything-down)).
- **Use the credits** AWS gives new accounts, which cover the first months.
- **Merge the API and worker into one task** per environment, which saves two public IP addresses and two tasks, at the cost of the separation between the web traffic and the background work.

AWS Budgets emails `OWNER_EMAIL` when the month's bill passes US$10 and US$25. With both environments running, expect those emails in the first week: they're there to catch surprises, so set `limit_usd` and `warning_usd` on `module "budget"` in `infra/live/shared/main.tf` to just above what you expect.

## Branching model

This repository follows **Git Flow**:

| Branch | Purpose |
|---|---|
| `main` | Released, production-ready code. Each release is tagged (`v1.0.0`, …). |
| `develop` | Integration branch for the next release. This is the default branch. |
| `feature/*` | New work, branched from `develop` and merged back into `develop` by pull request. |
| `release/*` | Release preparation, branched from `develop` and merged into `main` and `develop`. |
| `hotfix/*` | Urgent production fixes, branched from `main` and merged into `main` and `develop`. |

Commits follow [Conventional Commits](https://www.conventionalcommits.org/) (`feat:`, `fix:`, `chore:`, `docs:`, …), and each one includes a short body explaining what changed and why.

---

LootDrop is not affiliated with Valve or Epic Games.
