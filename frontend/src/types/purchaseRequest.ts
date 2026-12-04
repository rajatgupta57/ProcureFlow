import type { PurchaseRequestStatus } from './dashboard';

export interface PurchaseRequestItemRequest {
  itemName: string;
  description?: string;
  quantity: number;
  estimatedUnitPrice: number;
}

export interface PurchaseRequestRequest {
  title: string;
  description: string;
  requiredDate: string;
  vendorId: string;
  items: PurchaseRequestItemRequest[];
}

export interface PurchaseRequestItemResponse {
  id: string;
  itemName: string;
  description: string | null;
  quantity: number;
  estimatedUnitPrice: number;
  estimatedLineTotal: number;
}

export interface PurchaseRequestResponse {
  id: string;
  requestNumber: string;
  requestedById: string;
  requestedByName?: string | null;
  assignedManagerId: string;
  assignedManagerName?: string | null;
  vendorId: string;
  vendorName?: string | null;
  title: string;
  description: string;
  estimatedAmount: number;
  requiredDate: string;
  status: PurchaseRequestStatus;
  items: PurchaseRequestItemResponse[];
  createdAt: string;
  updatedAt: string;
}

export interface PurchaseRequestPageResponse {
  content: PurchaseRequestResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
}

export interface VendorSummaryResponse {
  id: string;
  companyName: string;
  city: string | null;
  state: string | null;
}

export interface ProcurementPurchaseRequestFilters {
  status?: PurchaseRequestStatus;
  vendorId?: string;
  unconvertedOnly?: boolean;
  page?: number;
  size?: number;
}
