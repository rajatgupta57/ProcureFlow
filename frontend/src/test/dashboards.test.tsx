import { screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { EmployeeDashboardPage } from '../features/employee/EmployeeDashboardPage';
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
});
