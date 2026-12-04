# ProcureFlow — Resume Project Entry

## One-Line Summary
**ProcureFlow** — Full-stack, AI-assisted B2B Procurement, 2-Way Invoice Matching, and Payment Governance Platform built with Java 25, Spring Boot, PostgreSQL, React, TypeScript, and Google Gemini.

---

## Full-Stack-Oriented Resume Bullets
**ProcureFlow — AI-Assisted Procurement & Invoice Management Platform** | *Java 25, Spring Boot, PostgreSQL, Flyway, React 19, TypeScript, Tailwind CSS, Docker, GitHub Actions*
- Architected a modular-monolith procure-to-pay platform supporting 5 RBAC portals (`EMPLOYEE`, `MANAGER`, `FINANCE`, `AUDITOR`, `ADMIN`) and a tokenized public vendor upload portal (`SHA-256` hashed 43-char tokens).
- Built an AI-assisted invoice extraction and deterministic 2-way PO matching pipeline using Google Gemini (`gemini-2.5-flash`), enforcing cumulative amount/line-quantity checks, configurable INR rounding tolerance, and mandatory discrepancy resolution before verification.
- Protected financial integrity with `BigDecimal` (`NUMERIC(15, 2)`) arithmetic, PostgreSQL pessimistic row locks (`PESSIMISTIC_WRITE`), partial unique indexes for PO replacement, and a trigger-enforced append-only `audit_events` trail.
- Delivered a responsive React 19 / TypeScript frontend with TanStack React Query, Zod form validation, persistent light/dark theme tokens, and 216 automated tests (141 JUnit/Spring Boot + 75 Vitest/RTL) backed by GitHub Actions CI and Docker Compose.

---

## Backend-Oriented Resume Bullets
**ProcureFlow — Procurement & Financial Governance Backend** | *Java 25, Spring Boot 4, Spring Security, Spring Data JPA, PostgreSQL, Flyway, JUnit 5, Docker*
- Designed a 15-table PostgreSQL schema managed across 15 Flyway migrations (`V1`–`V15`), enforcing financial precision (`NUMERIC(15, 2)`), partial unique constraints (`uq_po_active_per_request`, `uq_po_active_replacement`), and an immutable `audit_events` PL/pgSQL trigger.
- Eliminated race conditions in invoice registration, discrepancy resolution, PO replacement, payment recording, and system settings updates via `PESSIMISTIC_WRITE` row locking and isolated transaction boundaries that release DB locks before external Gemini HTTP calls.
- Implemented stateless `HS256` JWT authentication with per-request active-user DB verification, `@PreAuthorize` role isolation, ownership checks, `%PDF-` magic-byte upload validation, filename sanitization, and sensitive-key audit redaction.
- Verified correctness with 141 JUnit 5 / MockMvc integration and `CountDownLatch` concurrency tests against PostgreSQL, plus a multi-stage Java 25 Dockerfile and GitHub Actions CI pipeline.

---

## LinkedIn Project Description
ProcureFlow is an AI-assisted B2B Procurement, 2-Way Invoice Matching, and Payment Governance Platform built with Java 25, Spring Boot, PostgreSQL (Flyway V1–V15), React 19, TypeScript, and Google Gemini. It enforces end-to-end procure-to-pay governance across 5 RBAC portals (`EMPLOYEE`, `MANAGER`, `FINANCE`, `AUDITOR`, `ADMIN`) and a SHA-256 tokenized public vendor upload portal, featuring split-transaction Gemini PDF extraction, deterministic cumulative PO matching with configurable INR rounding tolerance, pessimistic row locking (`PESSIMISTIC_WRITE`), an immutable trigger-protected audit trail, persistent light/dark theming, Docker Compose packaging, and GitHub Actions CI.
