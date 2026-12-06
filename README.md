# LootDrop

LootDrop watches PC game prices and tells you when to buy.

- **Steam:** add a game by pasting its store link or searching by name, then set rules. LootDrop checks prices on a schedule and alerts you when the game goes on sale, drops below your target price, releases, or becomes free to keep. Every watched game gets a price history chart.
- **Epic Games Store:** a weekly alert when new free games go live, plus a look at what's coming next.
- **Notifications:** Discord (webhook) and email.

> Status: early development. Nothing is deployed yet.

## Planned stack

| Area | Choice |
|---|---|
| Backend | Java 25, Spring Boot 4, PostgreSQL 18 with Flyway, Amazon SQS |
| Frontend | React 19, TypeScript, Vite, Tailwind CSS 4, React Router, TanStack Query, Recharts |
| Infrastructure | Terraform on AWS (`ap-south-1`) |
| CI/CD | GitHub Actions with OIDC to AWS |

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
| `backend/` | `./mvnw verify` | compile, run all tests, package the jar |
| `frontend/` | `npm run lint` | lint with oxlint |
| `frontend/` | `npm run typecheck` | TypeScript type check |
| `frontend/` | `npm test` | unit tests with Vitest |
| `frontend/` | `npm run build` | production build into `dist/` |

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
