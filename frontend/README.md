# ProcureFlow Frontend

React + TypeScript + Vite + Tailwind CSS frontend for the ProcureFlow procurement and invoice management platform.

## Prerequisites

- Node.js 20+ (tested on Node v26)
- Running ProcureFlow Spring Boot backend (default: `http://localhost:8080`)

## Installation

```bash
cd frontend
npm install
```

## Environment Variables

Copy `.env.example` to `.env.local` (or `.env`) and configure the backend base URL:

```env
VITE_API_BASE_URL=http://localhost:8080
```

> Make sure the backend's `CORS_ALLOWED_ORIGIN` matches the frontend dev server origin (`http://localhost:5173` by default).

## Available Scripts

| Command | Description |
| :--- | :--- |
| `npm run dev` | Start Vite development server on `http://localhost:5173` |
| `npm run build` | Type-check (`tsc -b`) and build production bundle into `dist/` |
| `npm run typecheck` | Run TypeScript compiler type checking |
| `npm run test` | Run Vitest + React Testing Library test suite |
| `npm run lint` | Run ESLint across all TypeScript/TSX files |

## Folder Structure

```text
frontend/src/
  components/
    common/        # Shared UI primitives (MetricCard, StatusBadge, StatePanels, DateRangeFilterBar, AuditActivityTable)
    layout/        # Responsive AppLayout (sidebar, topbar, mobile drawer, logout)
  features/
    auth/          # AuthContext, LoginPage, UnauthorizedPage
    employee/      # EmployeeDashboardPage
    manager/       # ManagerDashboardPage
    finance/       # FinanceDashboardPage
    auditor/       # AuditorDashboardPage
    admin/         # AdminDashboardPage
  hooks/           # useAuth hook
  lib/             # JWT payload parser and INR/date formatting helpers
  routes/          # ProtectedRoute and AppRoutes (strict role-based routing)
  services/        # Centralized Axios apiClient, authService, dashboardService
  styles/          # Tailwind CSS entrypoint
  types/           # TypeScript contracts matching backend DTOs
```
