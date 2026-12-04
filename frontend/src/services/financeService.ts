import { apiClient } from './apiClient';
import type { InvoiceStatus, PurchaseOrderStatus } from '../types/dashboard';
import type {
  DiscrepancyResponse,
  ExtractionResponse,
  InvoicePageResponse,
  InvoicePaymentSummary,
  InvoiceRequest,
  InvoiceResponse,
  PaymentPageResponse,
  PaymentRequest,
  PaymentResponse,
  PaymentStatus,
  PaymentStatusRequest,
  PurchaseOrderPageResponse,
  PurchaseOrderRequest,
  PurchaseOrderResponse,
  ResolutionRequest,
  VendorPageResponse,
  VendorResponse,
  VendorUploadLinkResponse,
  VendorUploadLinkStatus,
} from '../types/finance';
import type { VendorRequest } from '../types/admin';
import type {
  ProcurementPurchaseRequestFilters,
  PurchaseRequestPageResponse,
} from '../types/purchaseRequest';

export const financeService = {
  async listVendors(params?: { active?: boolean; search?: string }): Promise<VendorResponse[]> {
    const { data } = await apiClient.get<VendorResponse[]>('/api/v1/vendors', { params });
    return data;
  },

  async searchVendors(params: {
    active?: boolean;
    search?: string;
    page?: number;
    size?: number;
  }): Promise<VendorPageResponse> {
    const { data } = await apiClient.get<VendorPageResponse>('/api/v1/vendors/search', { params });
    return data;
  },

  async getVendor(id: string): Promise<VendorResponse> {
    const { data } = await apiClient.get<VendorResponse>(`/api/v1/vendors/${id}`);
    return data;
  },

  async createVendor(payload: VendorRequest): Promise<VendorResponse> {
    const { data } = await apiClient.post<VendorResponse>('/api/v1/vendors', payload);
    return data;
  },

  async updateVendor(id: string, payload: VendorRequest): Promise<VendorResponse> {
    const { data } = await apiClient.put<VendorResponse>(`/api/v1/vendors/${id}`, payload);
    return data;
  },

  async deactivateVendor(id: string): Promise<VendorResponse> {
    const { data } = await apiClient.patch<VendorResponse>(`/api/v1/vendors/${id}/deactivate`);
    return data;
  },

  async reactivateVendor(id: string): Promise<VendorResponse> {
    const { data } = await apiClient.patch<VendorResponse>(`/api/v1/vendors/${id}/reactivate`);
    return data;
  },

  async listPurchaseRequests(
    params: ProcurementPurchaseRequestFilters,
  ): Promise<PurchaseRequestPageResponse> {
    const { data } = await apiClient.get<PurchaseRequestPageResponse>('/api/v1/purchase-requests', {
      params,
    });
    return data;
  },

  async listPurchaseOrders(params: {
    status?: PurchaseOrderStatus;
    vendorId?: string;
    purchaseRequestId?: string;
    page?: number;
    size?: number;
  }): Promise<PurchaseOrderPageResponse> {
    const { data } = await apiClient.get<PurchaseOrderPageResponse>('/api/v1/purchase-orders', {
      params,
    });
    return data;
  },

  async getPurchaseOrder(id: string): Promise<PurchaseOrderResponse> {
    const { data } = await apiClient.get<PurchaseOrderResponse>(`/api/v1/purchase-orders/${id}`);
    return data;
  },

  async createPurchaseOrder(payload: PurchaseOrderRequest): Promise<PurchaseOrderResponse> {
    const { data } = await apiClient.post<PurchaseOrderResponse>('/api/v1/purchase-orders', payload);
    return data;
  },

  async updatePurchaseOrderStatus(
    id: string,
    status: PurchaseOrderStatus,
  ): Promise<PurchaseOrderResponse> {
    const { data } = await apiClient.patch<PurchaseOrderResponse>(
      `/api/v1/purchase-orders/${id}/status`,
      { status },
    );
    return data;
  },

  async getUploadLinkStatus(poId: string): Promise<VendorUploadLinkStatus> {
    const { data } = await apiClient.get<VendorUploadLinkStatus>(
      `/api/v1/purchase-orders/${poId}/vendor-upload-link`,
    );
    return data;
  },

  async generateUploadLink(poId: string): Promise<VendorUploadLinkResponse> {
    const { data } = await apiClient.post<VendorUploadLinkResponse>(
      `/api/v1/purchase-orders/${poId}/vendor-upload-link`,
    );
    return data;
  },

  async regenerateUploadLink(poId: string): Promise<VendorUploadLinkResponse> {
    const { data } = await apiClient.post<VendorUploadLinkResponse>(
      `/api/v1/purchase-orders/${poId}/vendor-upload-link/regenerate`,
    );
    return data;
  },

  async revokeUploadLink(poId: string): Promise<VendorUploadLinkStatus> {
    const { data } = await apiClient.post<VendorUploadLinkStatus>(
      `/api/v1/purchase-orders/${poId}/vendor-upload-link/revoke`,
    );
    return data;
  },

  async listInvoices(params: {
    purchaseOrderId?: string;
    vendorId?: string;
    status?: InvoiceStatus;
    page?: number;
    size?: number;
  }): Promise<InvoicePageResponse> {
    const { data } = await apiClient.get<InvoicePageResponse>('/api/v1/invoices', { params });
    return data;
  },

  async getInvoice(id: string): Promise<InvoiceResponse> {
    const { data } = await apiClient.get<InvoiceResponse>(`/api/v1/invoices/${id}`);
    return data;
  },

  async registerInvoice(invoice: InvoiceRequest, file: File): Promise<InvoiceResponse> {
    const formData = new FormData();
    formData.append('invoice', new Blob([JSON.stringify(invoice)], { type: 'application/json' }));
    formData.append('file', file);
    const { data } = await apiClient.post<InvoiceResponse>('/api/v1/invoices', formData);
    return data;
  },

  async downloadInvoicePdf(id: string): Promise<Blob> {
    const { data } = await apiClient.get<Blob>(`/api/v1/invoices/${id}/file`, {
      responseType: 'blob',
    });
    return data;
  },

  async updateInvoiceStatus(id: string, status: InvoiceStatus): Promise<InvoiceResponse> {
    const { data } = await apiClient.patch<InvoiceResponse>(`/api/v1/invoices/${id}/status`, null, {
      params: { status },
    });
    return data;
  },

  async triggerProcessing(invoiceId: string): Promise<ExtractionResponse> {
    const { data } = await apiClient.post<ExtractionResponse>(
      `/api/v1/invoices/${invoiceId}/processing`,
    );
    return data;
  },

  async getExtraction(invoiceId: string): Promise<ExtractionResponse> {
    const { data } = await apiClient.get<ExtractionResponse>(
      `/api/v1/invoices/${invoiceId}/extraction`,
    );
    return data;
  },

  async listDiscrepancies(invoiceId: string): Promise<DiscrepancyResponse[]> {
    const { data } = await apiClient.get<DiscrepancyResponse[]>(
      `/api/v1/invoices/${invoiceId}/discrepancies`,
    );
    return data;
  },

  async resolveDiscrepancy(
    discrepancyId: string,
    payload: ResolutionRequest,
  ): Promise<DiscrepancyResponse> {
    const { data } = await apiClient.patch<DiscrepancyResponse>(
      `/api/v1/invoices/discrepancies/${discrepancyId}/resolution`,
      payload,
    );
    return data;
  },

  async listPayments(params: {
    invoiceId?: string;
    vendorId?: string;
    status?: PaymentStatus;
    fromDate?: string;
    toDate?: string;
    page?: number;
    size?: number;
  }): Promise<PaymentPageResponse> {
    const { data } = await apiClient.get<PaymentPageResponse>('/api/v1/payments', { params });
    return data;
  },

  async getInvoicePaymentSummary(invoiceId: string): Promise<InvoicePaymentSummary> {
    const { data } = await apiClient.get<InvoicePaymentSummary>(
      `/api/v1/payments/invoices/${invoiceId}/summary`,
    );
    return data;
  },

  async getInvoicePaymentHistory(invoiceId: string): Promise<PaymentResponse[]> {
    const { data } = await apiClient.get<PaymentResponse[]>(
      `/api/v1/payments/invoices/${invoiceId}/history`,
    );
    return data;
  },

  async recordPayment(invoiceId: string, payload: PaymentRequest): Promise<PaymentResponse> {
    const { data } = await apiClient.post<PaymentResponse>(
      `/api/v1/payments/invoices/${invoiceId}`,
      payload,
    );
    return data;
  },

  async changePaymentStatus(
    paymentId: string,
    payload: PaymentStatusRequest,
  ): Promise<PaymentResponse> {
    const { data } = await apiClient.patch<PaymentResponse>(
      `/api/v1/payments/${paymentId}/status`,
      payload,
    );
    return data;
  },
};
