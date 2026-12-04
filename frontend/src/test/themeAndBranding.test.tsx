import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AppRoutes } from '../routes/AppRoutes';
import { dashboardService } from '../services/dashboardService';
import { vendorUploadService } from '../services/vendorUploadService';
import { THEME_STORAGE_KEY } from '../features/theme/ThemeContext';
import { createTestJwt, renderWithProviders } from './testUtils';

describe('Theme System & ProcureFlow Branding', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    localStorage.clear();
    sessionStorage.clear();
    document.documentElement.classList.remove('dark');
    document.documentElement.dataset.theme = 'light';
  });

  it('toggles between light and dark themes, persists to localStorage, and switches BrandLogo SVG', async () => {
    const user = userEvent.setup();
    renderWithProviders(<AppRoutes />, { initialEntries: ['/login'] });

    const logo = screen.getByRole('img', { name: 'ProcureFlow' });
    expect(logo).toHaveAttribute('src', '/branding/procureflow-logo-light.svg');
    expect(document.documentElement.classList.contains('dark')).toBe(false);

    const toggle = screen.getByRole('button', { name: /switch to dark mode/i });
    await user.click(toggle);

    expect(document.documentElement.classList.contains('dark')).toBe(true);
    expect(document.documentElement.dataset.theme).toBe('dark');
    expect(localStorage.getItem(THEME_STORAGE_KEY)).toBe('dark');
    expect(screen.getByRole('img', { name: 'ProcureFlow' })).toHaveAttribute(
      'src',
      '/branding/procureflow-logo-dark.svg',
    );

    await user.click(screen.getByRole('button', { name: /switch to light mode/i }));
    expect(document.documentElement.classList.contains('dark')).toBe(false);
    expect(localStorage.getItem(THEME_STORAGE_KEY)).toBe('light');
  });

  it('handles invalid stored theme safely and persists dark mode across portals and sidebar collapse', async () => {
    const user = userEvent.setup();
    localStorage.setItem(THEME_STORAGE_KEY, 'invalid-theme-value');
    vi.spyOn(dashboardService, 'getEmployeeDashboard').mockResolvedValue({
      totalRequests: 0,
      countsByStatus: { PENDING_APPROVAL: 0, APPROVED: 0, REJECTED: 0, CANCELLED: 0 },
      totalEstimatedAmount: 0,
      recentRequests: [],
      recentActivity: [],
    });

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/dashboard/employee'],
      token: createTestJwt('EMPLOYEE'),
    });

    expect(await screen.findByText(/employee workspace/i)).toBeInTheDocument();
    expect(document.documentElement.classList.contains('dark')).toBe(false);

    await user.click(screen.getByRole('button', { name: /switch to dark mode/i }));
    expect(document.documentElement.classList.contains('dark')).toBe(true);

    // Collapse sidebar -> switches to icon-only mark
    await user.click(screen.getByRole('button', { name: /collapse sidebar/i }));
    const logos = screen.getAllByRole('img', { name: 'ProcureFlow' });
    expect(logos.some((img) => img.getAttribute('src') === '/branding/procureflow-icon.svg')).toBe(true);

    // Sign out -> dark mode persists on login screen
    await user.click(screen.getByRole('button', { name: /sign out/i }));
    expect(await screen.findByRole('button', { name: /sign in/i })).toBeInTheDocument();
    expect(document.documentElement.classList.contains('dark')).toBe(true);
    expect(localStorage.getItem(THEME_STORAGE_KEY)).toBe('dark');
  });

  it('renders branding and theme toggle on public vendor upload portal', async () => {
    localStorage.setItem(THEME_STORAGE_KEY, 'dark');
    vi.spyOn(vendorUploadService, 'validateLink').mockResolvedValue({
      purchaseOrderId: '55555555-5555-5555-5555-555555555555',
      status: 'ACTIVE',
      expiresAt: '2026-12-31T00:00:00Z',
      poNumber: 'PO-2026-000100',
      vendorName: 'Acme Supplies',
      poTotalAmount: 10000,
      priorInvoices: [],
    });

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/vendor-upload/${'A'.repeat(43)}`],
    });

    expect(await screen.findByText('PO-2026-000100')).toBeInTheDocument();
    expect(screen.getByRole('img', { name: 'ProcureFlow' })).toHaveAttribute(
      'src',
      '/branding/procureflow-logo-dark.svg',
    );
    expect(screen.getByRole('button', { name: /switch to light mode/i })).toBeInTheDocument();
  });
});
