import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AppRoutes } from '../routes/AppRoutes';
import { ApiError } from '../services/apiClient';
import { auditService } from '../services/auditService';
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

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/auditor/audit-events'],
      token: createTestJwt('AUDITOR'),
    });

    expect(await screen.findByText('Purchase Order Status Changed')).toBeInTheDocument();

    await user.selectOptions(screen.getByLabelText(/entity type/i), 'PURCHASE_ORDER');
    await user.selectOptions(screen.getByLabelText(/^action$/i), 'PURCHASE_ORDER_STATUS_CHANGED');
    await user.type(screen.getByLabelText(/actor id/i), event.actorId);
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
});
