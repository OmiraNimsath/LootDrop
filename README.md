# LootDrop

LootDrop watches PC game prices and tells you when to buy.

- **Steam:** add a game by pasting its store link or searching by name, then set rules. LootDrop checks prices on a schedule and alerts you when the game goes on sale, drops below your target price, releases, or becomes free to keep. Every watched game gets a price history chart.
- **Epic Games Store:** a weekly alert when new free games go live, plus a look at what's coming next.
- **Notifications:** Discord (webhook) and email.

> Status: early development. Nothing is deployed yet.

## Planned stack

| Area | Choice |
|---|---|
| Backend | Java 21, Spring Boot 3, PostgreSQL, Amazon SQS |
| Frontend | React, TypeScript, Vite, Tailwind CSS |
| Infrastructure | Terraform on AWS (`ap-south-1`) |
| CI/CD | GitHub Actions with OIDC to AWS |

## Run locally

You need **JDK 25+** and **Node.js 26+**. Maven comes with the project (`mvnw`).

```bash
# 1. Backend: http://localhost:8080/api
cd backend
./mvnw spring-boot:run

# 2. Frontend: http://localhost:5173 (in a second terminal)
cd frontend
npm install
npm run dev
```

The Vite dev server forwards `/api` requests to the backend. If the backend runs on another port, set `API_PROXY_TARGET`, for example `API_PROXY_TARGET=http://localhost:18080 npm run dev`.

Useful checks:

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
