import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AppRoutes } from '../routes/AppRoutes';
import { ApiError } from '../services/apiClient';
import { managerApprovalService } from '../services/managerApprovalService';
import type { ApprovalDecisionResponse } from '../types/managerApproval';
import type { PurchaseRequestResponse } from '../types/purchaseRequest';
import { createTestJwt, renderWithProviders } from './testUtils';

const samplePendingRequest = (overrides?: Partial<PurchaseRequestResponse>): PurchaseRequestResponse => ({
  id: 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
  requestNumber: 'PR-2026-000021',
  requestedById: '33333333-3333-3333-3333-333333333333',
  assignedManagerId: '11111111-1111-1111-1111-111111111111',
  vendorId: '44444444-4444-4444-4444-444444444444',
  title: 'Cloud Workstations',
  description: 'Workstations for new hires',
  estimatedAmount: 90000,
  requiredDate: '2099-12-31',
  status: 'PENDING_APPROVAL',
  items: [
    {
      id: 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb',
      itemName: 'Workstation',
      description: '32GB RAM',
      quantity: 2,
      estimatedUnitPrice: 45000,
      estimatedLineTotal: 90000,
    },
  ],
  createdAt: '2026-12-01T10:00:00Z',
  updatedAt: '2026-12-01T10:00:00Z',
  ...overrides,
});

const sampleDecision = (overrides?: Partial<ApprovalDecisionResponse>): ApprovalDecisionResponse => ({
  id: 'dddddddd-dddd-dddd-dddd-dddddddddddd',
  purchaseRequestId: 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
  requestNumber: 'PR-2026-000021',
  managerId: '11111111-1111-1111-1111-111111111111',
  decision: 'APPROVED',
  reason: null,
  decidedAt: '2026-12-01T11:00:00Z',
  ...overrides,
});

describe('Manager Portal', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('renders pending approvals queue and empty state', async () => {
    vi.spyOn(managerApprovalService, 'listPending').mockResolvedValue({
      content: [samplePendingRequest()],
      page: 0,
      size: 10,
      totalElements: 1,
      totalPages: 1,
      last: true,
    });

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/manager/approvals'],
      token: createTestJwt('MANAGER'),
    });

    expect(await screen.findByText('PR-2026-000021')).toBeInTheDocument();
    expect(screen.getByText('Cloud Workstations')).toBeInTheDocument();
  });

  it('approves a pending request after confirmation dialog', async () => {
    const user = userEvent.setup();
    const pending = samplePendingRequest();
    vi.spyOn(managerApprovalService, 'getPending').mockResolvedValue(pending);
    const approveSpy = vi.spyOn(managerApprovalService, 'approve').mockResolvedValue(sampleDecision());
    vi.spyOn(managerApprovalService, 'listPending').mockResolvedValue({
      content: [],
      page: 0,
      size: 10,
      totalElements: 0,
      totalPages: 0,
      last: true,
    });

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/manager/approvals/${pending.id}`],
      token: createTestJwt('MANAGER'),
    });

    expect(await screen.findByText('Workstation')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /^approve$/i }));
    expect(screen.getByRole('dialog')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /confirm approve/i }));

    await waitFor(() => expect(approveSpy).toHaveBeenCalledWith(pending.assignedManagerId, pending.id, undefined));
    expect(await screen.findByText(/Request PR-2026-000021 approved/i)).toBeInTheDocument();
  });

  it('submits optional approval remarks when provided in approve dialog', async () => {
    const user = userEvent.setup();
    const pending = samplePendingRequest();
    vi.spyOn(managerApprovalService, 'getPending').mockResolvedValue(pending);
    const approveSpy = vi.spyOn(managerApprovalService, 'approve').mockResolvedValue(sampleDecision());
    vi.spyOn(managerApprovalService, 'history').mockResolvedValue({
      content: [],
      page: 0,
      size: 10,
      totalElements: 0,
      totalPages: 0,
      last: true,
    });

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/manager/approvals/${pending.id}`],
      token: createTestJwt('MANAGER'),
    });

    expect(await screen.findByText('Workstation')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /^approve$/i }));
    await user.type(screen.getByLabelText(/approval remarks/i), 'Approved for Q4 onboarding');
    await user.click(screen.getByRole('button', { name: /confirm approve/i }));

    await waitFor(() =>
      expect(approveSpy).toHaveBeenCalledWith(
        pending.assignedManagerId,
        pending.id,
        'Approved for Q4 onboarding',
      ),
    );
  });

  it('requires rejection reason and submits rejection decision', async () => {
    const user = userEvent.setup();
    const pending = samplePendingRequest();
    vi.spyOn(managerApprovalService, 'getPending').mockResolvedValue(pending);
    const rejectSpy = vi
      .spyOn(managerApprovalService, 'reject')
      .mockResolvedValue(sampleDecision({ decision: 'REJECTED', reason: 'Exceeds Q4 budget' }));
    vi.spyOn(managerApprovalService, 'listPending').mockResolvedValue({
      content: [],
      page: 0,
      size: 10,
      totalElements: 0,
      totalPages: 0,
      last: true,
    });

    renderWithProviders(<AppRoutes />, {
      initialEntries: [`/manager/approvals/${pending.id}`],
      token: createTestJwt('MANAGER'),
    });

    expect(await screen.findByText('Cloud Workstations')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /^reject$/i }));
    await user.click(screen.getByRole('button', { name: /confirm reject/i }));

    expect(await screen.findByText('A rejection reason is required')).toBeInTheDocument();
    expect(rejectSpy).not.toHaveBeenCalled();

    await user.type(screen.getByLabelText(/rejection reason/i), 'Exceeds Q4 budget');
    await user.click(screen.getByRole('button', { name: /confirm reject/i }));

    await waitFor(() =>
      expect(rejectSpy).toHaveBeenCalledWith(pending.assignedManagerId, pending.id, {
        reason: 'Exceeds Q4 budget',
      }),
    );
    expect(await screen.findByText(/Request PR-2026-000021 rejected/i)).toBeInTheDocument();
  });

  it('displays approval history and handles API errors', async () => {
    vi.spyOn(managerApprovalService, 'history').mockResolvedValue({
      content: [sampleDecision({ decision: 'REJECTED', reason: 'Duplicate request' })],
      page: 0,
      size: 10,
      totalElements: 1,
      totalPages: 1,
      last: true,
    });

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/manager/history'],
      token: createTestJwt('MANAGER'),
    });

    expect(await screen.findByText('PR-2026-000021')).toBeInTheDocument();
    expect(screen.getByText('Duplicate request')).toBeInTheDocument();

    sessionStorage.clear();
    vi.spyOn(managerApprovalService, 'listPending').mockRejectedValue(
      new ApiError(500, 'Server Error', 'Approval queue unavailable'),
    );

    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/manager/approvals'],
      token: createTestJwt('MANAGER'),
    });
    expect(await screen.findByRole('alert')).toHaveTextContent('Approval queue unavailable');
  });

  it('blocks non-manager roles from manager approval routes', async () => {
    renderWithProviders(<AppRoutes />, {
      initialEntries: ['/manager/approvals'],
      token: createTestJwt('EMPLOYEE'),
    });
    expect(await screen.findByRole('heading', { name: /access restricted/i })).toBeInTheDocument();
  });
});
