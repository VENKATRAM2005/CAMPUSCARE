# CampusCare

CampusCare is a role-based campus complaint management application. It gives students a consistent way to submit and track complaints, while mentors, Heads of Department, and administrators review and resolve cases through an auditable escalation workflow.

> **Project status:** portfolio-ready development project. A public live deployment and screenshots have not yet been published.

## Problem and solution

Campus complaints are often sent through disconnected channels, which makes ownership, progress, and follow-up difficult to track. CampusCare centralizes submission, department routing, status updates, escalation history, and student feedback. Optional Gemini analysis suggests a category, priority, short summary, and sentiment; staff retain control of final decisions.

## Features

- Login by institutional login ID, JWT authentication, BCrypt password storage, and mandatory first-login password change.
- Student complaint submission, tracking, withdrawal while pending, and feedback after resolution.
- Role and department scoped complaint visibility for Student, Mentor, HOD, and Admin.
- Manual Mentor → HOD → Admin escalation with reason and persisted history.
- Staff classification correction with server-side routing and ragging priority enforcement.
- Role-scoped complaint dashboard with status totals and category/priority distributions.
- Optional backend Gemini analysis. AI failure does not block manual complaint submission. Sentiment is informational and staff-only.

## Technology

| Area | Technology |
| --- | --- |
| Frontend | React 19, TypeScript, Vite, Tailwind CSS |
| Backend | Java 21, Spring Boot 3, Spring Security, Spring Data JPA |
| Database | PostgreSQL |
| Authentication | JWT, BCrypt |
| AI | Server-side Gemini REST integration (optional) |
| Tests | JUnit, Spring Boot Test, MockMvc, H2 isolated test database |
| Deployment packaging | Docker images for frontend and backend |

## Architecture

```text
Browser (React/Vite) -- authenticated JSON requests --> Spring Boot REST API
                                                           |          |
                                                           |          +--> Gemini API (optional)
                                                           +------------> PostgreSQL
```

The frontend stores the JWT and sends it through the shared authenticated API client. Spring Security validates the token, applies first-login enforcement, and authorizes each request. The backend applies role, department, ownership, and escalation visibility rules before reading or changing complaint data. Gemini credentials remain on the backend.

## Complaint workflow

1. A student submits a complaint with a manually selected category and priority. They may request AI suggestions before submission.
2. Server-side routing selects the initial department and handler level. Ragging complaints are always HIGH priority.
3. The current authorized handler updates status or corrects classification. A Mentor may escalate to HOD; HOD may escalate to Admin. Each escalation records its reason and handler.
4. Admin resolves Admin-level complaints. The student owner can then submit feedback once.

## Data model

- `users`: login ID, identity/profile fields, role, department, enabled state, first-login state, and BCrypt password hash.
- `complaint`: student ownership, submitted content, final classification/routing, status, remarks, feedback, AI suggestions, sentiment, and status history.
- `complaint_escalation_history`: complaint reference, old/new level, staff login ID, reason, and timestamp.
- `complaint_ai_suggestions`: separately stored student analysis results and content fingerprint for secure reuse.

Hibernate schema update is enabled for additive entity changes. Back up the database before deployment upgrades and review schema changes in the target environment. Application tests use an isolated in-memory H2 database; they do not connect to or mutate local PostgreSQL data.

## API overview

All routes below require a bearer JWT unless marked public.

| Method | Route | Purpose |
| --- | --- | --- |
| POST | `/api/auth/login` (public) | Login by ID and password |
| PUT | `/api/auth/change-password` | Change password, including first login |
| POST | `/api/complaints` | Student complaint submission |
| GET | `/api/complaints` / `/{id}` | Read complaints within caller visibility |
| GET | `/api/complaints/statistics` | Role-scoped status and classification counts; staff sentiment counts only |
| PATCH | `/api/complaints/{id}/status` | Authorized status update |
| PATCH | `/api/complaints/{id}/classification` | Authorized category/priority correction |
| POST | `/api/complaints/{id}/escalate` | Advance one escalation level with a reason |
| GET | `/api/complaints/{id}/escalation-history` | Read authorized escalation history |
| PUT | `/api/complaints/{id}/feedback` | Owner feedback on a resolved complaint |
| POST | `/api/ai/analyze` | Optional authenticated student analysis |

Validation and authorization are enforced by the backend; the UI is not a security boundary.

## Local setup

Requirements: JDK 21 or 22, Maven 3.9+, Node.js 22+, npm, and PostgreSQL.

1. Create a PostgreSQL database named `campuscare` and a database user with access to it.
2. Copy `backend/.env.example` to a private environment file or export its variables in your shell. Spring Boot does not automatically load `.env` files.
3. If the users table is empty, provide the four `BOOTSTRAP_ADMIN_*` values. The first Admin password must be at least 12 characters and contain a letter, digit, and symbol. The account is BCrypt-hashed and must change its password at first login. These values are only consumed during first-account provisioning; existing user records are not reseeded.
4. Keep `APP_DEMO_DATA_ENABLED=false` for normal and production use. Setting it to true requires `DEMO_SEED_PASSWORD` and seeds synthetic local demo accounts only when the users table is empty. All demo accounts require a password change at first login.
5. From the repository root, install and start the frontend:

   ```powershell
   npm ci
   npm run dev
   ```

6. In a second terminal, export backend variables and start Spring Boot:

   ```powershell
   cd backend
   $env:DB_URL = 'jdbc:postgresql://localhost:5432/campuscare'
   $env:DB_USERNAME = 'postgres'
   $env:DB_PASSWORD = '<local database password>'
   $env:JWT_SECRET = '<random secret of at least 32 characters>'
   mvn spring-boot:run
   ```

For local demo-only seeding, set `APP_DEMO_DATA_ENABLED=true` and supply `DEMO_SEED_PASSWORD` through a private environment value before startup. Never enable it against a production database.

## Environment variables

| Variable | Required | Purpose |
| --- | --- | --- |
| `DB_URL` | Yes | JDBC PostgreSQL URL; local default is `jdbc:postgresql://localhost:5432/campuscare` |
| `DB_USERNAME` | Yes | PostgreSQL username |
| `DB_PASSWORD` | Yes | PostgreSQL password |
| `JWT_SECRET` | Yes | Signing secret, at least 32 characters; use a cryptographically random value |
| `PORT` / `SERVER_PORT` | No | Backend listener port; hosting `PORT` takes precedence, default 8080 |
| `CORS_ALLOWED_ORIGINS` | Production | Comma-separated exact frontend origins; do not use `*` with credentials |
| `GEMINI_API_KEY` | No | Backend-only Gemini credential; without it AI analysis is unavailable and manual submission remains available |
| `GEMINI_MODEL` | No | Gemini model, default `gemini-2.5-flash` |
| `GEMINI_TIMEOUT` | No | Request timeout, default `PT12S` |
| `AI_ANALYSIS_RATE_LIMIT_REQUESTS` | No | Per-process request limit, default 10 |
| `AI_ANALYSIS_RATE_LIMIT_WINDOW` | No | Rate-limit window, default `PT1M` |
| `APP_DEMO_DATA_ENABLED` | No | Explicit local demo seed opt-in; default false |
| `BOOTSTRAP_ADMIN_LOGIN_ID` | First empty DB only | Initial Admin login ID |
| `BOOTSTRAP_ADMIN_NAME` | First empty DB only | Initial Admin display name |
| `BOOTSTRAP_ADMIN_EMAIL` | First empty DB only | Initial Admin email |
| `BOOTSTRAP_ADMIN_PASSWORD` | First empty DB only | Strong initial password; never commit or log it |
| `VITE_API_BASE_URL` | Production frontend build | Public backend origin, for example `https://api.example.invalid` |
| `JPA_SHOW_SQL` | No | SQL logging toggle; defaults false |

Frontend variables prefixed with `VITE_` are public build-time values. Never place database, JWT, bootstrap, or Gemini secrets in frontend variables.

## Deployment packaging

The root `Dockerfile` builds a static frontend image; pass `VITE_API_BASE_URL` as a build argument. `backend/Dockerfile` builds and runs the Java 21 service. Deploy the images to any compatible container host and attach an external PostgreSQL service. The application has no in-repository compose file to avoid accidentally starting an unmanaged database beside existing local data.

The container files make the application portable to free-tier services where available, but free plans, sleep behavior, database persistence, and limits vary by provider and can change. Verify current provider terms and persistent database support before selecting a host. No deployment has been performed.

## Testing

Run from the repository root unless noted:

```powershell
cd backend
mvn clean verify
cd ..
npx tsc --noEmit
npm run build
npm run lint
git diff --check
```

Integration tests use H2 and cover authentication/first login, role and department access, complaint transitions, escalation, duplicate feedback, AI parsing/fallback, sentiment privacy, dashboard isolation, and the Student → Mentor → HOD → Admin → resolution → feedback flow. Gemini integration tests mock provider responses. Live Gemini requires `GEMINI_API_KEY` and is not claimed by the test results.

## Screenshots and demo

Add reviewed screenshots containing synthetic accounts and complaints only:

- Student portal: _screenshot to be added_
- Staff workflow and escalation: _screenshot to be added_
- Role-based dashboard: _screenshot to be added_

**Live demo:** _not deployed yet_. Do not publish real student information, credentials, complaint records, database dumps, or JWTs in screenshots or demo data.

## Known limitations and future scope

- Live Gemini behavior depends on an externally supplied key, provider availability, and provider limits.
- AI rate limiting is in-memory and per backend process; it is not a distributed quota for multi-instance deployments.
- No email notifications, automated escalation, advanced analytics, export tools, or production observability are included.
- Browser-level end-to-end tests and a public deployment are not currently configured.
- Future work may add managed migrations, distributed rate limiting, monitoring, and reviewed presentation assets after deployment needs are confirmed.

## License

See [LICENSE](LICENSE).
