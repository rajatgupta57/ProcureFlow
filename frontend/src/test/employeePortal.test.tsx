import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AppRoutes } from '../routes/AppRoutes';
import { ApiError } from '../services/apiClient';
import { dashboardService } from '../services/dashboardService';
import { purchaseRequestService } from '../services/purchaseRequestService';
import type { PurchaseRequestResponse } from '../types/purchaseRequest';
import { createTestJwt, renderWithProviders } from './testUtils';

const sampleRequest = (overrides?: Partial<PurchaseRequestResponse>): PurchaseRequestResponse => ({
  id: 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
  requestNumber: 'PR-2026-000010',
  requestedById: '11111111-1111-1111-1111-111111111111',
  assignedManagerId: '22222222-2222-2222-2222-222222222222',
  vendorId: '33333333-3333-3333-3333-333333333333',
  title: 'Team Monitors',
  description: '27-inch displays for engineering',
  estimatedAmount: 40000,
  requiredDate: '2099-12-31',
  status: 'PENDING_APPROVAL',
  items: [
    {
      id: 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb',
      itemName: '4K Monitor',
      description: 'IPS panel',
      quantity: 2,
      estimatedUnitPrice: 20000,
      estimatedLineTotal: 40000,
    },
  ],
  createdAt: '2026-12-01T10:00:00Z',
  updatedAt: '2026-12-01T10:00:00Z',
  ...overrides,
});

describe('Employee Portal', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('lists purchase requests with pagination and handles empty state', async () => {
    const user = userEvent.setup();
    const listSpy = vi
      .spyOn(purchaseRequestService, 'list')
      .mockResolvedValueOnce({
        content: [sampleRequest()],
        page: 0,
        size: 10,
        totalElements: 11,
        totalPages: 2,
        last: false,
      })
      .mockResolvedValueOnce({
        content: [],
        page: 1,
        size: 10,
        totalElements: 11,
        totalPages: 2,
        last: true,
      });

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/employee/purchase-requests'],
      token: createTestJwt('EMPLOYEE'),
    });

    expect(await screen.findByText('PR-2026-000010')).toBeInTheDocument();
    expect(screen.getByText('Team Monitors')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /next/i }));
    await waitFor(() => expect(listSpy).toHaveBeenCalledWith('11111111-1111-1111-1111-111111111111', 1, 10));
    expect(await screen.findByText('No purchase requests yet')).toBeInTheDocument();
  });

  it('validates and submits a new purchase request with dynamic line items', async () => {
    const user = userEvent.setup();
    const created = sampleRequest();
    const listVendorsSpy = vi.spyOn(purchaseRequestService, 'listActiveVendors').mockResolvedValue([
      {
        id: '33333333-3333-3333-3333-333333333333',
        companyName: 'Acme Supplies',
        city: 'Bengaluru',
        state: 'Karnataka',
      },
    ]);
    const createSpy = vi.spyOn(purchaseRequestService, 'create').mockResolvedValue(created);
    vi.spyOn(purchaseRequestService, 'getById').mockResolvedValue(created);
    vi.spyOn(dashboardService, 'getEmployeeDashboard').mockResolvedValue({
      totalRequests: 1,
      countsByStatus: { PENDING_APPROVAL: 1, APPROVED: 0, REJECTED: 0, CANCELLED: 0 },
      totalEstimatedAmount: 40000,
      recentRequests: [],
      recentActivity: [],
    });

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/employee/purchase-requests/new'],
      token: createTestJwt('EMPLOYEE'),
    });

    await waitFor(() => expect(listVendorsSpy).toHaveBeenCalledTimes(1));
    expect(await screen.findByRole('option', { name: /Acme Supplies \(Bengaluru, Karnataka\)/i })).toBeInTheDocument();

    // Validation errors on empty submit
    await user.click(screen.getByRole('button', { name: /submit request/i }));
    expect(await screen.findByText('Title is required')).toBeInTheDocument();
    expect(screen.getByText('Select an active vendor')).toBeInTheDocument();
    expect(createSpy).not.toHaveBeenCalled();

    // Fill valid request
    await user.type(screen.getByLabelText(/^title$/i), 'Team Monitors');
    await user.selectOptions(screen.getByLabelText(/preferred vendor/i), '33333333-3333-3333-3333-333333333333');
    const dateInput = screen.getByLabelText(/required by date/i);
    await user.clear(dateInput);
    await user.type(dateInput, '2099-12-31');
    await user.type(screen.getByLabelText(/business justification/i), '27-inch displays for engineering');

    await user.type(screen.getByLabelText(/item name/i), '4K Monitor');
    const qtyInput = screen.getByLabelText(/quantity/i);
    await user.clear(qtyInput);
    await user.type(qtyInput, '2');
    const priceInput = screen.getByLabelText(/estimated unit price/i);
    await user.clear(priceInput);
    await user.type(priceInput, '20000');

    await user.click(screen.getByRole('button', { name: /submit request/i }));

    await waitFor(() => expect(createSpy).toHaveBeenCalledTimes(1));
    expect(await screen.findByText(/PR-2026-000010 submitted for approval/i)).toBeInTheDocument();
  });

  it('allows cancelling only when PENDING_APPROVAL and renders activity', async () => {
    const user = userEvent.setup();
    const pending = sampleRequest();
    const cancelled = sampleRequest({ status: 'CANCELLED' });

    vi.spyOn(purchaseRequestService, 'getById').mockResolvedValue(pending);
    const cancelSpy = vi.spyOn(purchaseRequestService, 'cancel').mockResolvedValue(cancelled);
    vi.spyOn(purchaseRequestService, 'getActivity').mockResolvedValue({
      items: [
        {
          id: 'evt-1',
          actorId: pending.requestedById,
          actorName: 'Asha Employee',
          action: 'PURCHASE_REQUEST_CREATED',
          entityType: 'PURCHASE_REQUEST',
          entityId: pending.id,
          occurredAt: '2026-12-01T10:00:00Z',
          details: '{"status":"PENDING_APPROVAL"}',
        },
      ],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
      last: true,
    });

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/employee/purchase-requests/${pending.id}`],
      token: createTestJwt('EMPLOYEE'),
    });

    expect(await screen.findByText('4K Monitor')).toBeInTheDocument();
    expect(screen.getByText('Purchase Request Created')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /cancel request/i }));
    await user.click(screen.getByRole('button', { name: /confirm cancel/i }));

    await waitFor(() => expect(cancelSpy).toHaveBeenCalledWith(pending.requestedById, pending.id));
    expect(await screen.findByText(/PR-2026-000010 was cancelled/i)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /cancel request/i })).not.toBeInTheDocument();
  });

  it('hides cancel button for non-pending requests and blocks non-employees', async () => {
    const approved = sampleRequest({ status: 'APPROVED' });
    vi.spyOn(purchaseRequestService, 'getById').mockResolvedValue(approved);
    vi.spyOn(purchaseRequestService, 'getActivity').mockResolvedValue({
      items: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0,
      last: true,
    });

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/employee/purchase-requests/${approved.id}`],
      token: createTestJwt('EMPLOYEE'),
    });

    expect(await screen.findByText('Team Monitors')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /cancel request/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /edit request/i })).not.toBeInTheDocument();

    sessionStorage.clear();
    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/employee/purchase-requests'],
      token: createTestJwt('FINANCE'),
    });
    expect(await screen.findByRole('heading', { name: /access restricted/i })).toBeInTheDocument();
  });

  it('renders error banner when create API fails', async () => {
    const user = userEvent.setup();
    vi.spyOn(purchaseRequestService, 'listActiveVendors').mockResolvedValue([
      {
        id: '33333333-3333-3333-3333-333333333333',
        companyName: 'Acme Supplies',
        city: null,
        state: null,
      },
    ]);
    vi.spyOn(purchaseRequestService, 'create').mockRejectedValue(
      new ApiError(400, 'Bad Request', 'Selected vendor is inactive'),
    );

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/employee/purchase-requests/new'],
      token: createTestJwt('EMPLOYEE'),
    });

    expect(await screen.findByRole('option', { name: 'Acme Supplies' })).toBeInTheDocument();
    await user.type(screen.getByLabelText(/^title$/i), 'Team Monitors');
    await user.selectOptions(screen.getByLabelText(/preferred vendor/i), '33333333-3333-3333-3333-333333333333');
    const dateInput = screen.getByLabelText(/required by date/i);
    await user.clear(dateInput);
    await user.type(dateInput, '2099-12-31');
    await user.type(screen.getByLabelText(/business justification/i), 'Need monitors');
    await user.type(screen.getByLabelText(/item name/i), '4K Monitor');

    await user.click(screen.getByRole('button', { name: /submit request/i }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Selected vendor is inactive');
  });

  it('displays secondary activity query error and supports retry on request details', async () => {
    const user = userEvent.setup();
    const req = sampleRequest();
    vi.spyOn(purchaseRequestService, 'getById').mockResolvedValue(req);
    const activitySpy = vi
      .spyOn(purchaseRequestService, 'getActivity')
      .mockRejectedValueOnce(new ApiError(500, 'Server Error', 'Activity feed unavailable'))
      .mockResolvedValueOnce({
        items: [
          {
            id: 'evt-retry-1',
            actorId: '11111111-1111-1111-1111-111111111111',
            actorName: 'Asha Employee',
            action: 'PURCHASE_REQUEST_CREATED',
            entityType: 'PURCHASE_REQUEST',
            entityId: req.id,
            occurredAt: '2026-12-01T10:00:00Z',
            details: '{"title":"Team Monitors"}',
          },
        ],
        page: 0,
        size: 20,
        totalElements: 1,
        totalPages: 1,
        last: true,
      });

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/employee/purchase-requests/${req.id}`],
      token: createTestJwt('EMPLOYEE'),
    });

    expect(await screen.findByText('Team Monitors')).toBeInTheDocument();
    expect(await screen.findByRole('alert')).toHaveTextContent('Activity feed unavailable');

    await user.click(screen.getByRole('button', { name: /retry/i }));
    await waitFor(() => expect(activitySpy).toHaveBeenCalledTimes(2));
    expect(await screen.findByText('Purchase Request Created')).toBeInTheDocument();
    expect(screen.getByText('Asha Employee')).toBeInTheDocument();
  });

  it('allows editing a PENDING_APPROVAL purchase request', async () => {
    const user = userEvent.setup();
    const pending = sampleRequest();
    vi.spyOn(purchaseRequestService, 'getById').mockResolvedValue(pending);
    vi.spyOn(purchaseRequestService, 'listActiveVendors').mockResolvedValue([
      {
        id: '33333333-3333-3333-3333-333333333333',
        companyName: 'Acme Supplies',
        city: 'Bengaluru',
        state: 'KA',
      },
    ]);
    const updateSpy = vi.spyOn(purchaseRequestService, 'update').mockResolvedValue({
      ...pending,
      title: 'Updated Monitors',
    });

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/employee/purchase-requests/${pending.id}/edit`],
      token: createTestJwt('EMPLOYEE'),
    });

    const titleInput = await screen.findByLabelText(/^title$/i);
    expect(titleInput).toHaveValue('Team Monitors');
    await user.clear(titleInput);
    await user.type(titleInput, 'Updated Monitors');
    await user.click(screen.getByRole('button', { name: /save changes/i }));

    await waitFor(() =>
      expect(updateSpy).toHaveBeenCalledWith(
        pending.requestedById,
        pending.id,
        expect.objectContaining({ title: 'Updated Monitors' }),
      ),
    );
  });

  it('renders vendor error retry and empty vendor list state on create request page', async () => {
    const user = userEvent.setup();
    const vendorsSpy = vi
      .spyOn(purchaseRequestService, 'listActiveVendors')
      .mockRejectedValueOnce(new ApiError(500, 'Server Error', 'Vendor lookup failed'))
      .mockResolvedValueOnce([]);

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/employee/purchase-requests/new'],
      token: createTestJwt('EMPLOYEE'),
    });

    expect(await screen.findByRole('alert')).toHaveTextContent('Vendor lookup failed');
    await user.click(screen.getByRole('button', { name: /retry/i }));
    await waitFor(() => expect(vendorsSpy).toHaveBeenCalledTimes(2));
    expect(await screen.findByText(/no active vendors available/i)).toBeInTheDocument();
  });
});
