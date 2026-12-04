import { apiClient } from './apiClient';
import type { AuditEventPageResponse } from '../types/audit';
import type {
  PurchaseRequestPageResponse,
  PurchaseRequestRequest,
  PurchaseRequestResponse,
  VendorSummaryResponse,
} from '../types/purchaseRequest';

export const purchaseRequestService = {
  async listActiveVendors(): Promise<VendorSummaryResponse[]> {
    const { data } = await apiClient.get<VendorSummaryResponse[]>('/api/v1/vendors/active');
    return data;
  },

  async list(employeeId: string, page = 0, size = 10): Promise<PurchaseRequestPageResponse> {
    const { data } = await apiClient.get<PurchaseRequestPageResponse>(
      `/api/v1/employees/${employeeId}/purchase-requests`,
      { params: { page, size } },
    );
    return data;
  },

  async getById(employeeId: string, requestId: string): Promise<PurchaseRequestResponse> {
    const { data } = await apiClient.get<PurchaseRequestResponse>(
      `/api/v1/employees/${employeeId}/purchase-requests/${requestId}`,
    );
    return data;
  },

  async create(employeeId: string, payload: PurchaseRequestRequest): Promise<PurchaseRequestResponse> {
    const { data } = await apiClient.post<PurchaseRequestResponse>(
      `/api/v1/employees/${employeeId}/purchase-requests`,
      payload,
    );
    return data;
  },

  async update(
    employeeId: string,
    requestId: string,
    payload: PurchaseRequestRequest,
  ): Promise<PurchaseRequestResponse> {
    const { data } = await apiClient.put<PurchaseRequestResponse>(
      `/api/v1/employees/${employeeId}/purchase-requests/${requestId}`,
      payload,
    );
    return data;
  },

  async getActivity(
    employeeId: string,
    requestId: string,
    page = 0,
    size = 20,
  ): Promise<AuditEventPageResponse> {
    const { data } = await apiClient.get<AuditEventPageResponse>(
      `/api/v1/employees/${employeeId}/purchase-requests/${requestId}/activity`,
      { params: { page, size } },
    );
    return data;
  },

  async cancel(employeeId: string, requestId: string): Promise<PurchaseRequestResponse> {
    const { data } = await apiClient.patch<PurchaseRequestResponse>(
      `/api/v1/employees/${employeeId}/purchase-requests/${requestId}/cancel`,
    );
    return data;
  },
};
