# ProcureFlow — Demonstration Guide

This guide walks through a safe, reproducible end-to-end demonstration of ProcureFlow using sample (non-sensitive) data.

---

## 1. Live vs. Mocked / Pre-Seeded Capabilities

- **Live in Local / Docker Stack:** Authentication (JWT + BCrypt), all 5 RBAC portals, PostgreSQL persistence (Flyway `V1`–`V15`), PO creation/replacement, tokenized vendor upload links, PDF upload validation & storage, deterministic 2-way PO matching, discrepancy resolution, payment recording, immutable audit trail, and light/dark theme switching.
- **Requires `GEMINI_API_KEY` (or Mocked in Tests):** Live PDF field extraction via `GeminiInvoiceExtractor` calls Google's `gemini-2.5-flash` model when `GEMINI_API_KEY` is configured. Without a key, the app starts normally and extraction fails gracefully with retry available; automated tests use deterministic `@MockitoBean` mocks.
- **Prerequisites:**
  - PostgreSQL running with database `procureflow` (or `docker compose up -d --build`).
  - `.env` configured with `DB_PASSWORD` and a >=32-byte `JWT_SECRET`.
  - At least one initial `ADMIN` user seeded in PostgreSQL (or provisioned via a local SQL insert with a BCrypt password hash) to log in and provision `EMPLOYEE`, `MANAGER`, `FINANCE`, and `AUDITOR` demo users.

---

## 2. Recommended 13-Step Demo Sequence

1. **Login & Theme Toggle:** Open `http://localhost:5173/login`, demonstrate the ProcureFlow logo and light/dark theme toggle, and sign in as **Employee**.
2. **Create & Edit Purchase Request (Employee):** Create a purchase request with line items and a preferred vendor; demonstrate editing while `PENDING_APPROVAL` and viewing paginated activity.
3. **Manager Review & Approval:** Sign in as the employee's assigned **Manager**, inspect pending approvals, and approve with optional remarks (or demonstrate rejection requiring a mandatory reason).
4. **Create Purchase Order (Finance):** Sign in as **Finance**, convert the approved request into a PO, and transition the PO to `SENT`.
5. **Generate Vendor Upload Link (Finance):** On PO details, generate a tokenized vendor upload link and copy the URL.
6. **Public Vendor Upload (Vendor):** Open `/vendor-upload/{token}` in a clean/incognito tab (no login required), verify PO number, vendor name, PO total, and prior invoices are visible, and upload a sample PDF invoice (`%PDF-` valid).
7. **AI Extraction (Finance):** Return to Finance → Invoices → Invoice Details and trigger **Run Extraction & Matching** (or **Retry Gemini Extraction** if testing failure recovery).
8. **Review Matching Results:** Inspect the AI-extracted header fields (GSTIN, subtotal, tax, dates) and extracted line items table alongside PO matching status.
9. **Discrepancy Resolution:** If a variance is flagged, show that verification is blocked while `OPEN` discrepancies exist, then resolve/dismiss with mandatory justification notes.
10. **Invoice Verification:** Verify the eligible invoice and observe automatic PO transition (`PARTIALLY_BILLED` or `COMPLETED`).
11. **Payment Recording:** Record a partial or full payment in INR (`BANK_TRANSFER` / `UPI`) and verify updated paid/outstanding balances and dashboard metrics.
12. **Auditor Read-Only Inspection:** Sign in as **Auditor**, inspect Audit Trail, Vendors, POs, Invoices, and Payments, and show that all mutation buttons are absent (and backend returns `403 Forbidden` on mutation attempts).
13. **Admin Governance:** Sign in as **Admin**, inspect Users & Roles, Vendor lifecycle, and System Settings (`INVOICE_ROUNDING_TOLERANCE_INR`).

---

## 3. Troubleshooting

| Symptom | Likely Cause & Fix |
| :--- | :--- |
| Backend fails on startup: `JWT_SECRET must contain at least 32 bytes` | Set `JWT_SECRET` in `.env` or shell (`openssl rand -base64 48`). |
| Backend fails connecting to PostgreSQL | Verify PostgreSQL is running, `DB_URL` matches host/port, and `DB_USERNAME`/`DB_PASSWORD` are set. |
| Flyway checksum / schema error | Run against a clean `procureflow` database; never edit `V1`–`V15`. |
| `401 Unauthorized` on API calls | Token expired (default 900s) or user account was deactivated (`active = false`). Re-login. |
| Extraction fails with `Gemini API key is not configured` | Set `GEMINI_API_KEY` in `.env` and restart backend, or run automated tests which mock `GeminiInvoiceExtractor`. |
| Vendor upload link shows `Upload Link Unavailable` | Token expired (>30 days), revoked/regenerated, or PO is `CREATED`, `COMPLETED`, or `CANCELLED`. |
| Frontend cannot reach backend (`Network Error`) | Verify backend is on `8080`, `VITE_API_BASE_URL` matches, and `CORS_ALLOWED_ORIGIN` matches the frontend origin (`http://localhost:5173`). |
