# ProcureFlow — Cloud Deployment Guide

> **Status:** Deployment-ready configuration (`application-prod.yaml`, Dockerfiles, Compose, CI). **Not yet deployed** to a live cloud URL.

---

## 1. Hosting Evaluation & Platform Selection

ProcureFlow requires: Java 25 container hosting (`backend/Dockerfile`), static/Nginx frontend hosting (`frontend/Dockerfile`), managed PostgreSQL (16+), and a **persistent disk/volume** for uploaded invoice PDFs (`LocalFileStorageService`).

| Provider | Compute & Frontend | Managed PostgreSQL | Persistent Disk | Sleep / Limits | Est. Monthly Cost (Low-Traffic Portfolio) |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Railway (Primary)** | Native `Dockerfile` services (Backend + Frontend) | Metered PostgreSQL (~$5/mo for 512 MB RAM + volume) | Volumes at ~$0.15/GB/mo (up to 5 GB on Hobby) | No 15-min forced sleep on Hobby plan ($5/mo base credit) | **~$5–$12 / month** (Hobby plan) |
| **Render (Backup)** | Starter Web Service ($7/mo) + Static/Docker Frontend | Basic-256MB ($6/mo); Free DB expires after 30 days | Persistent Disk ($0.25/GB/mo; requires paid Web Service) | Free web tier sleeps after 15 min & cannot attach disks | **~$13.25+ / month** (Hobby workspace) |
| **Fly.io (Alternative)** | Fly Machines (~$3.69–$6.70/mo for 512MB–1GB RAM) | Fly MPG starts at $38/mo (Basic 1 GB RAM, HA) | Volumes at $0.15/GB/mo | No permanent free tier | **~$45+ / month** (with Managed Postgres) |

### Recommendation
- **Primary: Railway** — Best balance of native multi-service `Dockerfile` deployment, persistent volume support for `/var/lib/procureflow/uploads`, internal private networking, and predictable ~$5–$12/month Hobby pricing without 15-minute free-tier sleep.
- **Backup: Render** — Straightforward `Dockerfile` Web Service + Managed PostgreSQL + Persistent Disk, at a slightly higher minimum paid baseline (~$13.25+/month) because persistent disks require a paid instance.

---

## 2. Cloud Deployment Architecture

```text
Browser (HTTPS / TLS)
  ├──► Frontend Service (Nginx on port 8080, SPA + /health)
  │      └── VITE_API_BASE_URL=https://<backend-domain>
  └──► Backend Service (Spring Boot Java 25 on $PORT, prod profile)
         ├──► Managed PostgreSQL (Internal network or JDBC ?sslmode=require, Flyway V1..V16)
         ├──► Persistent Volume (/var/lib/procureflow/uploads, single-instance)
         └──► Google Gemini API (HTTPS, GEMINI_API_KEY)
```

---

## 3. Required Services & Environment Variables

### Services to Provision
1. **Managed PostgreSQL** (`procureflow` database, PostgreSQL 16+).
2. **Backend Service** built from `backend/Dockerfile` with an attached **Persistent Volume** mounted at `/var/lib/procureflow/uploads`.
3. **Frontend Service** built from `frontend/Dockerfile` with build-arg `VITE_API_BASE_URL=https://<your-backend-domain>`.

### Backend Environment Variables (`SPRING_PROFILES_ACTIVE=prod`)
| Variable | Value / Format | Notes |
| :--- | :--- | :--- |
| `SPRING_PROFILES_ACTIVE` | `prod` | Activates `application-prod.yaml` (no insecure fallbacks, `ddl-auto=validate`, SQL logging off). |
| `DB_URL` | `jdbc:postgresql://<host>:<port>/procureflow?sslmode=require` | Omit `sslmode=require` only if using private internal VPC/Railway networking without TLS. |
| `DB_USERNAME` | `<db-user>` | From managed PostgreSQL credentials. |
| `DB_PASSWORD` | `<strong-db-password>` | Never reuse old local dev passwords. |
| `JWT_SECRET` | `<48-byte-random-base64>` | Generate via `openssl rand -base64 48` (>= 32 bytes required). |
| `JWT_ACCESS_TOKEN_TTL_SECONDS` | `900` | 15 minutes default. |
| `CORS_ALLOWED_ORIGIN` | `https://<your-frontend-domain>` | Exact HTTPS origin(s) of the deployed frontend (supports comma-separated origins, no trailing slash). |
| `INVOICE_STORAGE_PROVIDER` | `local` or `supabase` | Defaults to `local`. Set to `supabase` for ephemeral-disk hosts (e.g., Render Free). |
| `INVOICE_STORAGE_DIR` | `/var/lib/procureflow/uploads` | Required for `local`; matches the persistent volume mount path. |
| `SUPABASE_URL` | `https://<project-ref>.supabase.co` | Required only when `INVOICE_STORAGE_PROVIDER=supabase`. |
| `SUPABASE_BUCKET` | `procureflow-invoices` | Private Supabase Storage bucket name (when using `supabase`). |
| `SUPABASE_SERVICE_ROLE_KEY` | `<supabase-service-role-key>` | Backend-only secret; never expose to frontend or logs. |
| `GEMINI_API_KEY` | `<google-ai-studio-key>` | Required for live PDF extraction; app starts without it. |
| `GEMINI_TIMEOUT_MS` | `15000` | HTTP timeout for Gemini calls. |
| `GEMINI_MAX_ATTEMPTS` | `2` | Retry count (1..3). |

> **Port & Proxy Binding:** `application-prod.yaml` uses `server.port: ${PORT:${SERVER_PORT:8080}}` and `forward-headers-strategy: native`, so Railway/Render `$PORT` injection and private-proxy client-IP forwarding work safely.

### Frontend Build & Runtime Variables
- `VITE_API_BASE_URL=https://<your-backend-domain>` (passed as Docker build argument; contains **no secrets**; set to `""` only when using same-origin reverse proxying).
- `BACKEND_UPSTREAM` (optional runtime env var): leave unset for standalone cloud frontend deployment; `docker-compose.yml` sets `http://backend:8080` so Nginx proxies `/api/` inside the Compose network.

---

## 4. Database Migrations & Initial Admin Setup

- **Flyway Behavior:** On backend startup, Flyway automatically validates and applies `V1`–`V16` against an empty PostgreSQL database, then Hibernate runs `ddl-auto=validate`.
- **Initial Admin Bootstrap:** ProcureFlow intentionally does not seed hardcoded admin credentials in migrations. After the first startup, insert one initial `ADMIN` user into `users` using a freshly generated BCrypt hash, then log in via the UI to provision demo `EMPLOYEE`, `MANAGER`, `FINANCE`, and `AUDITOR` accounts.

---

## 5. Invoice Persistent Storage Notes

- Because `LocalFileStorageService` writes PDFs to `INVOICE_STORAGE_DIR`, **keep Backend replica count = 1** while using a persistent disk/volume.
- Volume permissions must allow the non-root `procureflow` container user to write to `/var/lib/procureflow/uploads`.
- Enable provider volume snapshots/backups alongside automated PostgreSQL backups.
- For multi-instance horizontal scaling in the future, implement an S3-compatible `FileStorageService` bean.

---

## 6. Deployment Smoke-Test Checklist

Run [scripts/smoke-test.ps1](../scripts/smoke-test.ps1) against your deployed or local stack for automated health, 401-guard, and optional Admin login checks, then verify the full workflow in order:
1. Frontend loads at `https://<frontend-domain>` and `/health` returns `200 ok`.
2. Backend `/actuator/health` returns `200` with `{"status":"UP"}` (no `components`/`details`).
3. Database connection & Flyway `V1`–`V16` succeeded in backend logs without errors.
4. Admin can log in and provision `EMPLOYEE`, `MANAGER`, `FINANCE`, and `AUDITOR` users.
5. Employee creates and edits a `PENDING_APPROVAL` purchase request.
6. Assigned Manager approves the request (and cannot self-approve).
7. Finance creates a Purchase Order and transitions it to `SENT`.
8. Finance generates a vendor upload link; public vendor accesses `/vendor-upload/{token}` and uploads a PDF.
9. Gemini extraction runs with `GEMINI_API_KEY` (or fails gracefully if key is absent).
10. Finance reviews matching results and resolves any open discrepancies with justification.
11. Finance verifies the invoice (`VERIFIED`) and records a payment (`RECORDED`).
12. PO transitions to `PARTIALLY_BILLED` / `COMPLETED`.
13. Auditor views read-only Audit Trail, Vendors, POs, Invoices, and Payments.
14. Restart the backend container and verify previously uploaded invoice PDFs still download cleanly from the persistent volume.
15. Verify light/dark theme toggle persists across page refresh.

---

## 7. Logs, Troubleshooting & Cleanup

- **Missing `JWT_SECRET` / `DB_PASSWORD`:** Backend fails fast at startup (`IllegalStateException: JWT_SECRET must contain at least 32 bytes` or missing datasource placeholder).
- **CORS Blocked:** Confirm `CORS_ALLOWED_ORIGIN` matches the exact `https://...` frontend origin.
- **Cleanup / Cost Control:** When pausing a portfolio demo, stop or delete the paid web service, frontend service, persistent volume, and managed PostgreSQL instance in the provider dashboard to stop recurring charges.
