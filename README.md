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
![Flyway](https://img.shields.io/badge/Flyway-V1--V16-CC0200?style=flat-square)

ProcureFlow is a production-oriented Procurement, Invoice Matching, and Payment Governance platform for small and medium-sized businesses. It enforces end-to-end procurement controls from purchase requisition and manager approval through purchase order issuance, tokenized vendor invoice submission, AI-assisted PDF extraction, deterministic 2-way PO matching, discrepancy resolution, internal payment tracking, and an immutable audit trail.

- **Live Frontend (Cloudflare Pages):** https://procureflow-4e3.pages.dev
- **Live Backend (Render Free):** https://procureflow-backend-ndex.onrender.com

> **Free-Tier Cold Start Note:** The live backend runs on Render's free tier and spins down after inactivity. Opening `/login` automatically sends one lightweight `GET /api/v1/health` wake-up request and displays live server readiness (`Connecting to server...` → `Server is waking up. This may take a minute...` → `Server is ready.`) without blocking credential entry.

---

## Table of Contents

1. [Problem Statement & Solution](#problem-statement--solution)
2. [Key Features & Workflow](#key-features--workflow)
3. [Roles & Permissions](#roles--permissions)
4. [Architecture & Technology Stack](#architecture--technology-stack)
5. [Project Structure](#project-structure)
6. [Local Setup & Docker Compose](#local-setup--docker-compose)
7. [Environment Variables & Flyway](#environment-variables--flyway)
8. [API Endpoint Overview](#api-endpoint-overview)
9. [Security, Auth & Private Storage](#security-auth--private-storage)
10. [Gemini Extraction, Matching & Payments](#gemini-extraction-matching--payments)
11. [Testing & CI/CD](#testing--cicd)
12. [Live Deployment & Demo Workflow](#live-deployment--demo-workflow)
13. [Known Limitations & Future Scope](#known-limitations--future-scope)
14. [Documentation](#documentation)

---

## Problem Statement & Solution

- **Problem:** SMB procurement often relies on spreadsheets and ad-hoc emails, causing unapproved spend, duplicate or over-billed vendor invoices, manual PDF data entry, and missing audit trails.
- **Solution:** ProcureFlow enforces structured RBAC workflows, manager hierarchy routing, `SHA-256` tokenized vendor upload links, split-transaction Gemini PDF extraction with deterministic cumulative 2-way matching, pessimistic row locks, private object storage, and trigger-protected append-only audit logs.

---

## Key Features & Workflow

```text
Employee PR -> Manager Approval -> Finance PO (CREATED -> SENT) -> Vendor Upload Link
   -> Vendor PDF Upload -> Private Storage -> Gemini Extraction -> 2-Way PO Matching
   -> Discrepancy Resolution -> Invoice Verification -> Internal Payment Recording -> Auditor Review
```

- **Vendor Management:** Supplier master records with GSTIN, contact details, active/inactive lifecycle, and search/pagination.
- **Purchase Requests & Approvals:** Employee requisition creation/editing (`PENDING_APPROVAL`), cancellation, paginated activity, and manager approval/rejection with remarks.
- **Purchase Orders & Replacements:** PO generation from approved requests (`CREATED` → `SENT` → `PARTIALLY_BILLED` → `COMPLETED` / `CANCELLED`), plus replacement PO creation for cancelled orders.
- **Shareable Vendor Upload Portal:** Finance generates revocable, 30-day expiring public upload links (`https://<origin>/vendor-upload/<token>`) with one-click clipboard copy.
- **AI Extraction & 2-Way PO Matching:** Google Gemini extracts structured invoice headers and line items; the backend performs deterministic cumulative matching against the PO using configurable INR rounding tolerance (`INVOICE_ROUNDING_TOLERANCE_INR`).
- **Discrepancies & Internal Payments:** Open discrepancies block invoice verification until resolved or dismissed with justification. Verified invoices support partial/full internal payment recording (`RECORDED`, `FAILED`, `REVERSED`) with overpayment protection.
- **Immutable Audit Trail & Dashboards:** Append-only `audit_events` (enforced by a PostgreSQL trigger) with sensitive-key redaction and dedicated dashboards for all five roles.
- **Light/Dark Theme & SVG Branding:** Original ProcureFlow SVG brand assets (`frontend/public/branding/`) and a persistent light/dark theme across all portals.

---

## Roles & Permissions

| Role | Capabilities |
| :--- | :--- |
| **EMPLOYEE** | Create, edit (`PENDING_APPROVAL`), cancel, and track own purchase requests and request activity. |
| **MANAGER** | Review pending purchase requests assigned to them; approve (optional remarks) or reject (required reason); view approval history. |
| **FINANCE** | Manage vendors; create, transition, and replace POs; generate/regenerate/revoke vendor upload links; upload/process/verify/reject invoices; resolve discrepancies; record/update internal payments. |
| **AUDITOR** | Read-only access to Audit Trail, Vendors, Purchase Orders, Invoices, Extraction/Discrepancies, Payments, and Auditor Dashboard (`403 Forbidden` on mutations). |
| **ADMIN** | Provision users, update profiles/managers/roles, deactivate/reactivate accounts, manage vendors, and update system settings (`INVOICE_ROUNDING_TOLERANCE_INR`). |
| **Public Vendor** | Access `/vendor-upload/{token}` and `/api/v1/vendor-upload/{token}` only with a valid, active, unrevoked 43-character token for `SENT` or `PARTIALLY_BILLED` POs. |

---

## Architecture & Technology Stack

- **Backend:** Java 25, Spring Boot 4.2.0 (Web MVC, Data JPA / Hibernate, Spring Security, Validation, Actuator), PostgreSQL, Flyway (`V1`–`V16`), Maven Wrapper.
- **Frontend:** React 19, TypeScript 5.8, Vite 7, Tailwind CSS v4, TanStack React Query, React Hook Form, Zod, Axios, Lucide Icons.
- **Storage & AI:** Private filesystem (`local`) or private Supabase Storage (`supabase`), Google GenAI SDK (`com.google.genai:google-genai:2.6.0`, model `gemini-2.5-flash`).
- **Testing:** JUnit 5, Mockito, Spring MockMvc, Vitest, React Testing Library.
- **Architecture:** Modular Monolith (`Controller → Service → Repository → PostgreSQL`) with DTO boundaries, `BigDecimal` / `NUMERIC(15, 2)` monetary math, `PESSIMISTIC_WRITE` concurrency locks, and partial unique indexes (`uq_po_active_per_request`, `uq_po_active_replacement`).

---

## Project Structure

```text
ProcureFlow/
├── .github/workflows/ci.yml      # GitHub Actions CI (Backend + Clean-DB Flyway, Frontend, Docker)
├── .env.example                  # Environment variable template (placeholders only)
├── docker-compose.yml            # PostgreSQL, Backend, and Frontend local container stack
├── backend/
│   ├── Dockerfile                # Multi-stage Java 25 build & non-root runtime
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/procureflow/...
│       └── main/resources/
│           ├── application.yaml
│           ├── application-prod.yaml
│           └── db/migration/     # Flyway V1..V16 SQL migrations
├── frontend/
│   ├── Dockerfile                # Multi-stage Node 22 build & nginx-unprivileged runtime
│   ├── nginx.conf
│   ├── package.json
│   └── src/
│       ├── features/             # auth, employee, manager, finance, auditor, admin, vendor
│       ├── services/             # Typed Axios API clients
│       ├── routes/               # Role-guarded React Router routes
│       └── test/                 # Vitest + React Testing Library suites
└── docs/                         # Architecture, DB design, deployment, and demo guides
```

---

## Local Setup & Docker Compose

### Prerequisites
- Java 25, Node.js 22+, PostgreSQL 16+, and Maven Wrapper (`./backend/mvnw` / `.\backend\mvnw.cmd`).

### Option A — Local (Without Docker)
1. Create a PostgreSQL database:
   ```sql
   CREATE DATABASE procureflow;
   ```
2. Copy `.env.example` to `.env` and fill in `DB_PASSWORD` and a strong `JWT_SECRET` (at least 32 bytes).
3. Start the backend (Flyway applies `V1`–`V16` automatically):
   ```powershell
   # Windows PowerShell
   .\backend\mvnw.cmd -f backend\pom.xml spring-boot:run
   ```
   ```bash
   # Linux / macOS
   ./backend/mvnw -f backend/pom.xml spring-boot:run
   ```
4. Start the frontend:
   ```bash
   npm --prefix frontend ci
   npm --prefix frontend run dev
   ```
   Frontend runs on `http://localhost:5173`; backend listens on `http://localhost:8080`.

### Option B — Docker Compose
1. Copy `.env.example` to `.env` and set `DB_PASSWORD` and `JWT_SECRET`.
2. Build and start PostgreSQL, backend (`prod` profile), and frontend (Nginx):
   ```bash
   docker compose up -d --build
   ```
   - Frontend: `http://localhost:5173` (`GET /health`)
   - Backend: `http://localhost:8080` (`GET /actuator/health`)

---

## Environment Variables & Flyway

| Variable | Required | Default (Local / Prod) | Description |
| :--- | :--- | :--- | :--- |
| `SPRING_PROFILES_ACTIVE` | No | `(default)` / `prod` | Activate `prod` for hardened production settings (`application-prod.yaml`). |
| `DB_URL` | Yes in `prod` | `jdbc:postgresql://localhost:5432/procureflow` | JDBC PostgreSQL connection URL. |
| `DB_USERNAME` | Yes in `prod` | `postgres` | PostgreSQL username. |
| `DB_PASSWORD` | **Yes** | None | PostgreSQL password. |
| `JWT_SECRET` | **Yes** | None | HS256 signing secret (minimum 32 bytes; startup fails fast if shorter). |
| `JWT_ACCESS_TOKEN_TTL_SECONDS` | No | `900` | JWT TTL in seconds (`60..86400`). |
| `CORS_ALLOWED_ORIGIN` | Yes in `prod` | `http://localhost:5173` | Comma-separated allowed frontend origins. |
| `VITE_API_BASE_URL` | No | `http://localhost:8080` | Frontend build-time backend URL. |
| `INVOICE_STORAGE_PROVIDER` | No | `local` | `local` (disk) or `supabase` (private Supabase bucket). |
| `INVOICE_STORAGE_DIR` | Yes for `local` | `./uploads/invoices` | Local directory for PDFs (`/var/lib/procureflow/uploads` in Docker). |
| `SUPABASE_URL` | If `supabase` | Empty | Supabase project URL (`https://<project>.supabase.co`). |
| `SUPABASE_BUCKET` | If `supabase` | `procureflow-invoices` | Private Supabase Storage bucket name. |
| `SUPABASE_SERVICE_ROLE_KEY` | If `supabase` | Empty | Supabase service-role key (server-side only). |
| `GEMINI_API_KEY` | Optional | Empty | Google Gemini API key (blank = app starts; live extraction fails safely). |
| `GEMINI_TIMEOUT_MS` | No | `15000` | Per-attempt Gemini HTTP timeout in ms (`1000..120000`). |
| `GEMINI_MAX_ATTEMPTS` | No | `2` | Gemini extraction retry attempts (`1..3`). |

Flyway migrations `V1`–`V16` manage all 15 PostgreSQL tables with `spring.jpa.hibernate.ddl-auto=validate`. **Note:** Migrations do not seed a default `ADMIN` user; the first `ADMIN` must be provisioned in PostgreSQL before onboarding staff via `/admin/users/new`.

---

## API Endpoint Overview

- **Public:** `POST /api/v1/auth/login`, `GET /api/v1/health`, `GET /actuator/health`, `GET|POST /api/v1/vendor-upload/{token}/**`
- **Admin & Users:** `GET|POST /api/v1/users`, `PUT /api/v1/users/{id}`, `PATCH /api/v1/users/{id}/role|deactivate|reactivate`, `GET /api/v1/users/managers/active`, `GET|PUT /api/v1/settings`
- **Vendors:** `GET|POST /api/v1/vendors`, `GET /api/v1/vendors/search`, `PUT /api/v1/vendors/{id}`, `PATCH /api/v1/vendors/{id}/deactivate|reactivate`
- **Purchase Requests & Approvals:** `GET|POST|PUT /api/v1/employees/{employeeId}/purchase-requests`, `GET /api/v1/managers/{managerId}/approvals/pending|history`, `POST /api/v1/managers/{managerId}/approvals/{requestId}/approve|reject`
- **Purchase Orders & Upload Links:** `GET|POST /api/v1/purchase-orders`, `PATCH /api/v1/purchase-orders/{id}/status`, `POST /api/v1/purchase-orders/{id}/replace`, `POST|PUT|DELETE|GET /api/v1/purchase-orders/{id}/vendor-upload-link`
- **Invoices, Processing & Payments:** `GET|POST /api/v1/invoices`, `GET /api/v1/invoices/{id}/file`, `POST|GET /api/v1/invoices/{id}/processing|extraction|discrepancies`, `PATCH /api/v1/invoices/discrepancies/{id}/resolution`, `POST /api/v1/invoices/{id}/payments`, `PATCH /api/v1/payments/{id}/status`
- **Audit & Dashboards:** `GET /api/v1/audit-events/**`, `GET /api/v1/dashboard/{employee|manager|finance|auditor|admin}`

---

## Security, Auth & Private Storage

- **JWT & Active-User Check:** Stateless `HS256` JWTs validated alongside an active-user database check in `JwtAuthenticationFilter`.
- **RBAC & Ownership:** `@PreAuthorize` on controllers plus service-layer role and ownership verification.
- **Rate Limiting:** Per-IP sliding-window limits on `POST /api/v1/auth/login` and `/api/v1/vendor-upload/**` (`RateLimitFilter`).
- **Private Invoice Storage:** Enforces `.pdf` extension, `10 MB` size limit, `%PDF-` magic-byte check, UUID storage keys, and private Supabase Storage (or local root-contained disk) accessible only to authorized `FINANCE`, `AUDITOR`, and `ADMIN` requests.
- **Vendor Upload Tokens:** `SecureRandom` 43-character tokens stored as `SHA-256` hashes and compared via `MessageDigest.isEqual`.
- **Immutable Audit Trail:** PostgreSQL `BEFORE UPDATE OR DELETE` trigger prevents tampering on `audit_events`; sensitive keys and JWT patterns are redacted before persistence.

---

## Gemini Extraction, Matching & Payments

- **Gemini Extraction (`GeminiInvoiceExtractor`):** Calls `gemini-2.5-flash` with `responseMimeType("application/json")` and prompt-injection defenses, outside any DB transaction (`InvoiceProcessingService`). Missing API key, invalid JSON, negative/invalid amounts, and stale `PROCESSING` locks (`> 300s`) fail safely without corrupting invoice state.
- **Mocked vs. Live Production Status:**
  - **Automated Tests (Verified):** `GeminiInvoiceExtractorTest`, `InvoiceProcessingServiceTest`, `InvoiceProcessingPersistenceTest`, and `ProcurementLifecycleIntegrationTest` verify extraction parsing, failure/retry recovery, cumulative 2-way PO matching, discrepancy resolution, invoice verification, and concurrent payment recording using deterministic mocks.
  - **Live Production Extraction (Not Yet Verified):** Live Gemini API extraction on Render has **not** been executed in production to avoid unverified billing/quota usage on the free tier.
- **Internal Payment Recording:** ProcureFlow records internal payment ledger entries (`RECORDED`, `FAILED`, `REVERSED`) serialized with `PESSIMISTIC_WRITE` locks; it does not integrate with external payment gateways or move real money.

---

## Testing & CI/CD

### Run Backend Tests (Requires PostgreSQL)
```powershell
.\backend\mvnw.cmd -f backend\pom.xml test
```
### Run Frontend Checks
```bash
npm --prefix frontend run typecheck
npm --prefix frontend run lint
npm --prefix frontend run test
npm --prefix frontend run build
```
### GitHub Actions CI
[`.github/workflows/ci.yml`](.github/workflows/ci.yml) runs `backend` (clean `postgres:17-alpine` + Flyway `V1`–`V16` + Maven tests), `frontend` (`typecheck`, `lint`, `test`, `build`), and `docker` (`docker compose config` + image builds) on every push/PR to `master`.

---

## Live Deployment & Demo Workflow

- **Free-Tier Hosting:** Cloudflare Pages (frontend) + Render Free (backend) + Neon Free (PostgreSQL) + Supabase Free (private invoice storage).
- **Demo Walkthrough:**
  1. Sign in as `EMPLOYEE` → create a Purchase Request.
  2. Sign in as `MANAGER` → review and approve the request.
  3. Sign in as `FINANCE` → create a PO, transition `CREATED` → `SENT`, and copy the shareable `/vendor-upload/{token}` link.
  4. Open the link in a logged-out tab → upload a synthetic PDF invoice.
  5. Sign in as `FINANCE` → inspect the uploaded invoice and private PDF download (and run extraction/matching/payment in local or verified free-tier environments).
  6. Sign in as `AUDITOR` → inspect the immutable audit trail, POs, and invoices.
  7. Sign in as `ADMIN` → inspect user provisioning, roles, vendor management, and system settings.

---

## Known Limitations & Future Scope

- **Live Gemini Extraction:** Configured via `GEMINI_API_KEY` and tested with mocks, but not yet verified live in production.
- **Password Management:** No self-service password reset or password-change endpoint/UI (requires zero-cost out-of-band/email design if added later).
- **Render Free Cold Starts:** Backend spins down after inactivity (~40–75s first wake-up).
- **Internal Payments Only:** Tracks payment records internally without external payment gateway integration.
- **Future Scope:** Live free-tier Gemini verification, authenticated password change + admin-assisted reset tokens, Playwright E2E tests, and 3-way matching (GRN).

---

## Documentation

- [System Architecture](docs/architecture.md)
- [Software Requirements & Status Matrix](docs/requirements.md)
- [Database Design (V1–V16)](docs/database-design.md)
- [Cloud Deployment Guide](docs/deployment-guide.md)
- [Step-by-Step Demo & Troubleshooting Guide](docs/demo-guide.md)
