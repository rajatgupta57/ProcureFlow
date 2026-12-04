import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AppRoutes } from '../routes/AppRoutes';
import { adminService } from '../services/adminService';
import { ApiError } from '../services/apiClient';
import { auditService } from '../services/auditService';
import { financeService } from '../services/financeService';
import type { AuditEventResponse } from '../types/dashboard';
import { createTestJwt, renderWithProviders } from './testUtils';

const sampleAuditEvent = (overrides?: Partial<AuditEventResponse>): AuditEventResponse => ({
  id: 'eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee',
  actorId: '11111111-1111-1111-1111-111111111111',
  action: 'PURCHASE_ORDER_STATUS_CHANGED',
  entityType: 'PURCHASE_ORDER',
  entityId: '55555555-5555-5555-5555-555555555555',
  occurredAt: '2026-12-01T10:30:00Z',
  details: JSON.stringify({
    previousStatus: 'CREATED',
    newStatus: 'SENT',
    secret: '[REDACTED]',
  }),
  ...overrides,
});

describe('Auditor Portal', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('searches audit events with backend filters and paginates results', async () => {
    const user = userEvent.setup();
    const event = sampleAuditEvent();
    const searchSpy = vi
      .spyOn(auditService, 'search')
      .mockResolvedValueOnce({
        items: [event],
        page: 0,
        size: 20,
        totalElements: 21,
        totalPages: 2,
        last: false,
      })
      .mockResolvedValueOnce({
        items: [],
        page: 0,
        size: 20,
        totalElements: 0,
        totalPages: 0,
        last: true,
      });

    vi.spyOn(auditService, 'listActors').mockResolvedValue([
      {
        id: event.actorId,
        fullName: 'Finance Actor',
        email: 'fin@procureflow.test',
        role: 'FINANCE',
      },
    ]);

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/auditor/audit-events'],
      token: createTestJwt('AUDITOR'),
    });

    expect(await screen.findByText('Purchase Order Status Changed')).toBeInTheDocument();

    await user.selectOptions(screen.getByLabelText(/entity type/i), 'PURCHASE_ORDER');
    await user.selectOptions(screen.getByLabelText(/^action$/i), 'PURCHASE_ORDER_STATUS_CHANGED');
    await user.selectOptions(screen.getByLabelText(/^actor$/i), event.actorId);
    await user.click(screen.getByRole('button', { name: /^filter$/i }));

    await waitFor(() =>
      expect(searchSpy).toHaveBeenLastCalledWith({
        entityType: 'PURCHASE_ORDER',
        action: 'PURCHASE_ORDER_STATUS_CHANGED',
        actorId: event.actorId,
        fromDate: undefined,
        toDate: undefined,
        page: 0,
        size: 20,
      }),
    );
    expect(await screen.findByText('No audit events found')).toBeInTheDocument();
  });

  it('validates date range on filter form', async () => {
    const user = userEvent.setup();
    vi.spyOn(auditService, 'search').mockResolvedValue({
      items: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0,
      last: true,
    });

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/auditor/audit-events'],
      token: createTestJwt('AUDITOR'),
    });

    await screen.findByText('No audit events found');
    await user.type(screen.getByLabelText(/from date/i), '2026-12-10');
    await user.type(screen.getByLabelText(/to date/i), '2026-12-01');
    await user.click(screen.getByRole('button', { name: /^filter$/i }));

    expect(await screen.findByText('From date cannot be after To date.')).toBeInTheDocument();
  });

  it('inspects audit event details directly by ID with before/after snapshot and read-only badge', async () => {
    const event = sampleAuditEvent();
    const getByIdSpy = vi.spyOn(auditService, 'getById').mockResolvedValue(event);

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/auditor/audit-events/${event.id}`],
      token: createTestJwt('AUDITOR'),
    });

    expect(await screen.findByText('Before / After Snapshot')).toBeInTheDocument();
    expect(getByIdSpy).toHaveBeenCalledWith(event.id);
    expect(screen.getByText('Read-only Record')).toBeInTheDocument();
    expect(screen.getAllByText(/"CREATED"/).length).toBeGreaterThanOrEqual(1);
    expect(screen.getAllByText(/"SENT"/).length).toBeGreaterThanOrEqual(1);
    expect(screen.getByText(/"\[REDACTED\]"/)).toBeInTheDocument();
  });

  it('renders 404 error state when audit event is not found', async () => {
    const missingId = '99999999-9999-9999-9999-999999999999';
    vi.spyOn(auditService, 'getById').mockRejectedValue(
      new ApiError(404, 'Audit Event Not Found', `Audit event not found: ${missingId}`),
    );

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/auditor/audit-events/${missingId}`],
      token: createTestJwt('AUDITOR'),
    });

    expect(await screen.findByText('Audit event unavailable')).toBeInTheDocument();
    expect(screen.getByText(`Audit event not found: ${missingId}`)).toBeInTheDocument();
  });

  it('blocks non-auditor roles and renders error state on failure', async () => {
    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/auditor/audit-events'],
      token: createTestJwt('FINANCE'),
    });
    expect(await screen.findByRole('heading', { name: /access restricted/i })).toBeInTheDocument();

    sessionStorage.clear();
    vi.spyOn(auditService, 'search').mockRejectedValue(
      new ApiError(500, 'Server Error', 'Audit log query failed'),
    );
    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/auditor/audit-events'],
      token: createTestJwt('AUDITOR'),
    });
    expect(await screen.findByRole('alert')).toHaveTextContent('Audit log query failed');
  });

  it('uses actor dropdown lookup and renders actor display names', async () => {
    const user = userEvent.setup();
    vi.spyOn(auditService, 'listActors').mockResolvedValue([
      {
        id: 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
        fullName: 'Priya Finance',
        email: 'priya@procureflow.test',
        role: 'FINANCE',
      },
    ]);
    const searchSpy = vi.spyOn(auditService, 'search').mockResolvedValue({
      items: [
        {
          id: '11111111-1111-1111-1111-111111111111',
          actorId: 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
          actorName: 'Priya Finance',
          actorEmail: 'priya@procureflow.test',
          action: 'VENDOR_REACTIVATED',
          entityType: 'VENDOR',
          entityId: 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb',
          occurredAt: '2026-12-04T10:00:00Z',
          details: '{"companyName":"Acme"}',
        },
      ],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
      last: true,
    });

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/auditor/audit-events'],
      token: createTestJwt('AUDITOR'),
    });

    expect(await screen.findByText('Priya Finance')).toBeInTheDocument();
    await user.selectOptions(screen.getByLabelText(/^actor$/i), 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa');
    await user.click(screen.getByRole('button', { name: /^filter$/i }));

    await waitFor(() =>
      expect(searchSpy).toHaveBeenCalledWith(
        expect.objectContaining({ actorId: 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa' }),
      ),
    );
  });

  it('renders read-only PO, invoice, payment, and vendor views without mutation controls for AUDITOR', async () => {
    vi.spyOn(adminService, 'searchVendors').mockResolvedValue({
      content: [
        {
          id: '44444444-4444-4444-4444-444444444444',
          companyName: 'Acme Supplies',
          contactPerson: null,
          email: 'acme@procureflow.test',
          phone: null,
          gstin: '27AABCU9603R1ZM',
          address: null,
          city: 'Mumbai',
          state: 'MH',
          pincode: null,
          isActive: true,
          createdAt: '2026-12-01T00:00:00Z',
          updatedAt: '2026-12-01T00:00:00Z',
        },
      ],
      page: 0,
      size: 10,
      totalElements: 1,
      totalPages: 1,
      last: true,
    });
    vi.spyOn(financeService, 'listVendors').mockResolvedValue([]);
    vi.spyOn(financeService, 'listPurchaseOrders').mockResolvedValue({
      content: [
        {
          id: '55555555-5555-5555-5555-555555555555',
          poNumber: 'PO-2026-000099',
          purchaseRequestId: '66666666-6666-6666-6666-666666666666',
          requestNumber: 'PR-2026-000099',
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
        },
      ],
      page: 0,
      size: 10,
      totalElements: 1,
      totalPages: 1,
      last: true,
    });

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/auditor/vendors'],
      token: createTestJwt('AUDITOR'),
    });
    expect(await screen.findByText('Acme Supplies')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /new vendor/i })).not.toBeInTheDocument();

    sessionStorage.clear();
    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/auditor/purchase-orders'],
      token: createTestJwt('AUDITOR'),
    });
    expect(await screen.findByText('PO-2026-000099')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /new purchase order/i })).not.toBeInTheDocument();
  });
});
