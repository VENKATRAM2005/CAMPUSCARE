# CampusCare

Role-based college grievance resolution platform with hierarchical escalation, Admin user provisioning, JWT/BCrypt security, and optional Google Gemini AI triage.

![Status](https://img.shields.io/badge/Status-V1%20Completed%20%26%20Deployed-16a34a)
![Java](https://img.shields.io/badge/Java-21-007396)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5.3-6db33f)
![React](https://img.shields.io/badge/React-19-61dafb)
![TypeScript](https://img.shields.io/badge/TypeScript-5.8-3178c6)
![Tailwind CSS](https://img.shields.io/badge/Tailwind%20CSS-3.4-06b6d4)
![PostgreSQL](https://img.shields.io/badge/Database-PostgreSQL%20%28Neon%29-4169e1)
![License](https://img.shields.io/badge/License-MIT-slate)

**Live Demo:** [campuscare-fawn-six.vercel.app](https://campuscare-fawn-six.vercel.app) | **Backend API:** [campuscare-backend-v35d.onrender.com](https://campuscare-backend-v35d.onrender.com) | **Repository:** [github.com/VENKATRAM2005/CAMPUSCARE](https://github.com/VENKATRAM2005/CAMPUSCARE)

> **Project status:** V1 Completed and Deployed. First request to the backend after idle periods may take extra time due to Render free-tier cold starts.

---

## Overview

Higher-education institutions often handle student complaints across disconnected emails, spreadsheets, and messaging threads, leaving ownership, progress, and resolution quality difficult to audit. CampusCare provides a centralized, role-scoped platform where students submit and track grievances while Mentors, Heads of Department (HODs), and Administrators review, classify, escalate, and resolve cases with a full audit trail.

### Key Features

- **Institutional Login ID Authentication:** Login by `loginId` (never email), stateless HS256 JWT tokens, BCrypt password hashing, and mandatory first-login password changes enforced server-side.
- **Four-Role Governance:** Dedicated portals and backend authorization for **Student**, **Mentor**, **HOD**, and **Admin** accounts.
- **Automatic Routing & Hierarchical Escalation:** Server-side category routing, enforced `HIGH` priority for ragging complaints, and auditable `MENTOR -> HOD -> ADMIN` escalation with required reasons and retained read-only visibility for prior handlers.
- **Admin User Management:** Admin-only tab to provision Student, Mentor, and HOD accounts via the existing registration API with department/year validation, duplicate conflict handling, client-side secure temporary password generation, and account lookup.
- **Optional Gemini AI Triage:** Backend-only Google Gemini REST integration suggesting category, priority, summary, and staff-only sentiment, with rate limiting and graceful fallback to manual submission when unavailable.
- **Role-Scoped Analytics Dashboard:** Aggregated status totals plus category, priority, and staff-only sentiment distributions scoped to each caller's authorized visibility.
- **Student Resolution Feedback:** Single-submission star rating and optional comment after resolution, protected against duplicate submissions and unauthorized access.

## Application Screenshots

> Captured automatically via headless Chrome CDP (`1440×900` desktop viewport at `2×` pixel density) against an **isolated local in-memory H2 database** using synthetic demo accounts and synthetic complaints. No personal data, credentials, or production records appear. Because no `GEMINI_API_KEY` is configured in the isolated test environment, AI suggestions are intentionally left unpopulated (`SENTIMENT: NOT ANALYSED`).

### Landing Page
![CampusCare Landing Page](docs/screenshots/landing-page.png)

### Student Dashboard
![Student Dashboard](docs/screenshots/student-dashboard.png)

### Grievance Redressal Form
![Grievance Redressal Form](docs/screenshots/grievance-form.png)

### Resolution Feedback Modal
![Resolution Feedback Modal](docs/screenshots/resolution-feedback.png)

### Mentor Dashboard
![Mentor Dashboard](docs/screenshots/mentor-dashboard.png)

### HOD Dashboard
![HOD Dashboard](docs/screenshots/hod-dashboard.png)

### Admin Dashboard
![Admin Dashboard](docs/screenshots/admin-dashboard.png)

### Admin User Management
![Admin User Management](docs/screenshots/admin-user-management.png)

---

---

## System Architecture

```mermaid
flowchart LR
    User["Browser (Student / Mentor / HOD / Admin)"]
    FE["Frontend: React 19 + TypeScript + Vite\n(Vercel)"]
    BE["Backend: Spring Boot 3.5 + Spring Security\n(Render Docker)"]
    DB[("Database: PostgreSQL\n(Neon)")]
    AI["Google Gemini API\n(Optional REST Integration)"]

    User --> FE
    FE -- "HTTPS JSON + Bearer JWT" --> BE
    BE -- "Spring Data JPA" --> DB
    BE -- "Server-side API Key" --> AI
```

### Deployment Architecture

| Layer | Hosting / Provider | Notes |
| --- | --- | --- |
| Frontend | Vercel | Static Vite/React bundle served over HTTPS ([campuscare-fawn-six.vercel.app](https://campuscare-fawn-six.vercel.app)) |
| Backend | Render (Docker) | Java 21 Spring Boot container built from [backend/Dockerfile](backend/Dockerfile) ([campuscare-backend-v35d.onrender.com](https://campuscare-backend-v35d.onrender.com)) |
| Database | Neon PostgreSQL | Managed serverless PostgreSQL connected via `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` |
| AI Triage | Google Gemini API | Optional server-side integration controlled by `GEMINI_API_KEY` |

---

## Technology Stack

| Area | Technologies |
| --- | --- |
| Frontend | React 19, TypeScript 5.8, Vite 6, Tailwind CSS 3, Lucide React |
| Backend | Java 21, Spring Boot 3.5.3, Spring Security 6, Spring Data JPA, Jakarta Validation |
| Security | Stateless JWT (JJWT 0.12.6, HS256), BCrypt, method-level RBAC (`@PreAuthorize`), CORS allowlist |
| Database | PostgreSQL (Neon in production), H2 in-memory (isolated test profile) |
| AI | Google Gemini REST API (`gemini-2.5-flash` default) with in-memory rate limiting |
| Testing | JUnit 5, Spring Boot Test, MockMvc, embedded Tomcat real-HTTP tests (`TestRestTemplate`) |
| Tooling & Packaging | Maven 3.9, ESLint 9, Docker, Nginx |

---

## Four-Role Grievance Resolution Workflow

```mermaid
flowchart TD
    S["Student submits grievance\n(manual category/priority, optional AI suggestions)"]
    R{"Server-side routing"}
    M["Mentor\n(ACADEMICS -> student dept)"]
    H["HOD\n(MENTOR_RELATED -> student dept)"]
    A["Admin\n(INFRASTRUCTURE -> MAINTENANCE\nRAGGING -> ANTI_RAGGING, forced HIGH\nOTHERS -> ADMINISTRATION)"]
    RES["Resolved by active tier"]
    FB["Student submits one-time\nresolution rating & feedback"]

    S --> R
    R --> M
    R --> H
    R --> A
    M -- "Escalate with reason\n(read-only retained)" --> H
    H -- "Escalate with reason\n(read-only retained)" --> A
    M --> RES
    H --> RES
    A --> RES
    RES --> FB
```

| Role | Scope & Capabilities |
| --- | --- |
| **Student** | Submits complaints, withdraws own `PENDING` complaints, tracks status/escalation timelines, and submits one-time feedback on `RESOLVED` complaints. Cannot view sentiment analytics. |
| **Mentor** | Handles `ACADEMICS` complaints routed to their department (excluding `MENTOR_RELATED`), updates status/classification, resolves cases, or escalates to `HOD` with a reason while retaining read-only history. |
| **HOD** | Handles `MENTOR_RELATED` and Mentor-escalated complaints in their department, updates status/classification, resolves cases, or escalates to `ADMIN` with a reason. |
| **Admin** | Views institutional inventory and statistics, manages `ADMIN`-tier queues (`INFRASTRUCTURE`, `RAGGING`, `OTHERS`, and escalated cases), and provisions accounts via the Admin-only User Management tab. |

---

## Admin User Management

Accessible strictly inside the Admin Portal under the **User Management** tab and enforced server-side by `hasRole('ADMIN')`, `ROLE_RANK` checks, and `FirstLoginEnforcementFilter`:

- **Account Creation (`POST /api/auth/register`):** Supports `STUDENT`, `MENTOR`, and `HOD` roles (never `ADMIN` from the UI).
- **Role-Aware Validation:** Requires non-blank `department` for `STUDENT`, `MENTOR`, and `HOD` (academic departments plus `MAINTENANCE`, `ANTI_RAGGING`, and `ADMINISTRATION` for Mentors); requires `year` (`1`–`4`) for `STUDENT` and rejects `year` for non-`STUDENT` roles.
- **Secure Temporary Passwords:** Client-side password generator using `crypto.getRandomValues` (unbiased shuffle), visibility toggle, copy action, and policy enforcement (8–100 characters including a letter, digit, and symbol). Passwords are cleared from state after submission and never stored in browser storage.
- **First-Login Enforcement:** Every newly registered account is saved with `firstLogin = true` and `enabled = true`. API access is blocked with `403 PASSWORD_CHANGE_REQUIRED` until the user changes their password via `PUT /api/auth/change-password`.
- **Duplicate & Error Handling:** Case-insensitive duplicate `loginId` and `email` checks return structured `409 CONFLICT` responses mapped directly to form fields; validation and parameter errors return structured `400` JSON responses.
- **Account Lookup (`GET /api/auth/user/{loginId}`):** Verifies existing account metadata (`name`, `role`, `department`, `year`) and returns `404 NOT_FOUND` cleanly for missing accounts instead of falling through to Spring Security's `/error` handler (`401`).

---

## Security Architecture

- **Authentication:** `loginId`-based authentication via `POST /api/auth/login` returning an HS256-signed JWT (`sub` = `loginId`, `role` claim). Missing users and wrong passwords both return `401 INVALID_CREDENTIALS` to avoid account enumeration.
- **Password Storage:** BCrypt hashing via Spring Security's `PasswordEncoder`. Passwords are never exposed in DTOs, logs, or API responses.
- **First-Login Gate:** `FirstLoginEnforcementFilter` blocks all endpoints except `POST /api/auth/login` and `PUT /api/auth/change-password` until `firstLogin` is cleared.
- **Authorization & Data Isolation:** Role, department, ownership, and escalation-tier checks are enforced in controllers and services (`SecurityConfig`, `@PreAuthorize`, `ComplaintService`). UI visibility is never treated as a security boundary.
- **Structured Error Responses:** `GlobalExceptionHandler` handles validation, constraint violations (`400`), `ResponseStatusException`, conflicts (`409`), missing resources (`404`), and access denied (`403`) directly as JSON so Tomcat does not forward to `/error` (which previously converted missing-user lookups into `401`).
- **CORS & Secrets:** Configured via `CORS_ALLOWED_ORIGINS` exact origin allowlist with credentials support. Database, JWT, bootstrap admin, and Gemini credentials are read exclusively from environment variables.

---

## Gemini AI Integration

- **Endpoint:** `POST /api/ai/analyze` (authenticated `STUDENT` role only).
- **Capabilities:** Generates suggested category, priority, concise summary, and sentiment (`POSITIVE`, `NEUTRAL`, `NEGATIVE`) via the backend `GeminiRestClient`.
- **Privacy & Integrity:** `GEMINI_API_KEY` stays strictly on the backend. Sentiment fields are returned only to `MENTOR`, `HOD`, and `ADMIN` roles—never to students. Suggestions are stored in `complaint_ai_suggestions` with a content fingerprint for reuse on matching submissions.
- **Resilience:** Per-process rate limiting (`AI_ANALYSIS_RATE_LIMIT_REQUESTS` / `AI_ANALYSIS_RATE_LIMIT_WINDOW`) and configurable request timeout (`GEMINI_TIMEOUT`). If the AI key is absent, rate-limited, or times out, complaint submission continues normally in manual mode.

---

<details>
<summary>API Overview</summary>

## API Overview

All routes require `Authorization: Bearer <jwt>` unless marked public.

| Method | Route | Access | Purpose |
| --- | --- | --- | --- |
| `POST` | `/api/auth/login` | Public | Authenticate by `loginId` and password |
| `POST` | `/api/auth/register` | `ADMIN` | Provision a new user (`firstLogin = true`) |
| `GET` | `/api/auth/user/{loginId}` | `ADMIN` or self | Lookup non-sensitive user metadata |
| `PUT` | `/api/auth/change-password` | Authenticated | Change password and clear first-login requirement |
| `POST` | `/api/complaints` | `STUDENT` | Submit a complaint with server-side routing |
| `GET` | `/api/complaints` / `/{id}` | Authenticated | Read complaints within caller's authorized scope |
| `GET` | `/api/complaints/statistics` | Authenticated | Role-scoped counts (sentiment for staff only) |
| `PATCH` | `/api/complaints/{id}/status` | Active handler | Update status (`PENDING` -> `IN_PROGRESS` -> `RESOLVED`) and remarks |
| `PATCH` | `/api/complaints/{id}/classification` | Active handler | Correct category/priority and reroute server-side |
| `POST` | `/api/complaints/{id}/escalate` | Active `MENTOR`/`HOD` | Escalate one tier with a required reason |
| `GET` | `/api/complaints/{id}/escalation-history` | Authorized viewer | Read escalation audit trail |
| `PUT` | `/api/complaints/{id}/feedback` | Owner `STUDENT` | Submit one-time feedback on a resolved complaint |
| `DELETE` | `/api/complaints/{id}` | Owner `STUDENT` | Withdraw a `PENDING` complaint |
| `POST` | `/api/ai/analyze` | `STUDENT` | Request optional Gemini triage suggestions |

---

</details>

## Testing & Verification

The backend test suite runs against an isolated in-memory H2 database (`test` profile) and never modifies PostgreSQL or Neon data. Latest verified run:

- **51 passing backend tests** (`49` integration tests + `2` unit tests), `0` failures, `0` errors:
  - `ComplaintSecurityIntegrationTest` — 16 integration tests (RBAC, department isolation, routing, escalation, feedback, dashboard scoping, migration)
  - `AuthSecurityIntegrationTest` — 12 integration tests (JWT claims, first-login enforcement, RBAC, CORS, disabled accounts)
  - `ComplaintAnalysisIntegrationTest` — 11 integration tests (AI response parsing, rate limiting, fallback, sentiment privacy, mocked Gemini responses)
  - `MissingUserHttpIntegrationTest` — 6 real-HTTP embedded Tomcat integration tests verifying `404`/`400`/`401`/`403` error handling
  - `AdminUserManagementIntegrationTest` — 4 integration tests (Student/Mentor/HOD creation, first-login enforcement, duplicate `409`, department/year validation)
  - `DataInitializerTest` — 2 unit tests (initial Admin provisioning and empty-DB fail-fast guard)
- **Frontend verification:** `npm install`, `npx tsc --noEmit`, `npm run build`, and `npm run lint` all pass with exit code `0`.

Run locally:

```powershell
# Backend
cd backend
mvn test
cd ..

# Frontend
npx tsc --noEmit
npm run build
npm run lint
```

---

## Local Setup

### Prerequisites
- JDK 21+ and Maven 3.9+
- Node.js 22+ and npm
- PostgreSQL database (or use the `test` profile with H2 for running tests)

### 1. Frontend

Copy [.env.example](.env.example) values into your environment if overriding the default API URL (`http://localhost:8080`), then install and run:

```powershell
npm ci
npm run dev
```

### 2. Backend

Spring Boot does not automatically load `.env` files. Copy the variable names from [backend/.env.example](backend/.env.example) and export them in PowerShell:

```powershell
cd backend
$env:DB_URL = 'jdbc:postgresql://localhost:5432/campuscare'
$env:DB_USERNAME = 'postgres'
$env:DB_PASSWORD = '<local database password>'
$env:JWT_SECRET = '<random secret of at least 32 characters>'
$env:CORS_ALLOWED_ORIGINS = 'http://localhost:5173'
mvn spring-boot:run
```

If starting against an empty database with `APP_DEMO_DATA_ENABLED=false` (recommended default), also provide `BOOTSTRAP_ADMIN_LOGIN_ID`, `BOOTSTRAP_ADMIN_NAME`, `BOOTSTRAP_ADMIN_EMAIL`, and `BOOTSTRAP_ADMIN_PASSWORD` (at least 12 characters with a letter, digit, and symbol).

### Environment Variables

| Variable | Required | Purpose |
| --- | --- | --- |
| `DB_URL` | Yes | PostgreSQL JDBC URL |
| `DB_USERNAME` | Yes | PostgreSQL username |
| `DB_PASSWORD` | Yes | PostgreSQL password |
| `JWT_SECRET` | Yes | Signing secret (minimum 32 characters) |
| `PORT` / `SERVER_PORT` | No | Listener port (`PORT` takes precedence, default `8080`) |
| `CORS_ALLOWED_ORIGINS` | Production | Comma-separated exact frontend origins (never `*` with credentials) |
| `GEMINI_API_KEY` | No | Backend-only Gemini API key (optional; manual flow works without it) |
| `GEMINI_MODEL` | No | Model identifier (default `gemini-2.5-flash`) |
| `GEMINI_TIMEOUT` | No | Request timeout (default `PT12S`) |
| `AI_ANALYSIS_RATE_LIMIT_REQUESTS` | No | Per-process request limit (default `10`) |
| `AI_ANALYSIS_RATE_LIMIT_WINDOW` | No | Rate-limit window (default `PT1M`) |
| `BOOTSTRAP_ADMIN_*` | First empty DB | Initial Admin login ID, name, email, and strong password |
| `APP_DEMO_DATA_ENABLED` | No | Opt-in local demo seeding (keep `false` in production) |
| `DEMO_SEED_PASSWORD` | If demo enabled | Password used when seeding synthetic local accounts |
| `JPA_SHOW_SQL` | No | SQL logging toggle (default `false`) |
| `VITE_API_BASE_URL` | Frontend build | Public backend origin compiled into the frontend bundle |

### Docker Packaging

- Frontend container: [Dockerfile](Dockerfile) (multi-stage Node 22 build served by Nginx via [deploy/nginx.conf](deploy/nginx.conf); supply `--build-arg VITE_API_BASE_URL=<backend-origin>`).
- Backend container: [backend/Dockerfile](backend/Dockerfile) (Maven build + Eclipse Temurin 21 JRE runtime reading `PORT` and environment secrets).

---

## Limitations

- **Render free-tier cold starts:** The backend container may sleep after inactivity, causing a noticeable delay on the first request.
- **Gemini API availability and quotas:** AI triage depends on an external API key, upstream uptime, and provider rate/usage quotas. Manual complaint submission works fully without AI.
- **Single-institution architecture:** Designed for one college/institution instance; multi-tenant isolation is not included in V1.
- **In-memory AI rate limiting:** Rate limits are enforced per backend process rather than across a distributed store.
- **Scope exclusions:** Email/SMS notifications, automated SLA-based escalations, and centralized observability dashboards are not part of V1.

---

## License

Released under the MIT License. See [LICENSE](LICENSE).

## Safe Admin Display Name Correction (Prepared Only)

The following targeted PostgreSQL statement updates only ADM001's display name and leaves role, department, status, credentials, and all other accounts unchanged. It is prepared for an authorized maintenance window and has not been executed:

```sql
UPDATE users
SET name = 'CampusCare Administrator'
WHERE login_id = 'ADM001'
RETURNING login_id, name, role, department, enabled;
```

Review the returned row and run inside a transaction with an explicit rollback/commit decision.

## Render Free Instance Reliability

Render documents that free web services spin down after 15 minutes without inbound traffic and take about a minute to start again. This is hosting-plan behavior; application code cannot remove it. The backend container caps the JVM heap at 50% of detected container memory (about 256 MB for a 512 MB instance), leaving headroom for metaspace, threads, direct buffers, and native memory. Monitor startup and memory logs; do not add a keep-alive job, which would consume free hours without preventing plan-level limits.
