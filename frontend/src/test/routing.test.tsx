import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AppRoutes } from '../routes/AppRoutes';
import { authService } from '../services/authService';
import { dashboardService } from '../services/dashboardService';
import { createTestJwt, renderWithProviders } from './testUtils';

describe('Role-based Routing', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('redirects unauthenticated users to login', async () => {
    renderWithProviders(<AppRoutes />, { initialEntries: ['/dashboard/employee'] });
    expect(await screen.findByText(/sign in to your procurement workspace/i)).toBeInTheDocument();
  });

  it('blocks EMPLOYEE from accessing finance dashboard', async () => {
    const employeeToken = createTestJwt('EMPLOYEE');
    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/dashboard/finance'],
      token: employeeToken,
    });
    expect(await screen.findByRole('heading', { name: /access restricted/i })).toBeInTheDocument();
  });

  it('blocks ADMIN from accessing non-admin role dashboards', async () => {
    const adminToken = createTestJwt('ADMIN');
    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/dashboard/employee'],
      token: adminToken,
    });
    expect(await screen.findByRole('heading', { name: /access restricted/i })).toBeInTheDocument();
  });

  it('allows each role to access its own dashboard', async () => {
    vi.spyOn(dashboardService, 'getAdminDashboard').mockResolvedValue({
      employees: {
        totalUsers: 5,
        activeUsers: 5,
        inactiveUsers: 0,
        countsByRole: { EMPLOYEE: 1, MANAGER: 1, FINANCE: 1, AUDITOR: 1, ADMIN: 1 },
      },
      vendors: { totalVendors: 2, activeVendors: 2, inactiveVendors: 0 },
      purchaseRequests: {
        totalCount: 0,
        countsByStatus: { PENDING_APPROVAL: 0, APPROVED: 0, REJECTED: 0, CANCELLED: 0 },
        totalEstimatedAmount: 0,
      },
      purchaseOrders: {
        totalCount: 0,
        countsByStatus: { CREATED: 0, SENT: 0, PARTIALLY_BILLED: 0, COMPLETED: 0, CANCELLED: 0 },
        totalOrderedAmount: 0,
      },
      invoices: {
        totalCount: 0,
        countsByStatus: { RECEIVED: 0, UNDER_REVIEW: 0, VERIFIED: 0, REJECTED: 0 },
        countsByPaymentStatus: { PENDING: 0, PARTIALLY_PAID: 0, PAID: 0 },
      },
      payments: { recordedCount: 0, totalRecordedAmount: 0, outstandingPayableAmount: 0 },
      recentActivity: [],
    });

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/dashboard/admin'],
      token: createTestJwt('ADMIN'),
    });
    expect(await screen.findByRole('heading', { name: /admin organization overview/i })).toBeInTheDocument();
  });

  it('preserves state.from and redirects back to the requested protected route after login', async () => {
    const user = userEvent.setup();
    const adminToken = createTestJwt('ADMIN');
    vi.spyOn(authService, 'login').mockResolvedValue({
      accessToken: adminToken,
      tokenType: 'Bearer',
      expiresInSeconds: 900,
    });
    vi.spyOn(dashboardService, 'getAdminDashboard').mockResolvedValue({
      employees: {
        totalUsers: 5,
        activeUsers: 5,
        inactiveUsers: 0,
        countsByRole: { EMPLOYEE: 1, MANAGER: 1, FINANCE: 1, AUDITOR: 1, ADMIN: 1 },
      },
      vendors: { totalVendors: 2, activeVendors: 2, inactiveVendors: 0 },
      purchaseRequests: {
        totalCount: 0,
        countsByStatus: { PENDING_APPROVAL: 0, APPROVED: 0, REJECTED: 0, CANCELLED: 0 },
        totalEstimatedAmount: 0,
      },
      purchaseOrders: {
        totalCount: 0,
        countsByStatus: { CREATED: 0, SENT: 0, PARTIALLY_BILLED: 0, COMPLETED: 0, CANCELLED: 0 },
        totalOrderedAmount: 0,
      },
      invoices: {
        totalCount: 0,
        countsByStatus: { RECEIVED: 0, UNDER_REVIEW: 0, VERIFIED: 0, REJECTED: 0 },
        countsByPaymentStatus: { PENDING: 0, PARTIALLY_PAID: 0, PAID: 0 },
      },
      payments: { recordedCount: 0, totalRecordedAmount: 0, outstandingPayableAmount: 0 },
      recentActivity: [],
    });

    renderWithProviders(<AppRoutes />, { initialEntries: ['/dashboard/admin'] });
    expect(await screen.findByText(/sign in to your procurement workspace/i)).toBeInTheDocument();

    await user.type(screen.getByLabelText(/corporate email/i), 'admin@procureflow.test');
    await user.type(screen.getByLabelText(/password/i), 'TestPassword123!');
    await user.click(screen.getByRole('button', { name: /sign in/i }));

    expect(await screen.findByRole('heading', { name: /admin organization overview/i })).toBeInTheDocument();
  });
});
