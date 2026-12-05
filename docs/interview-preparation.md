# ProcureFlow — Interview Preparation Guide

## 1. Project Pitches

### 30-Second Pitch
"ProcureFlow is an AI-assisted B2B procurement and invoice matching platform I built with Java 25, Spring Boot, PostgreSQL, and React/TypeScript. It manages the full procure-to-pay lifecycle across five RBAC portals—from purchase requests and manager approvals to purchase orders, tokenized vendor invoice uploads, Gemini-powered PDF extraction, deterministic 2-way PO matching, discrepancy resolution, payment tracking, and an immutable audit trail."

### 60-Second Explanation
"Small businesses often manage procurement over emails and spreadsheets, leading to duplicate invoices, unapproved spend, and manual matching errors. ProcureFlow solves this with a modular monolith backend and a typed React frontend. Employees submit requisitions that route to their assigned manager; Finance converts approved requests into POs and issues revocable, SHA-256-hashed upload links to vendors. When a PDF invoice arrives, Google Gemini extracts header fields and line items, and our backend runs deterministic cumulative 2-way matching against remaining unbilled PO quantities and totals with a configurable INR rounding tolerance. Open discrepancies block verification until Finance resolves them with justification, and verified invoices support partial/full payments without overpaying."

### 2-Minute Architecture Explanation
"I chose a Modular Monolith in Spring Boot (`Controller -> Service -> Repository -> PostgreSQL`) organized by domain package (`auth`, `employee`, `vendor`, `purchaserequest`, `managerapproval`, `purchaseorder`, `vendorupload`, `invoice`, `payment`, `settings`, `audit`, `dashboard`). Entities never cross the API boundary—every endpoint uses DTO records and Bean Validation. For financial accuracy, all monetary values use `BigDecimal` mapped to `NUMERIC(15, 2)`. To prevent DB lock contention during external AI calls, `InvoiceProcessingService` uses a split-transaction design: it acquires a short processing lock, releases DB locks while calling `GeminiInvoiceExtractor`, and then reacquires `PurchaseOrder` and `InvoiceExtraction` locks in `InvoiceProcessingStateService` to run cumulative matching. Schema evolution is handled by 16 Flyway migrations (`V1`–`V16`) with `ddl-auto=validate`, and `audit_events` is protected by a PostgreSQL trigger (`reject_audit_event_mutation`) so audit records are append-only."

---

## 2. Technical Interview Q&A Outlines (Grounded in Actual Code)

1. **Why a Modular Monolith instead of Microservices?**
   - Single ACID PostgreSQL transaction boundary across PO lifecycle, invoice verification, payment recording, and audit logging without distributed 2PC or Saga complexity. Domain packages remain cleanly separated for future extraction if needed.
2. **How do you prevent DB locks during slow Gemini AI calls?**
   - `InvoiceProcessingService.process` calls `stateService.acquireProcessingLock(...)` in a short `@Transactional` method, executes `gemini.extract(pdf)` outside any transaction/lock, and then calls `stateService.completeProcessing(...)` or `stateService.markFailed(...)` (`REQUIRES_NEW`).
3. **How do you prevent race conditions on payments, discrepancies, and PO replacements?**
   - `PaymentService.record` locks the `Invoice` (`findByIdForUpdate`) before summing `totalRecorded` and checking balance.
   - `InvoiceProcessingService.resolve` locks `InvoiceDiscrepancy` (`findByIdForUpdate`) so concurrent resolutions cannot double-audit.
   - `PurchaseOrderService.create` locks `PurchaseRequest` (`findByIdForUpdate`), backed by PostgreSQL partial unique indexes `uq_po_active_per_request` and `uq_po_active_replacement` (V15).
   - `SystemSettingsService.updateSetting` locks `SystemSetting` (`findByKeyForUpdate`) and updates `decimalCache` only after transaction commit.
4. **How does JWT authentication handle deactivated users?**
   - `JwtService` validates `HS256` signature (`MessageDigest.isEqual`) and expiration, and `JwtAuthenticationFilter` queries `EmployeeRepository.findById(...).filter(Employee::isActive)` on every request so deactivated users are rejected immediately without waiting for token expiry.
5. **How are public vendor upload links secured?**
   - `VendorUploadLinkService` generates 43-character `SecureRandom` tokens, stores only the `SHA-256` hex hash (`VARCHAR(64)`), compares hashes in constant time (`MessageDigest.isEqual`), enforces 30-day expiration, supports revocation/regeneration, and restricts uploads to `SENT` or `PARTIALLY_BILLED` POs.
6. **How do you prevent malicious PDF uploads?**
   - `InvoiceService.validateFile` checks non-empty, `<= 10 MB`, `.pdf` extension, and `%PDF-` magic bytes. `LocalFileStorageService` extracts basename before stripping control/illegal characters (`[\p{Cntrl}\\/"<>|:*?]`), stores under UUID keys (`[uuid].pdf`), and verifies `.normalize().getParent().equals(root)`.
7. **How is the audit log protected from tampering?**
   - Flyway `V9`/`V10` installs a PostgreSQL `BEFORE UPDATE OR DELETE` trigger (`reject_audit_event_mutation()`) raising `audit_events are append-only`, and `AuditService` redacts sensitive keys (`password`, `jwt`, `api_key`, `upload_token`, etc.) and JWT token patterns before serialization.
8. **How does the frontend manage server state and theme persistence?**
   - TanStack React Query manages caching and targeted invalidations (e.g., payment recording invalidates `['finance', 'payments']`, `['finance', 'invoices']`, `['finance', 'purchase-orders']`, and `['dashboard']`). `ThemeProvider` persists `'light' | 'dark'` in `localStorage` (`procureflow.theme`), falls back to `prefers-color-scheme`, and an inline `<head>` script in `index.html` applies `.dark` before first paint to prevent FOUC.
