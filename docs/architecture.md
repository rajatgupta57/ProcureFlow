# ProcureFlow — System Architecture Specification

## 1. Architecture Style and System Overview

ProcureFlow is designed as a **Modular Monolith** using **Spring Boot** on the backend and **React with TypeScript** on the frontend. 

The application solves a realistic B2B procurement problem while maintaining a clean, production-oriented structure suitable for a student portfolio project. It avoids distributed microservices, message brokers (Kafka/RabbitMQ), and distributed caches (Redis), relying instead on well-defined modular boundaries, database transactions, and asynchronous background tasks within a single deployable service.

### 1.1 High-Level Architecture

```
+-------------------------------------------------------------+
|                      React Frontend                         |
|   (TypeScript, Tailwind CSS, Axios, Context-based Auth)     |
+------------------------------+------------------------------+
                               |
                               | HTTPS / REST APIs (JSON / DTOs)
                               v
+-------------------------------------------------------------+
|                   Spring Boot Backend                       |
|                                                             |
|   +-----------------------+     +-----------------------+   |
|   | Security & Auth (JWT) |     | User & Vendor Modules |   |
|   +-----------------------+     +-----------------------+   |
|   | Request & Approvals   |     | Purchase Orders       |   |
|   +-----------------------+     +-----------------------+   |
|   | Invoices & Matching   |     | Payments & Dashboard  |   |
|   +-----------------------+     +-----------------------+   |
|   | Audit Service         |     | File Storage Service  |   |
|   +-----------------------+     +-----------------------+   |
+--------------+------------------------------+---------------+
               |                              |
               | JDBC / Flyway                | HTTPS
               v                              v
+-------------------------------+  +--------------------------+
|      PostgreSQL Database      |  |    Google Gemini API     |
|   (13 Tables, Relational,     |  |   (Invoice OCR / Data    |
|    Transactions, Constraints) |  |        Extraction)       |
+-------------------------------+  +--------------------------+
```

---

## 2. Backend Architecture and Package Structure

The backend follows standard Spring Boot conventions:
$$\text{Controller} \longrightarrow \text{Service} \longrightarrow \text{Repository} \longrightarrow \text{Database}$$

### 2.1 Layer Responsibilities

1. **Controller Layer:**
   - Exposes REST endpoints and maps HTTP request payloads to DTOs.
   - Enforces preliminary bean validation (`@Valid`, `@NotNull`, `@Positive`).
   - Delegates all business logic to service classes.
   - Returns typed responses (`ResponseEntity<T>`) and HTTP status codes (`200 OK`, `201 Created`, `202 Accepted`, `204 No Content`).
2. **Service Layer:**
   - Contains business logic, workflow state transitions, and authorization checks.
   - Manages `@Transactional` boundaries.
   - Interacts with repositories, the Gemini API, and file storage.
   - Throws specific domain exceptions on business rule violations.
3. **Repository Layer:**
   - Built on Spring Data JPA interfaces.
   - Encapsulates database queries, derived queries, and custom `@Query` definitions.
   - Executes locking queries (`@Lock(LockModeType.PESSIMISTIC_WRITE)`) where concurrency protection is critical.
4. **Entity Layer:**
   - JPA entities mapping directly to the 13 PostgreSQL tables.
   - Strictly isolated from the API boundary; entities are never accepted in controller methods or returned in HTTP responses.
5. **DTO (Data Transfer Object) Layer:**
   - Request DTOs define API input contracts; Response DTOs format outgoing data.
   - Implemented using Java 17+ `record` types where appropriate for immutability and conciseness.

### 2.2 Package Structure

The codebase is organized by business feature modules to maintain high cohesion and low coupling:

```
com.procureflow
|
|-- ProcureFlowApplication.java
|
|-- config/
|   |-- SecurityConfig.java
|   |-- OpenApiConfig.java
|   |-- AsyncConfig.java
|   |-- FileStorageConfig.java
|   |-- JpaAuditingConfig.java
|
|-- common/
|   |-- exception/
|   |   |-- GlobalExceptionHandler.java (RFC 7807 ProblemDetail)
|   |   |-- ResourceNotFoundException.java
|   |   |-- BusinessRuleException.java
|   |   |-- UnauthorizedActionException.java
|   |   |-- DiscrepancyException.java
|   |-- storage/
|   |   |-- FileStorageService.java (Interface)
|   |   |-- LocalFileSystemStorageService.java
|   |-- response/
|   |   |-- PageResponse.java (Generic pagination wrapper)
|
|-- security/
|   |-- JwtTokenProvider.java
|   |-- JwtAuthenticationFilter.java
|   |-- UserPrincipal.java
|   |-- CustomUserDetailsService.java
|   |-- SecurityUtils.java (Current user context helpers)
|
|-- user/
|   |-- controller/UserController.java
|   |-- service/UserService.java
|   |-- repository/UserRepository.java
|   |-- entity/User.java
|   |-- dto/ (UserResponseDto, CreateUserRequestDto, etc.)
|
|-- auth/
|   |-- controller/AuthController.java
|   |-- service/AuthService.java
|   |-- dto/ (LoginRequestDto, AuthTokenResponseDto)
|
|-- vendor/
|   |-- controller/VendorController.java
|   |-- service/VendorService.java
|   |-- repository/VendorRepository.java
|   |-- entity/Vendor.java
|   |-- dto/
|
|-- purchaserequest/
|   |-- controller/PurchaseRequestController.java
|   |-- service/PurchaseRequestService.java
|   |-- repository/PurchaseRequestRepository.java
|   |-- entity/PurchaseRequest.java
|   |-- entity/PurchaseRequestItem.java
|   |-- dto/
|
|-- approval/
|   |-- controller/ApprovalController.java
|   |-- service/ApprovalService.java
|   |-- repository/ApprovalHistoryRepository.java
|   |-- entity/ApprovalHistory.java
|   |-- dto/
|
|-- purchaseorder/
|   |-- controller/PurchaseOrderController.java
|   |-- service/PurchaseOrderService.java
|   |-- repository/PurchaseOrderRepository.java
|   |-- repository/PurchaseOrderItemRepository.java
|   |-- entity/PurchaseOrder.java
|   |-- entity/PurchaseOrderItem.java
|   |-- dto/
|
|-- invoice/
|   |-- controller/InvoiceController.java (Internal Finance endpoints)
|   |-- controller/PublicVendorUploadController.java (Public tokenized upload)
|   |-- service/InvoiceService.java
|   |-- service/InvoiceMatchingService.java (2-way comparison logic)
|   |-- service/AsyncGeminiExtractionService.java (LLM integration)
|   |-- service/VendorUploadLinkService.java (Token lifecycle)
|   |-- repository/InvoiceRepository.java
|   |-- repository/InvoiceItemRepository.java
|   |-- repository/InvoiceDiscrepancyRepository.java
|   |-- repository/VendorUploadLinkRepository.java
|   |-- entity/Invoice.java
|   |-- entity/InvoiceItem.java
|   |-- entity/InvoiceDiscrepancy.java
|   |-- entity/VendorUploadLink.java
|   |-- dto/
|
|-- payment/
|   |-- controller/PaymentController.java
|   |-- service/PaymentService.java
|   |-- repository/PaymentRepository.java
|   |-- entity/Payment.java
|   |-- dto/
|
|-- audit/
|   |-- service/AuditService.java
|   |-- repository/AuditLogRepository.java
|   |-- entity/AuditLog.java
|   |-- dto/
|
|-- dashboard/
    |-- controller/DashboardController.java
    |-- service/DashboardService.java
    |-- dto/ (DashboardMetricsDto, SpendByVendorDto, etc.)
```

---

## 3. Frontend Architecture

The frontend is a single-page application built with **React**, **TypeScript**, and styled using **Tailwind CSS**.

### 3.1 Directory Structure

```
frontend/src
|-- api/
|   |-- apiClient.ts (Axios instance configured with baseURL and JWT interceptors)
|   |-- authApi.ts
|   |-- requestApi.ts
|   |-- orderApi.ts
|   |-- invoiceApi.ts
|   |-- paymentApi.ts
|   |-- vendorApi.ts
|   |-- auditApi.ts
|
|-- components/
|   |-- common/ (Button, Input, Select, Modal, Table, Pagination, Badge)
|   |-- layout/ (Navbar, Sidebar, AppLayout)
|   |-- invoice/ (DiscrepancyTable, ExtractedDataViewer, PDFViewer)
|   |-- orders/ (POLinkGeneratorModal)
|
|-- context/
|   |-- AuthContext.tsx (Holds current user, role, token, login/logout handlers)
|
|-- pages/
|   |-- auth/LoginPage.tsx
|   |-- employee/MyRequestsPage.tsx, CreateRequestPage.tsx
|   |-- manager/PendingApprovalsPage.tsx
|   |-- finance/OrdersPage.tsx, InvoiceReviewPage.tsx, PaymentsPage.tsx
|   |-- auditor/AuditLogPage.tsx, FinancialOverviewPage.tsx
|   |-- admin/UserManagementPage.tsx, VendorManagementPage.tsx
|   |-- public/VendorUploadPage.tsx (Public lightweight page for vendors)
|
|-- routes/
|   |-- AppRoutes.tsx
|   |-- ProtectedRoute.tsx (Guards routes by user role)
|
|-- types/ (TypeScript interfaces matching backend DTO contracts)
```

### 3.2 State and Security Separation
- **Authentication State:** Managed via React Context. On login, the JWT is stored in memory or secure storage (e.g., HTTP-only cookie or browser storage for MVP).
- **Route Protection:** `ProtectedRoute` checks the user's role before rendering pages.
- **Client vs. Server Security:** Frontend route guards exist only for user experience (preventing broken navigation). The Spring Boot backend independently authenticates and authorizes every incoming HTTP request.

---

## 4. Authentication and Authorization

### 4.1 Security Architecture
Spring Security is configured with stateless session management:
1. **Login Request:** Client posts credentials to `/api/auth/login`.
2. **Credential Validation:** Spring Security authenticates username (email) and password via BCrypt.
3. **Token Generation:** `JwtTokenProvider` issues a signed JWT containing:
   - `sub`: User UUID
   - `email`: User email
   - `role`: Role name (e.g., `ROLE_FINANCE`)
   - `exp`: Expiration timestamp (e.g., 24 hours)
4. **Filter Chain:** For subsequent requests, `JwtAuthenticationFilter` intercepts the `Authorization: Bearer <token>` header, validates the signature, checks that the user account is `active`, and populates the `SecurityContextHolder`.

### 4.2 Role-Based Access Control (RBAC)
Method-level security (`@EnableMethodSecurity`) enforces authorization at the controller and service boundaries:
- `EMPLOYEE`: Access to personal request submission and status tracking.
- `MANAGER`: Access to approval queues and decision endpoints.
- `FINANCE`: Access to PO creation, vendor links, invoice verification, discrepancies, and payment logging.
- `AUDITOR`: Read-only access to POs, invoices, payments, and audit logs.
- `ADMIN`: Access to user provisioning and system configurations.

### 4.3 Ownership and Assignment Checks
Role checks alone are insufficient for domain security:
- **Purchase Request Ownership:** When an employee retrieves or cancels a request, the service layer verifies:
  `request.getRequestedBy().getId().equals(currentUser.getId())`
- **Approval Assignment:** When a manager approves a request, the service verifies:
  `request.getAssignedManagerId().equals(currentUser.getId())`
- **Self-Approval Prevention:** The backend checks:
  `!request.getRequestedBy().getId().equals(currentUser.getId())`
  An employee cannot approve their own requisition, even if they hold an Admin or Manager role.

---

## 5. Invoice Processing and AI Extraction Pipeline

The invoice lifecycle separates document upload, AI extraction, PO comparison, and Finance verification:

```
[Vendor via Link OR Finance Direct Upload]
               |
               v
    1. Validate PDF & Save File
    2. Insert Invoice row (status: PENDING)
    3. Return 202 Accepted (Upload Complete)
               |
               v (Spring @Async Task)
    4. Call Google Gemini API with PDF
    5. Parse Structured JSON Response
    6. Insert extracted InvoiceItems
    7. Update extraction_status = COMPLETED
               |
               v
    8. Execute Deterministic PO Matching
       - Compare items, remaining unbilled quantities, unit prices, taxes
       - Check rounding tolerance (in INR)
       - If mismatches found:
             Insert rows into invoice_discrepancies
             Set verification_status = DISCREPANCY_FOUND
         Else:
             Set verification_status = PENDING_REVIEW
               |
               v
    9. Finance Review via Web UI
       - If discrepancies exist, Finance enters mandatory justification
       - Finance approves invoice -> verification_status = VERIFIED
```

### 5.1 Asynchronous Execution
- Because LLM extraction can take 5 to 20 seconds, invoice upload endpoints return immediately (`202 Accepted`) with the created Invoice ID.
- The extraction task is executed in a background thread pool configured via `ThreadPoolTaskExecutor` in `AsyncConfig`.
- The frontend polls `/api/invoices/{id}/status` or checks the invoice details page until extraction completes.
- If Gemini fails (network timeout or unreadable PDF), `extraction_status` transitions to `FAILED` with an error message, allowing Finance to retry extraction or manually enter details.

### 5.2 Deterministic 2-Way Matching Engine
Matching logic is strictly deterministic and programmed in Java, not delegated to AI:
1. **Quantity Check:** Matches incoming line item quantities against the remaining unbilled quantities on the PO:
   $$\text{Remaining Qty} = \text{PO Item Qty} - \sum \text{Previously Verified Invoices Item Qty}$$
   If an invoice exceeds remaining PO quantity, a `QUANTITY_OVERRUN` discrepancy is recorded.
2. **Price Check:** Flags `PRICE_VARIANCE` if the invoiced unit price differs from the PO unit price.
3. **Financial Limit & Rounding Tolerance:** Compares total invoiced amount against remaining PO balance. A configurable tolerance threshold (e.g., up to ₹10.00) accommodates fractional tax/rounding variations. Differences exceeding this are flagged as `EXCEEDS_PO_BALANCE`.

---

## 6. Secure Vendor Upload Link Architecture

To eliminate the need for vendor accounts while preserving security, vendor uploads operate via tokenized links:

```
Finance User clicks "Generate Link" for PO
                |
                v
    1. SecureRandom generates 32 bytes (raw_token)
    2. Backend computes token_hash = SHA-256(raw_token)
    3. Revoke any existing ACTIVE link for this PO
    4. Insert into vendor_upload_links:
       (po_id, token_hash, expires_at = NOW + 30 days, status = 'ACTIVE')
    5. Return public link with raw_token to Finance
                |
                v
       Vendor accesses:
       https://app.procureflow.com/vendor/upload?token=<raw_token>
                |
                v
    6. Public endpoint computes SHA-256(token)
    7. Look up vendor_upload_links by token_hash:
       - Validate: status == 'ACTIVE'
       - Validate: expires_at > NOW()
       - Validate: PO status not CANCELLED or COMPLETED
    8. Accept PDF upload and process against linked PO
```

- **Reusability:** A single active link can accept multiple invoice submissions over its 30-day lifecycle to support partial deliveries.
- **Revocation / Regeneration:** Finance can click "Revoke Link" (sets status to `REVOKED`) or "Regenerate Link" (revokes existing and creates a new one). The partial unique database index guarantees at most one active link per PO.

---

## 7. Database, Transactions, and Concurrency Control

### 7.1 Tech Stack
- **Database:** PostgreSQL 16+
- **Migrations:** Flyway (`src/main/resources/db/migration/V1__initial_schema.sql`)
- **Entities & Dialect:** Hibernate 6 / Spring Data JPA with `PostgreSQLDialect`

### 7.2 Concurrency and Locking Strategy
In a procurement system, concurrent operations on the same Purchase Order can cause over-billing if two invoices are verified simultaneously.

To ensure consistency:
1. **Pessimistic Locking on Invoice Verification:**
   When Finance verifies an invoice, the service locks the parent Purchase Order row:
   ```sql
   SELECT * FROM purchase_orders WHERE id = ? FOR UPDATE;
   ```
   This ensures that no other verification transaction can calculate remaining unbilled quantities for this PO concurrently.
2. **Optimistic Locking:**
   Both `PurchaseOrder` and `Invoice` entities include a `@Version Long version` attribute. If any unmanaged concurrent update occurs, Hibernate throws an `OptimisticLockException`.
3. **Transaction Boundaries:**
   All multi-step financial modifications are annotated with `@Transactional(rollbackFor = Exception.class)`.

---

## 8. Standardized Error Handling (RFC 7807 ProblemDetail)

ProcureFlow implements Spring Boot 3's native **RFC 7807 Problem Details** standard via `@RestControllerAdvice`.

### 8.1 Error Response Structure
Instead of returning ad-hoc error maps or plain strings, all API errors follow the uniform RFC 7807 format:

```json
{
  "type": "https://api.procureflow.com/errors/business-rule-violation",
  "title": "Business Rule Violation",
  "status": 400,
  "detail": "Invoiced quantity (15) exceeds remaining unbilled PO quantity (10).",
  "instance": "/api/invoices/b4a1c5d2-1234-5678-90ab-cdef12345678/verify",
  "timestamp": "2026-11-06T02:30:00Z",
  "invalidParams": [
    {
      "field": "quantity",
      "reason": "Exceeds remaining PO limit"
    }
  ]
}
```

### 8.2 Standard Exception Mappings
- `ResourceNotFoundException` $\rightarrow$ `404 Not Found`
- `MethodArgumentNotValidException` (Bean Validation) $\rightarrow$ `400 Bad Request` with field-level details
- `BusinessRuleException` / `DiscrepancyException` $\rightarrow$ `400 Bad Request` / `422 Unprocessable Entity`
- `UnauthorizedActionException` / `AccessDeniedException` $\rightarrow$ `403 Forbidden`
- `AuthenticationException` $\rightarrow$ `401 Unauthorized`
- `OptimisticLockException` $\rightarrow$ `409 Conflict`

---

## 9. API Documentation

- **Tooling:** `springdoc-openapi-starter-webmvc-ui`
- **Endpoints:**
  - Swagger UI: `http://localhost:8080/swagger-ui.html`
  - OpenAPI JSON Spec: `http://localhost:8080/v3/api-docs`
- **Security Scheme:** Configured for JWT Bearer Authentication (`bearerAuth`), allowing developers and evaluators to authenticate directly inside Swagger UI and test protected endpoints.

---

## 10. Testing Strategy

The project emphasizes automated testing suitable for showcasing in engineering interviews:

```
+-------------------------------------------------------------+
|                      Test Pyramid                           |
|                                                             |
|                    /  E2E Tests  \   (Swagger / Postman)    |
|                   /---------------\                         |
|                  / Integration:    \ (Spring Boot Test +    |
|                 /   Testcontainers  \  PostgreSQL)          |
|                /---------------------\                      |
|               /   Unit Tests: Service \ (JUnit 5 + Mockito) |
|              /    & Matching Engine    \                    |
+-------------+---------------------------+-------------------+
```

1. **Unit Testing (JUnit 5 & Mockito):**
   - Focuses on business rules, calculation precision, and matching edge cases.
   - Core test suites:
     - `InvoiceMatchingServiceTest`: Verifies unit price variances, quantity overruns, cumulative unbilled deduction, and INR rounding tolerances.
     - `PurchaseRequestServiceTest`: Verifies self-approval prevention and manager routing.
     - `VendorUploadLinkServiceTest`: Verifies SHA-256 token hashing and 30-day expiration checks.
2. **Integration Testing (Testcontainers):**
   - Uses **Testcontainers** to spin up an authentic PostgreSQL container during tests.
   - Validates Flyway schema migrations, database check constraints, partial unique indexes, and `@Transactional` rollback behavior against a real PostgreSQL engine rather than an inaccurate in-memory H2 database.
3. **Web Slice Testing (`@WebMvcTest`):**
   - Validates controller routing, JWT authentication filters, and RFC 7807 error serialization.

---

## 11. Operational Concerns and Observability

### 11.1 File Storage Abstraction
Uploaded PDFs are abstracted through an interface:
```java
public interface FileStorageService {
    String storeFile(MultipartFile file, String targetSubdir);
    Resource loadFileAsResource(String filePath);
    void deleteFile(String filePath);
}
```
- **Development & Docker Environment:** `LocalFileSystemStorageService` stores files in a configured local volume (`/var/procureflow/uploads/`), creating subdirectories by PO ID.
- **Production Readiness:** The interface allows swapping to an S3-compatible cloud storage service without altering invoice business logic.
- **File Validation:** Before storage, the service validates:
  - File extension is `.pdf`.
  - Magic bytes start with `%PDF-` (preventing renamed executables).
  - File size $\le 10\text{ MB}$.
  - Target filename uses a random UUID to avoid directory traversal.

### 11.2 Configuration Management
All sensitive and environment-specific settings are externalized using environment variables:
- `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`
- `JWT_SECRET` (256-bit secret string)
- `GEMINI_API_KEY`
- `UPLOAD_DIR`
- `APP_TOLERANCE_INR` (Default: `10.00`)

### 11.3 Audit Logging and Immutability
- The `AuditService` records sensitive events into the `audit_logs` table.
- Handled synchronously within business transactions to ensure audit logs commit alongside state changes.
- PostgreSQL database permissions revoke `UPDATE` and `DELETE` on the `audit_logs` table for the application user.

### 11.4 Containerization (Docker Compose)
A standard `docker-compose.yml` orchestrates local development and demonstration:
- **`postgres` service:** PostgreSQL 16 image with persistent volume for database data.
- **`backend` service:** Multi-stage Dockerfile packaging the Spring Boot jar with volume mounts for uploaded files.
- **`frontend` service:** Node build served via Nginx, reverse-proxying `/api` requests to the backend.

---

## 12. Deployment Architecture

ProcureFlow adheres to a simple, practical deployment topology:

```
[Internet]
    |
    v
[Nginx Reverse Proxy / Frontend Static Host]
    |
    +---> /           -> React Static Files (HTML/JS/CSS)
    +---> /api/*      -> Spring Boot Backend (Port 8080)
                             |
                             +---> PostgreSQL (Port 5432)
                             +---> File Storage Volume (/var/procureflow/uploads)
                             +---> Google Gemini API (External HTTPS)
```

- **Target Deployment:** A single virtual server (e.g., AWS EC2, DigitalOcean Droplet, Render, or Railway).
- **Out of Scope for MVP:** Kubernetes clusters, service meshes, Kafka event buses, and Redis distributed caches are intentionally omitted. The modular monolith design allows future decomposition if traffic demands require it, but an integrated modular design remains optimal for this project scope.

---

## 13. Technical Decisions to Finalize During Implementation

The following minor implementation details are intentionally left to be finalized during the respective coding stages:
1. **Gemini Model Designation:** Use `gemini-1.5-flash` or `gemini-2.0-flash` depending on API availability and quota limits at development time.
2. **File Storage Default Path:** Set to `./uploads` for local running and `/var/procureflow/uploads` inside Docker containers.
3. **Token Encoding Format:** Standardize on 64-character hexadecimal or Base64Url string for the raw upload token.
4. **JWT Storage Location in Frontend:** Evaluate between `localStorage` (simpler for MVP demonstration) and HTTP-only cookies based on ease of integration testing.
