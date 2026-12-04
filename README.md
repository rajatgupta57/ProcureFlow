<p align="left">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="frontend/public/branding/procureflow-logo-dark.svg" />
    <source media="(prefers-color-scheme: light)" srcset="frontend/public/branding/procureflow-logo-light.svg" />
    <img src="frontend/public/branding/procureflow-logo-light.svg" alt="ProcureFlow" height="44" />
  </picture>
</p>

# ProcureFlow

**AI-Assisted B2B Procurement, 2-Way Invoice Matching & Payment Governance Platform**

![Java](https://img.shields.io/badge/Java-25-007396?style=flat-square)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.2.0-6DB33F?style=flat-square)
![React](https://img.shields.io/badge/React-19-61DAFB?style=flat-square)
![TypeScript](https://img.shields.io/badge/TypeScript-5.8-3178C6?style=flat-square)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16%2B-4169E1?style=flat-square)
![Flyway](https://img.shields.io/badge/Flyway-V1--V15-CC0200?style=flat-square)

ProcureFlow is an AI-assisted Procurement, Invoice Matching, and Payment Tracking Platform for small and medium-sized businesses. It provides end-to-end procurement governance from purchase requisition and manager approval through purchase order issuance, tokenized vendor invoice submission, deterministic 2-way PO matching backed by Google Gemini extraction, discrepancy resolution, payment tracking, and an immutable audit trail.

### Business Problem & Solution
- **Problem:** SMB procurement often relies on spreadsheets and ad-hoc emails, resulting in unapproved purchases, duplicate or over-billed vendor invoices, manual PDF data entry, and missing audit trails.
- **Solution:** ProcureFlow enforces structured RBAC workflows, manager hierarchy routing, SHA-256 tokenized vendor uploads, split-transaction Gemini PDF extraction with deterministic cumulative matching, pessimistic concurrency locks, and trigger-protected audit logs.

---

## Table of Contents

1. [Project Overview](#project-overview)
2. [Architecture](#architecture)
3. [Role & Permission Matrix](#role--permission-matrix)
4. [Local Setup (Without Docker)](#local-setup-without-docker)
5. [Docker Compose Usage](#docker-compose-usage)
6. [Configuration Reference](#configuration-reference)
7. [Testing & CI](#testing--ci)
8. [Application Workflows](#application-workflows)
9. [Security](#security)
10. [Project Structure](#project-structure)
11. [Current Limitations](#current-limitations)

---

## Project Overview

### Key Capabilities
- **Vendor Management:** Supplier master records with GSTIN, contact details, active/inactive lifecycle, and server-side search/pagination.
- **Purchase Requests & Approvals:** Employee requisition creation/editing (`PENDING_APPROVAL`), cancellation, paginated request activity, and manager approval/rejection with remarks.
- **Purchase Orders & Replacements:** PO generation from approved requests, status lifecycle (`CREATED` → `SENT` → `PARTIALLY_BILLED` → `COMPLETED` / `CANCELLED`), and replacement PO creation for cancelled orders.
- **Tokenized Vendor Invoice Upload:** Finance generates time-limited (`ACTIVE`, 30-day expiry), revocable public upload links (`SHA-256` hashed tokens) where vendors view PO context and prior invoices before uploading PDFs.
- **AI Extraction & 2-Way PO Matching:** Google Gemini extracts structured invoice headers and line items; the backend performs deterministic cumulative matching against the PO using configurable INR rounding tolerance (`INVOICE_ROUNDING_TOLERANCE_INR`).
- **Discrepancies & Payments:** Open discrepancies block invoice verification until resolved or dismissed with justification. Verified invoices support partial/full payment recording (`RECORDED`, `FAILED`, `REVERSED`) without overpaying.
- **Immutable Audit Trail & Dashboards:** Append-only `audit_events` (enforced by a PostgreSQL trigger) with sensitive-key redaction, actor lookup, and role-specific dashboards.
- **Brand Identity & Light/Dark Theme System:** Original ProcureFlow SVG brand assets (`frontend/public/branding/`) and a persistent, accessible light/dark theme (`localStorage` + `prefers-color-scheme` + no-flash startup script) across all 7 role portals and the public vendor upload portal.

### Technology Stack
- **Backend:** Java 25, Spring Boot 4.2.0 (Web MVC, Data JPA / Hibernate, Spring Security, Validation, Actuator), PostgreSQL, Flyway (V1–V15), Maven Wrapper.
- **Frontend:** React 19, TypeScript 5.8, Vite 7, Tailwind CSS v4, TanStack React Query, React Hook Form, Zod, Axios.
- **AI Extraction:** Google GenAI SDK (`google-genai` / `gemini-2.5-flash`).
- **Testing:** JUnit 5, Mockito, Spring MockMvc, Vitest, React Testing Library.

---

## Architecture

- **Backend Modular Monolith:** Layered `Controller → Service → Repository → PostgreSQL` architecture organized by domain package (`auth`, `employee`, `vendor`, `purchaserequest`, `managerapproval`, `purchaseorder`, `vendorupload`, `invoice`, `invoice.processing`, `payment`, `settings`, `audit`, `dashboard`). API endpoints consume and return DTOs rather than JPA entities.
- **Frontend Portal Structure:** Role-guarded React Router routes under `frontend/src/features/` (`auth`, `employee`, `manager`, `finance`, `auditor`, `admin`, `vendor`, `dashboards`) backed by typed Axios clients in `frontend/src/services/`.
- **Database Schema:** Managed exclusively by Flyway migrations `V1` through `V15` with Hibernate `ddl-auto=validate`. Financial integrity is reinforced with pessimistic row locks (`PESSIMISTIC_WRITE`), partial unique indexes (`uq_po_active_per_request`, `uq_po_active_replacement`), and an append-only PostgreSQL trigger on `audit_events`.
- **AI & Matching Boundary:** `InvoiceProcessingService` releases DB locks before invoking `GeminiInvoiceExtractor`, then acquires `PurchaseOrder` and `InvoiceExtraction` locks in `InvoiceProcessingStateService` to run deterministic 2-way comparison. AI assists extraction only and never approves invoices or initiates payments.

---

## Role & Permission Matrix

| Role | Capabilities |
| :--- | :--- |
| **EMPLOYEE** | Create, edit (`PENDING_APPROVAL`), cancel, and track own purchase requests and request activity. |
| **MANAGER** | Review assigned pending purchase requests; approve (with optional remarks) or reject (with required reason); view approval history. |
| **FINANCE** | Manage vendors, create/transition/replace purchase orders, generate/revoke vendor upload links, upload/process/verify/reject invoices, resolve discrepancies, and record/update payments. |
| **AUDITOR** | Read-only access to Audit Trail (search, details, actors), Vendors, Purchase Orders, Invoices, Extraction/Discrepancies, and Payments; all mutation endpoints return `403 Forbidden`. |
| **ADMIN** | Provision users, update user profiles/managers/roles, deactivate/reactivate accounts, manage vendors, and update system settings (`INVOICE_ROUNDING_TOLERANCE_INR`). |
| **Public Vendor** | Access `/api/v1/vendor-upload/{token}` only with a valid, active, unrevoked 43-character token for `SENT` or `PARTIALLY_BILLED` POs. |

---

## Local Setup (Without Docker)

### Prerequisites
- **Java:** JDK 25
- **Maven:** Included via `./backend/mvnw` (`mvnw.cmd` on Windows)
- **Node.js & npm:** Node 22+ (tested locally on Node 26.14.0)
- **PostgreSQL:** PostgreSQL 16+ (tested locally on PostgreSQL 19.0)

### 1. Create the Database
Create an empty PostgreSQL database named `procureflow`:
```sql
CREATE DATABASE procureflow;
```

### 2. Configure Environment Variables
Copy `.env.example` to `.env` (or export variables in your shell) and fill in `DB_PASSWORD` and a strong `JWT_SECRET` (at least 32 bytes):
```bash
cp .env.example .env
```

### 3. Start the Backend
```powershell
# Windows PowerShell (with DB_PASSWORD and JWT_SECRET set)
.\backend\mvnw.cmd -f backend\pom.xml spring-boot:run
```
```bash
# Linux / macOS
./backend/mvnw -f backend/pom.xml spring-boot:run
```
Flyway automatically applies migrations `V1`–`V15` on startup. The API listens on `http://localhost:8080`.

### 4. Start the Frontend
```bash
npm --prefix frontend ci
npm --prefix frontend run dev
```
The frontend dev server runs on `http://localhost:5173`.

---

## Docker Compose Usage

> **Note:** Docker Desktop / Engine is required to build and run containers.

### Build and Start
1. Create `.env` from `.env.example` and set `DB_PASSWORD` and `JWT_SECRET`.
2. Build and start PostgreSQL, backend (`prod` profile), and frontend (Nginx):
```bash
docker compose up -d --build
```
- Frontend: `http://localhost:5173` (Nginx health check: `http://localhost:5173/health`)
- Backend: `http://localhost:8080` (Actuator health check: `http://localhost:8080/actuator/health`)
- PostgreSQL: kept internal to the `procureflow-net` Docker network by default (uncomment `ports` in `docker-compose.yml` only if local DB inspection is needed).

### Common Operations
- **View logs:** `docker compose logs -f` (or `docker compose logs -f backend`)
- **Stop containers (preserving data):** `docker compose down`
- **Restart services:** `docker compose restart`

### Persistent Volumes & Destructive Reset
- `procureflow_pgdata` persists PostgreSQL data across container recreation.
- `procureflow_uploads` persists uploaded invoice PDFs mounted at `/var/lib/procureflow/uploads`.
- **WARNING — Destructive Reset:** Running the following command permanently deletes the local database and all uploaded invoice PDFs:
```bash
docker compose down -v
```

---

## Configuration Reference

| Variable | Required | Default (Local / Prod) | Description |
| :--- | :--- | :--- | :--- |
| `SPRING_PROFILES_ACTIVE` | No | `(default)` / `prod` (Docker) | Activate `prod` for hardened production settings (`application-prod.yaml`). |
| `DB_URL` | Yes in `prod` | `jdbc:postgresql://localhost:5432/procureflow` | JDBC PostgreSQL connection URL. |
| `DB_USERNAME` | Yes in `prod` | `postgres` | PostgreSQL username. |
| `DB_PASSWORD` | **Yes** | None | PostgreSQL password. Required at startup. |
| `JWT_SECRET` | **Yes** | None | HMAC-SHA256 signing secret (minimum 32 bytes; startup fails fast if missing or shorter). |
| `JWT_ACCESS_TOKEN_TTL_SECONDS` | No | `900` | Access token TTL in seconds (`60..86400`). |
| `CORS_ALLOWED_ORIGIN` | Yes in `prod` | `http://localhost:5173` | Allowed frontend origin for CORS. |
| `INVOICE_STORAGE_DIR` | Yes in `prod` | `./uploads/invoices` | Filesystem directory for stored invoice PDFs (`/var/lib/procureflow/uploads` in Docker). |
| `GEMINI_API_KEY` | Optional | Empty | Google Gemini API key. If blank, app starts normally and live AI extraction returns an error. |
| `GEMINI_TIMEOUT_MS` | No | `15000` | Gemini HTTP timeout in ms (`1000..120000`). |
| `GEMINI_MAX_ATTEMPTS` | No | `2` | Gemini extraction retry attempts (`1..3`). |
| `API_PORT` / `FRONTEND_PORT` | No | `8080` / `5173` | Host ports mapped in `docker-compose.yml`. |
| `VITE_API_BASE_URL` | No | `http://localhost:8080` | Frontend build-time API base URL. |

### Generating a Strong `JWT_SECRET`
Never commit real secrets. Generate a random 48-byte secret locally:
```bash
openssl rand -base64 48
```
Or with Python:
```bash
python -c "import secrets; print(secrets.token_urlsafe(48))"
```

---

## Testing & CI

### Backend Tests (Requires Running PostgreSQL)
```powershell
.\backend\mvnw.cmd -f backend\pom.xml test
```
Runs unit tests, Spring Security/IDOR integration tests, end-to-end procurement lifecycle tests (with mocked `GeminiInvoiceExtractor`), deterministic `CountDownLatch` concurrency tests, and Flyway schema/index verification against PostgreSQL.

### Frontend Checks
```bash
npm --prefix frontend run typecheck
npm --prefix frontend run lint
npm --prefix frontend run test
npm --prefix frontend run build
```

### GitHub Actions CI
[`.github/workflows/ci.yml`](.github/workflows/ci.yml) runs on pushes and pull requests to `master` with `contents: read` permissions:
1. **`backend` job:** Provisions a fresh `postgres:17-alpine` service container and runs `./backend/mvnw -f backend/pom.xml -B test`, verifying clean-database Flyway `V1`–`V15` migrations and all integration tests.
2. **`frontend` job:** Installs via `npm ci` on Node 22 and runs `typecheck`, `lint`, `test`, and `build`.
3. **`docker` job:** Validates `docker compose config --quiet` and builds both the backend and frontend production Docker images.

---

## Application Workflows

1. **Employee:** Submits purchase requests with line items and preferred vendor; edits `PENDING_APPROVAL` requests; views request status and paginated audit activity; cancels pending requests.
2. **Manager:** Reviews pending requests assigned to them; approves (with optional remarks) or rejects (with required reason); reviews historical decisions.
3. **Finance:** Converts approved requests into POs; issues POs (`SENT`); generates/regenerates/revokes vendor upload links; uploads internal invoices or reviews vendor-uploaded invoices; runs/retries Gemini extraction; resolves discrepancies; verifies invoices; records/updates payments; creates replacement POs for cancelled POs.
4. **Auditor:** Inspects read-only audit events, vendors, purchase orders, invoices, discrepancies, and payments.
5. **Admin:** Provisions and manages users/roles/managers, manages vendor master data, and configures `INVOICE_ROUNDING_TOLERANCE_INR`.
6. **Public Vendor:** Opens `/vendor-upload/{token}`, inspects PO number, vendor name, PO total, and prior invoice summaries, and uploads a PDF invoice (`<= 10 MB`).

---

## Security

- **JWT Authentication:** Stateless `HS256` tokens validated per request alongside an active-user database check (`JwtAuthenticationFilter`), rejecting deactivated users immediately.
- **Role-Based Access & Ownership:** Method-level `@PreAuthorize` enforcement on controllers plus service-level ownership and role checks.
- **Password Hashing:** BCrypt via Spring Security `PasswordEncoder`.
- **Tokenized Vendor Upload:** `SecureRandom` 43-character tokens stored only as `SHA-256` hashes and compared via `MessageDigest.isEqual`.
- **Immutable Audit Trail:** PostgreSQL trigger prevents `UPDATE`/`DELETE` on `audit_events`; `AuditService` redacts sensitive keys and JWT patterns before persistence.
- **File Upload Validation:** Enforces `.pdf` extension, 10 MB limit, `%PDF-` magic-byte signature verification, UUID-keyed storage filenames, path-root containment, and sanitization of original filenames.
- **Production Hardening (`application-prod.yaml`):** Disables SQL logging, enables graceful shutdown, hides stack traces and actuator health internals (`show-details: never`), and requires `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `CORS_ALLOWED_ORIGIN`, and `INVOICE_STORAGE_DIR` from environment variables.

---

## Project Structure

```text
ProcureFlow/
├── .github/workflows/ci.yml      # GitHub Actions CI (Backend + Clean-DB Flyway, Frontend, Docker)
├── .env.example                  # Documented environment variable placeholders
├── docker-compose.yml            # PostgreSQL, Backend, and Frontend local container stack
├── backend/
│   ├── Dockerfile                # Multi-stage Java 25 build & non-root runtime
│   ├── .dockerignore
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/procureflow/...
│       └── main/resources/
│           ├── application.yaml
│           ├── application-prod.yaml
│           └── db/migration/     # Flyway V1..V15 SQL migrations
├── frontend/
│   ├── Dockerfile                # Multi-stage Node 22 build & nginx-unprivileged runtime
│   ├── .dockerignore
│   ├── nginx.conf                # SPA fallback, /health endpoint, /api proxy
│   ├── package.json
│   └── src/...
└── docs/                         # Requirements, architecture, DB design, demo, resume & interview docs
```

---

## Financial Correctness & Concurrency Safeguards

- **Exact Monetary Arithmetic:** All monetary values use `BigDecimal` mapped to `NUMERIC(15, 2)` in PostgreSQL (zero floating-point types).
- **Split-Transaction AI Processing:** `InvoiceProcessingService` acquires a short processing lock, releases all DB locks during the external Gemini HTTP call, and reacquires `PurchaseOrder` and `InvoiceExtraction` locks in `InvoiceProcessingStateService` for deterministic cumulative matching.
- **Pessimistic Row Locks & Partial Unique Indexes:** `PESSIMISTIC_WRITE` locks serialize payment recording (`PaymentService`), discrepancy resolution (`InvoiceProcessingService`), PO replacement (`PurchaseOrderService`), and system settings updates (`SystemSettingsService`), reinforced by PostgreSQL partial unique indexes (`uq_po_active_per_request`, `uq_po_active_replacement`).
- **Configurable Rounding Tolerance:** Admin-managed `INVOICE_ROUNDING_TOLERANCE_INR` (`0.00`–`10.00` INR) handles minor rounding differences without silently accepting material over-billing.

## Database Design Overview

- **15 PostgreSQL Tables** managed across **15 Flyway Migrations (`V1`–`V15`)** with `spring.jpa.hibernate.ddl-auto=validate`.
- **Append-Only Audit Trail:** PostgreSQL `BEFORE UPDATE OR DELETE` trigger (`reject_audit_event_mutation()`) enforces immutability on `audit_events`.
- See [docs/database-design.md](docs/database-design.md) for full schema details.

---

## Documentation & Portfolio Guides

- [System Architecture](docs/architecture.md)
- [Software Requirements & Status Matrix](docs/requirements.md)
- [Database Design (V1–V15)](docs/database-design.md)
- [Cloud Deployment Guide](docs/deployment-guide.md)
- [Git History Security Audit & Cleanup Plan](docs/git-history-cleanup.md)
- [Step-by-Step Demo & Troubleshooting Guide](docs/demo-guide.md)
- [Resume Project Entry](docs/resume-project-entry.md)
- [Interview Preparation & Q&A](docs/interview-preparation.md)

---

## Current Limitations

- **Local Filesystem Invoice Storage:** Uploaded PDFs are stored on local disk (`LocalFileStorageService`). Multi-instance horizontal scaling would require shared/object storage (e.g., S3) in a future phase.
- **No Production Cloud Deployment:** This repository is prepared for containerized local runs and CI; no cloud infrastructure, TLS termination, or managed secrets vault is provisioned.
- **Gemini API Dependency:** Live AI invoice extraction requires a valid `GEMINI_API_KEY` and outbound connectivity to Google's Gemini API; automated tests use deterministic mocks.
- **Browser E2E Testing:** Frontend workflows are verified with Vitest and React Testing Library (`jsdom`); real-browser Playwright E2E tests are not yet configured.
- **Local Docker Verification:** Docker Engine is not installed in the current local development environment, so image builds and Compose startup rely on CI (`docker` job) for automated execution.

## Future Improvements

- Migrate invoice binary storage behind `FileStorageService` to S3-compatible object storage for multi-instance deployments.
- Add Playwright browser E2E smoke tests against the Docker Compose stack in CI.
- Add 3-way matching (Goods Receipt Notes), multi-currency FX support, and automated payment gateway webhooks.
