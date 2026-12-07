import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { EmployeeDashboardPage } from '../features/employee/EmployeeDashboardPage';
import { FinanceDashboardPage } from '../features/finance/FinanceDashboardPage';
import { ManagerDashboardPage } from '../features/manager/ManagerDashboardPage';
import { ApiError } from '../services/apiClient';
import { dashboardService } from '../services/dashboardService';
import { createTestJwt, renderWithProviders } from './testUtils';

describe('Dashboard Pages', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('renders loading, then employee dashboard metrics and recent requests', async () => {
    let resolvePromise!: (val: Awaited<ReturnType<typeof dashboardService.getEmployeeDashboard>>) => void;
    vi.spyOn(dashboardService, 'getEmployeeDashboard').mockImplementation(
      () =>
        new Promise((resolve) => {
          resolvePromise = resolve;
        }),
    );

    renderWithProviders(<EmployeeDashboardPage />, { token: createTestJwt('EMPLOYEE') });
    expect(screen.getByRole('status')).toHaveTextContent(/loading employee dashboard/i);

    resolvePromise({
      totalRequests: 2,
      countsByStatus: { PENDING_APPROVAL: 1, APPROVED: 1, REJECTED: 0, CANCELLED: 0 },
      totalEstimatedAmount: 1500,
      recentRequests: [
        {
          id: 'req-1',
          requestNumber: 'PR-2026-000001',
          title: 'Ergonomic Chairs',
          vendorName: 'Office Depot',
          estimatedAmount: 1500,
          status: 'APPROVED',
          requiredDate: '2026-12-15',
          createdAt: '2026-12-01T10:00:00Z',
          updatedAt: '2026-12-01T10:00:00Z',
        },
      ],
      recentActivity: [],
    });

    expect(await screen.findByText('PR-2026-000001')).toBeInTheDocument();
    expect(screen.getByText('Ergonomic Chairs')).toBeInTheDocument();
    expect(screen.getByText('Office Depot')).toBeInTheDocument();
  });

  it('renders empty state when employee has no requests', async () => {
    vi.spyOn(dashboardService, 'getEmployeeDashboard').mockResolvedValue({
      totalRequests: 0,
      countsByStatus: { PENDING_APPROVAL: 0, APPROVED: 0, REJECTED: 0, CANCELLED: 0 },
      totalEstimatedAmount: 0,
      recentRequests: [],
      recentActivity: [],
    });

    renderWithProviders(<EmployeeDashboardPage />, { token: createTestJwt('EMPLOYEE') });
    expect(await screen.findByText('No purchase requests found')).toBeInTheDocument();
    expect(screen.getByText('No recent activity')).toBeInTheDocument();
  });

  it('renders error state when dashboard request fails', async () => {
    vi.spyOn(dashboardService, 'getEmployeeDashboard').mockRejectedValue(
      new ApiError(500, 'Server Error', 'Database unavailable'),
    );

    renderWithProviders(<EmployeeDashboardPage />, { token: createTestJwt('EMPLOYEE') });
    expect(await screen.findByRole('alert')).toHaveTextContent('Database unavailable');
  });

  it('renders discrepancy statistics and distinct monthly verified vs paid expenditure on finance dashboard', async () => {
    vi.spyOn(dashboardService, 'getFinanceDashboard').mockResolvedValue({
      purchaseOrders: {
        totalCount: 2,
        countsByStatus: { CREATED: 0, SENT: 1, PARTIALLY_BILLED: 0, COMPLETED: 1, CANCELLED: 0 },
        totalOrderedAmount: 5000,
      },
      invoices: {
        totalCount: 1,
        countsByStatus: { RECEIVED: 0, UNDER_REVIEW: 0, VERIFIED: 1, REJECTED: 0 },
        countsByPaymentStatus: { PENDING: 0, PARTIALLY_PAID: 1, PAID: 0 },
      },
      payments: {
        recordedCount: 1,
        totalRecordedAmount: 2000,
        pendingInvoicesCount: 1,
        totalVerifiedInvoiceAmount: 5000,
        outstandingPayableAmount: 3000,
      },
      spendByVendor: [],
      recentPendingPayments: [],
      discrepancies: {
        openCount: 2,
        agingOpenCount: 1,
        resolvedInPeriodCount: 3,
        openByType: { PRICE_VARIANCE: 2 },
        recentOpen: [
          {
            discrepancyId: 'd1',
            invoiceId: 'inv1',
            invoiceNumber: 'INV-DISC-1',
            vendorName: 'Acme Corp',
            discrepancyType: 'PRICE_VARIANCE',
            description: 'Unit price mismatch',
            createdAt: '2026-12-01T10:00:00Z',
          },
        ],
      },
      monthlyExpenditure: [
        { month: '2026-11', verifiedInvoicedAmount: 5000, paidAmount: 2000 },
        { month: '2026-12', verifiedInvoicedAmount: 0, paidAmount: 0 },
      ],
    });

    renderWithProviders(<FinanceDashboardPage />, { token: createTestJwt('FINANCE') });

    expect(await screen.findByText('Invoice Discrepancy Intelligence')).toBeInTheDocument();
    expect(screen.getByText('Open: 2')).toBeInTheDocument();
    expect(screen.getByText('INV-DISC-1')).toBeInTheDocument();
    expect(screen.getByText('Monthly Expenditure (INR)')).toBeInTheDocument();
    expect(screen.getByText('2026-11')).toBeInTheDocument();
  });

  it('navigates to approval review when clicking a manager dashboard purchase request row', async () => {
    const user = userEvent.setup();
    vi.spyOn(dashboardService, 'getManagerDashboard').mockResolvedValue({
      pendingApprovalCount: 1,
      totalDecisions: 1,
      decisionCountsByType: { APPROVED: 1, REJECTED: 0 },
      pendingRequests: [
        {
          requestId: 'pr-pending-1',
          requestNumber: 'PR-2026-000099',
          title: 'DEMO Chairs',
          requestedByName: 'DEMO Employee',
          vendorName: 'DEMO - Northstar Office Supplies',
          requiredDate: '2026-12-20',
          estimatedAmount: 59000,
          createdAt: '2026-12-01T09:00:00Z',
        },
      ],
      recentDecisions: [
        {
          decisionId: 'dec-1',
          purchaseRequestId: 'pr-decided-1',
          requestNumber: 'PR-2026-000098',
          decision: 'APPROVED',
          reason: 'Approved',
          decidedAt: '2026-12-01T10:00:00Z',
        },
      ],
    });

    renderWithProviders(
      <Routes>
        <Route path="/dashboard/manager" element={<ManagerDashboardPage />} />
        <Route path="/manager/approvals/:id" element={<div>Approval Review Page</div>} />
      </Routes>,
      { initialEntries: ['/dashboard/manager'], token: createTestJwt('MANAGER') },
    );

    expect(await screen.findByText('PR-2026-000099')).toBeInTheDocument();
    await user.click(screen.getByText('DEMO Employee'));
    expect(await screen.findByText('Approval Review Page')).toBeInTheDocument();
  });
});
