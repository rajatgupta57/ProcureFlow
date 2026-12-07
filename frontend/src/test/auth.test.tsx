import { act, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi, beforeEach } from 'vitest';
import { parseAuthUserFromJwt } from '../lib/jwt';
import { AppRoutes } from '../routes/AppRoutes';
import { ApiError } from '../services/apiClient';
import { authService } from '../services/authService';
import { dashboardService } from '../services/dashboardService';
import { createTestJwt, renderWithProviders } from './testUtils';

describe('Authentication', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('validates email and password before submitting login', async () => {
    const user = userEvent.setup();
    const loginSpy = vi.spyOn(authService, 'login');

    renderWithProviders(<AppRoutes />, { initialEntries: ['/login'] });

    await user.click(screen.getByRole('button', { name: /sign in/i }));
    expect(await screen.findByText('Email is required')).toBeInTheDocument();
    expect(screen.getByText('Password is required')).toBeInTheDocument();
    expect(loginSpy).not.toHaveBeenCalled();

    await user.type(screen.getByLabelText(/corporate email/i), 'not-an-email');
    await user.type(screen.getByLabelText(/password/i), 'password123');
    await user.click(screen.getByRole('button', { name: /sign in/i }));
    expect(await screen.findByText('Enter a valid corporate email address')).toBeInTheDocument();
    expect(loginSpy).not.toHaveBeenCalled();
  });

  it('logs in successfully, redirects to role dashboard, and supports logout', async () => {
    const user = userEvent.setup();
    const token = createTestJwt('FINANCE', { email: 'fin@procureflow.test' });
    vi.spyOn(authService, 'login').mockResolvedValue({
      accessToken: token,
      tokenType: 'Bearer',
      expiresInSeconds: 900,
    });
    vi.spyOn(dashboardService, 'getFinanceDashboard').mockResolvedValue({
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
      payments: {
        recordedCount: 0,
        totalRecordedAmount: 0,
        pendingInvoicesCount: 0,
        totalVerifiedInvoiceAmount: 0,
        outstandingPayableAmount: 0,
      },
      spendByVendor: [],
      recentPendingPayments: [],
    });

    renderWithProviders(<AppRoutes />, { initialEntries: ['/login'] });

    await user.type(screen.getByLabelText(/corporate email/i), 'fin@procureflow.test');
    await user.type(screen.getByLabelText(/password/i), 'secret-pass');
    await user.click(screen.getByRole('button', { name: /sign in/i }));

    expect(await screen.findByRole('heading', { name: /finance dashboard/i })).toBeInTheDocument();
    expect(sessionStorage.getItem('procureflow.accessToken')).toBe(token);

    await user.click(screen.getByRole('button', { name: /sign out/i }));
    expect(await screen.findByRole('heading', { name: /procureflow/i })).toBeInTheDocument();
    expect(sessionStorage.getItem('procureflow.accessToken')).toBeNull();
  });

  it('displays server error on failed login', async () => {
    const user = userEvent.setup();
    vi.spyOn(authService, 'login').mockRejectedValue(
      new ApiError(401, 'Unauthorized', 'Invalid email or password'),
    );

    renderWithProviders(<AppRoutes />, { initialEntries: ['/login'] });

    await user.type(screen.getByLabelText(/corporate email/i), 'fin@procureflow.test');
    await user.type(screen.getByLabelText(/password/i), 'wrong-pass');
    await user.click(screen.getByRole('button', { name: /sign in/i }));

    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent('Invalid email or password');
    });
  });

  it('resets loading state and shows timeout error when login request times out', async () => {
    const user = userEvent.setup();
    vi.spyOn(authService, 'login').mockRejectedValue(
      new ApiError(0, 'Request Timeout', 'The request timed out. The server may still be waking up—please try again.'),
    );

    renderWithProviders(<AppRoutes />, { initialEntries: ['/login'] });

    await user.type(screen.getByLabelText(/corporate email/i), 'admin@procureflow.test');
    await user.type(screen.getByLabelText(/password/i), 'test-password');
    await user.click(screen.getByRole('button', { name: /sign in/i }));

    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent(/timed out/i);
      expect(screen.getByRole('button', { name: /sign in/i })).toBeEnabled();
    });
  });

  it('rejects expired or malformed JWT tokens', () => {
    expect(parseAuthUserFromJwt('not.a.jwt')).toBeNull();
    const expired = createTestJwt('EMPLOYEE', { expOffsetSeconds: -60 });
    expect(parseAuthUserFromJwt(expired)).toBeNull();
    const valid = createTestJwt('AUDITOR', { expOffsetSeconds: 600 });
    expect(parseAuthUserFromJwt(valid)?.role).toBe('AUDITOR');
  });

  it('wakes backend once on login mount without sending credentials prematurely', async () => {
    let resolveHealth!: () => void;
    const healthSpy = vi.spyOn(authService, 'checkHealth').mockImplementation(
      () =>
        new Promise<void>((resolve) => {
          resolveHealth = resolve;
        }),
    );
    const loginSpy = vi.spyOn(authService, 'login');

    renderWithProviders(<AppRoutes />, { initialEntries: ['/login'] });

    expect(await screen.findByText('Connecting to server...')).toBeInTheDocument();
    expect(healthSpy).toHaveBeenCalledTimes(1);
    expect(loginSpy).not.toHaveBeenCalled();

    await act(async () => {
      resolveHealth();
    });

    expect(await screen.findByText('Server is ready.')).toBeInTheDocument();
    expect(healthSpy).toHaveBeenCalledTimes(1);
    expect(loginSpy).not.toHaveBeenCalled();
  });

  it('transitions to waking status when health check is slow without blocking input', async () => {
    vi.useFakeTimers();
    try {
      let resolveHealth!: () => void;
      vi.spyOn(authService, 'checkHealth').mockImplementation(
        () =>
          new Promise<void>((resolve) => {
            resolveHealth = resolve;
          }),
      );

      renderWithProviders(<AppRoutes />, { initialEntries: ['/login'] });

      expect(screen.getByText('Connecting to server...')).toBeInTheDocument();
      expect(screen.getByLabelText(/corporate email/i)).toBeEnabled();
      expect(screen.getByLabelText(/password/i)).toBeEnabled();

      await act(async () => {
        vi.advanceTimersByTime(2600);
      });

      expect(screen.getByText('Server is waking up. This may take a minute...')).toBeInTheDocument();

      await act(async () => {
        resolveHealth();
      });

      expect(screen.getByText('Server is ready.')).toBeInTheDocument();
    } finally {
      vi.useRealTimers();
    }
  });

  it('shows unavailable status on health timeout and allows manual retry', async () => {
    const user = userEvent.setup();
    const healthSpy = vi
      .spyOn(authService, 'checkHealth')
      .mockRejectedValueOnce(new ApiError(0, 'Request Timeout', 'The request timed out.'))
      .mockResolvedValueOnce(undefined);

    renderWithProviders(<AppRoutes />, { initialEntries: ['/login'] });

    expect(await screen.findByText('Server unavailable. Please retry.')).toBeInTheDocument();
    expect(healthSpy).toHaveBeenCalledTimes(1);

    await user.click(screen.getByRole('button', { name: /retry/i }));
    expect(await screen.findByText('Server is ready.')).toBeInTheDocument();
    expect(healthSpy).toHaveBeenCalledTimes(2);
  });

  it('redirects to login on sign out from unauthorized page and hides stale auth controls when logged out', async () => {
    const user = userEvent.setup();
    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/unauthorized'],
      token: createTestJwt('EMPLOYEE'),
    });

    expect(await screen.findByRole('heading', { name: /access restricted/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /go to my dashboard/i })).toHaveAttribute('href', '/dashboard/employee');

    await user.click(screen.getByRole('button', { name: /sign out/i }));

    expect(await screen.findByRole('button', { name: /sign in/i })).toBeInTheDocument();
    expect(sessionStorage.getItem('procureflow.accessToken')).toBeNull();
  });

  it('renders unauthenticated-safe link without sign out button on unauthorized page when logged out', async () => {
    renderWithProviders(<AppRoutes />, { initialEntries: ['/unauthorized'] });

    expect(await screen.findByRole('heading', { name: /access restricted/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /go to sign in/i })).toHaveAttribute('href', '/login');
    expect(screen.queryByRole('button', { name: /sign out/i })).not.toBeInTheDocument();
  });
});
