import { apiClient } from './apiClient';
import type {
  ApprovalDecisionPageResponse,
  ApprovalDecisionRequest,
  ApprovalDecisionResponse,
} from '../types/managerApproval';
import type { PurchaseRequestPageResponse, PurchaseRequestResponse } from '../types/purchaseRequest';

export const managerApprovalService = {
  async listPending(managerId: string, page = 0, size = 10): Promise<PurchaseRequestPageResponse> {
    const { data } = await apiClient.get<PurchaseRequestPageResponse>(
      `/api/v1/managers/${managerId}/approvals`,
      { params: { page, size } },
    );
    return data;
  },

  async getPending(managerId: string, requestId: string): Promise<PurchaseRequestResponse> {
    const { data } = await apiClient.get<PurchaseRequestResponse>(
      `/api/v1/managers/${managerId}/approvals/${requestId}`,
    );
    return data;
  },

  async approve(
    managerId: string,
    requestId: string,
    remarks?: string,
  ): Promise<ApprovalDecisionResponse> {
    const trimmed = remarks?.trim();
    const { data } = await apiClient.post<ApprovalDecisionResponse>(
      `/api/v1/managers/${managerId}/approvals/${requestId}/approve`,
      trimmed ? { reason: trimmed } : undefined,
    );
    return data;
  },

  async reject(
    managerId: string,
    requestId: string,
    payload: ApprovalDecisionRequest,
  ): Promise<ApprovalDecisionResponse> {
    const { data } = await apiClient.post<ApprovalDecisionResponse>(
      `/api/v1/managers/${managerId}/approvals/${requestId}/reject`,
      payload,
    );
    return data;
  },

  async history(managerId: string, page = 0, size = 10): Promise<ApprovalDecisionPageResponse> {
    const { data } = await apiClient.get<ApprovalDecisionPageResponse>(
      `/api/v1/managers/${managerId}/approval-history`,
      { params: { page, size } },
    );
    return data;
  },
};
