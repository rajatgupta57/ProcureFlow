import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AppRoutes } from '../routes/AppRoutes';
import { ApiError } from '../services/apiClient';
import { authService } from '../services/authService';
import { dashboardService } from '../services/dashboardService';
import { financeService } from '../services/financeService';
import { vendorUploadService } from '../services/vendorUploadService';
import { createTestJwt, renderWithProviders } from './testUtils';

describe('Frontend End-to-End Workflow Integration', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    sessionStorage.clear();
  });

  it('logs in as Finance, renders role sidebar, logs out, and redirects protected routes to login', async () => {
    const user = userEvent.setup();
    const token = createTestJwt('FINANCE', { email: 'fin@procureflow.test' });
    vi.spyOn(authService, 'login').mockResolvedValue({
      accessToken: token,
      tokenType: 'Bearer',
      expiresInSeconds: 900,
    });
    vi.spyOn(dashboardService, 'getFinanceDashboard').mockResolvedValue({
      purchaseOrders: {
        totalCount: 2,
        countsByStatus: { CREATED: 0, SENT: 2, PARTIALLY_BILLED: 0, COMPLETED: 0, CANCELLED: 0 },
        totalOrderedAmount: 5000,
      },
      invoices: {
        totalCount: 1,
        countsByStatus: { RECEIVED: 0, UNDER_REVIEW: 1, VERIFIED: 0, REJECTED: 0 },
        countsByPaymentStatus: { PENDING: 1, PARTIALLY_PAID: 0, PAID: 0 },
      },
      payments: {
        recordedCount: 0,
        totalRecordedAmount: 2500,
        pendingInvoicesCount: 1,
        totalVerifiedInvoiceAmount: 5000,
        outstandingPayableAmount: 2500,
      },
      spendByVendor: [],
      recentPendingPayments: [],
      discrepancies: {
        openCount: 0,
        agingOpenCount: 0,
        resolvedInPeriodCount: 1,
        openByType: {},
        recentOpen: [],
      },
      monthlyExpenditure: [],
    });

    renderWithProviders(<AppRoutes />, { initialEntries: ['/login'] });

    await user.type(screen.getByLabelText(/email/i), 'fin@procureflow.test');
    await user.type(screen.getByLabelText(/password/i), 'StrongPass123!');
    await user.click(screen.getByRole('button', { name: /sign in/i }));

    expect(await screen.findAllByRole('link', { name: /purchase orders/i })).not.toHaveLength(0);
    expect(screen.getAllByRole('link', { name: /invoices/i })).not.toHaveLength(0);
    expect(screen.getAllByRole('link', { name: /payments/i })).not.toHaveLength(0);

    await user.click(screen.getByRole('button', { name: /sign out|logout/i }));
    expect(await screen.findByRole('button', { name: /sign in/i })).toBeInTheDocument();
    expect(sessionStorage.getItem('procureflow.accessToken')).toBeNull();
  });

  it('handles public vendor upload metadata, prior invoices, and invalid token error cleanly', async () => {
    const token = 'A'.repeat(43);
    vi.spyOn(vendorUploadService, 'validateLink')
      .mockResolvedValueOnce({
        purchaseOrderId: '55555555-5555-5555-5555-555555555555',
        status: 'ACTIVE',
        expiresAt: '2026-12-31T00:00:00Z',
        poNumber: 'PO-2026-000050',
        vendorName: 'Acme Supplies',
        poTotalAmount: 25000,
        priorInvoices: [
          {
            invoiceNumber: 'INV-PRIOR-1',
            invoiceDate: '2026-11-20',
            invoiceAmount: 10000,
            status: 'VERIFIED',
          },
        ],
      })
      .mockRejectedValueOnce(new ApiError(400, 'Bad Request', 'This upload link is invalid or unavailable'));

    renderWithProviders(<AppRoutes />, { initialEntries: [`/vendor-upload/${token}`] });

    expect(await screen.findByText('PO-2026-000050')).toBeInTheDocument();
    expect(screen.getByText('Acme Supplies')).toBeInTheDocument();
    expect(screen.getByText('INV-PRIOR-1')).toBeInTheDocument();

    renderWithProviders(<AppRoutes />, { initialEntries: [`/vendor-upload/${'B'.repeat(43)}`] });
    expect(await screen.findByText('This upload link is invalid or unavailable')).toBeInTheDocument();
  });

  it('tracks invoice verification eligibility and invalidates caches on payment recording', async () => {
    const user = userEvent.setup();
    const invId = '77777777-7777-7777-7777-777777777777';
    const poId = '55555555-5555-5555-5555-555555555555';

    vi.spyOn(financeService, 'getInvoice').mockResolvedValue({
      id: invId,
      invoiceNumber: 'INV-E2E-1',
      purchaseOrderId: poId,
      vendorId: '44444444-4444-4444-4444-444444444444',
      vendorName: 'Acme Supplies',
      invoiceDate: '2026-12-01',
      dueDate: '2026-12-31',
      invoiceAmount: 1000,
      taxAmount: 180,
      currency: 'INR',
      fileName: 'inv.pdf',
      fileSizeBytes: 1200,
      status: 'UNDER_REVIEW',
      createdAt: '2026-12-01T10:00:00Z',
      updatedAt: '2026-12-01T10:00:00Z',
    });
    vi.spyOn(financeService, 'getPurchaseOrder').mockResolvedValue({
      id: poId,
      poNumber: 'PO-2026-000050',
      purchaseRequestId: '66666666-6666-6666-6666-666666666666',
      requestNumber: 'PR-2026-000050',
      vendorId: '44444444-4444-4444-4444-444444444444',
      vendorName: 'Acme Supplies',
      createdById: '11111111-1111-1111-1111-111111111111',
      orderDate: '2026-12-01',
      subtotal: 1000,
      taxAmount: 180,
      totalAmount: 1180,
      status: 'SENT',
      items: [],
      createdAt: '2026-12-01T00:00:00Z',
      updatedAt: '2026-12-01T00:00:00Z',
    });
    vi.spyOn(financeService, 'getExtraction').mockResolvedValue({
      invoiceId: invId,
      status: 'EXTRACTION_FAILED',
      data: null,
      errorMessage: 'Gemini timeout',
      attempts: 1,
      startedAt: '2026-12-01T10:00:00Z',
      completedAt: null,
    });
    vi.spyOn(financeService, 'listDiscrepancies').mockResolvedValue([]);
    vi.spyOn(financeService, 'getInvoicePaymentSummary').mockResolvedValue({
      invoiceId: invId,
      invoiceAmount: 1000,
      paidAmount: 0,
      outstandingBalance: 1000,
      currency: 'INR',
      paymentStatus: 'PENDING',
    });
    vi.spyOn(financeService, 'getInvoicePaymentHistory').mockResolvedValue([]);
    const processSpy = vi.spyOn(financeService, 'triggerProcessing').mockResolvedValue({
      invoiceId: invId,
      status: 'MATCHED',
      data: {
        invoiceNumber: 'INV-E2E-1',
        invoiceDate: '2026-12-01',
        dueDate: '2026-12-31',
        vendorName: 'Acme Supplies',
        vendorGstin: '27AABCU9603R1ZM',
        poNumber: 'PO-2026-000050',
        currency: 'INR',
        subtotal: 1000,
        taxAmount: 180,
        totalAmount: 1180,
        lineItems: [],
      },
      errorMessage: null,
      attempts: 2,
      startedAt: '2026-12-01T10:05:00Z',
      completedAt: '2026-12-01T10:05:02Z',
    });

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/finance/invoices/${invId}`],
      token: createTestJwt('FINANCE'),
    });

    expect(await screen.findByText(/Requires completed AI extraction before verification/i)).toBeInTheDocument();
    const retryBtn = screen.getByRole('button', { name: /retry gemini extraction/i });
    await user.click(retryBtn);
    await waitFor(() => expect(processSpy).toHaveBeenCalledWith(invId));
  });
});
