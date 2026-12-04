import type { InvoicePaymentStatus, InvoiceStatus, PurchaseOrderStatus } from './dashboard';

export interface VendorResponse {
  id: string;
  companyName: string;
  contactPerson: string | null;
  email: string;
  phone: string | null;
  gstin: string | null;
  address: string | null;
  city: string | null;
  state: string | null;
  pincode: string | null;
  isActive: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface VendorPageResponse {
  content: VendorResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
}

export interface PurchaseOrderItemRequest {
  purchaseRequestItemId: string;
  unitPrice: number;
  taxRate: number;
}

export interface PurchaseOrderRequest {
  purchaseRequestId: string;
  vendorId: string;
  orderDate: string;
  items: PurchaseOrderItemRequest[];
  replacesPurchaseOrderId?: string;
}

export interface PurchaseOrderItemResponse {
  id: string;
  itemName: string;
  description: string | null;
  quantity: number;
  unitPrice: number;
  taxRate: number;
  taxAmount: number;
  lineTotal: number;
}

export interface PurchaseOrderResponse {
  id: string;
  poNumber: string;
  purchaseRequestId: string;
  requestNumber: string;
  vendorId: string;
  vendorName: string;
  createdById: string;
  orderDate: string;
  subtotal: number;
  taxAmount: number;
  totalAmount: number;
  status: PurchaseOrderStatus;
  items: PurchaseOrderItemResponse[];
  createdAt: string;
  updatedAt: string;
  replacesPurchaseOrderId?: string | null;
  replacesPoNumber?: string | null;
  replacedByPurchaseOrderId?: string | null;
  replacedByPoNumber?: string | null;
}

export interface PurchaseOrderPageResponse {
  content: PurchaseOrderResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
}

export interface VendorUploadLinkResponse {
  purchaseOrderId: string;
  status: string;
  expiresAt: string;
  uploadUrl: string;
}

export interface VendorSubmittedInvoiceSummary {
  invoiceNumber: string;
  invoiceDate: string;
  invoiceAmount: number;
  status: InvoiceStatus;
}

export interface VendorUploadLinkStatus {
  purchaseOrderId: string;
  status: string;
  expiresAt: string | null;
  poNumber?: string | null;
  vendorName?: string | null;
  poTotalAmount?: number | null;
  priorInvoices?: VendorSubmittedInvoiceSummary[];
}

export interface InvoiceRequest {
  invoiceNumber: string;
  purchaseOrderId: string;
  invoiceDate: string;
  dueDate?: string;
  invoiceAmount: number;
  taxAmount?: number;
}

export interface InvoiceResponse {
  id: string;
  invoiceNumber: string;
  purchaseOrderId: string;
  vendorId: string;
  vendorName: string;
  invoiceDate: string;
  dueDate: string | null;
  invoiceAmount: number;
  taxAmount: number | null;
  currency: string;
  fileName: string;
  fileSizeBytes: number;
  status: InvoiceStatus;
  createdAt: string;
  updatedAt: string;
}

export interface InvoicePageResponse {
  content: InvoiceResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
}

export type ExtractionStatus =
  | 'PENDING_EXTRACTION'
  | 'PROCESSING'
  | 'EXTRACTION_FAILED'
  | 'EXTRACTED'
  | 'MATCHED'
  | 'DISCREPANCY_FOUND'
  | 'RESOLVED';

export interface InvoiceExtractionLineItem {
  description: string | null;
  quantity: number | null;
  unitPrice: number | null;
  taxRate: number | null;
  lineTotal: number | null;
}

export interface InvoiceExtractionData {
  invoiceNumber: string | null;
  invoiceDate: string | null;
  dueDate: string | null;
  vendorName: string | null;
  vendorGstin: string | null;
  poNumber: string | null;
  currency: string | null;
  subtotal: number | null;
  taxAmount: number | null;
  totalAmount: number | null;
  lineItems: InvoiceExtractionLineItem[];
}

export interface ExtractionResponse {
  invoiceId: string;
  status: ExtractionStatus;
  data: InvoiceExtractionData | null;
  errorMessage: string | null;
  attempts: number;
  startedAt: string | null;
  completedAt: string | null;
}

export interface DiscrepancyResponse {
  id: string;
  invoiceId: string;
  type: string;
  expectedValue: string | null;
  actualValue: string | null;
  description: string;
  resolutionStatus: string;
  resolutionNotes: string | null;
  resolvedBy: string | null;
  resolvedAt: string | null;
  createdAt: string;
}

export interface ResolutionRequest {
  status: 'RESOLVED' | 'DISMISSED';
  notes: string;
}

export type PaymentMethod = 'BANK_TRANSFER' | 'UPI' | 'CHEQUE' | 'OTHER';
export type PaymentStatus = 'RECORDED' | 'FAILED' | 'REVERSED';

export interface PaymentRequest {
  transactionReference: string;
  paymentDate: string;
  amount: number;
  paymentMethod: PaymentMethod;
  notes?: string;
}

export interface PaymentStatusRequest {
  status: 'FAILED' | 'REVERSED';
  reason: string;
}

export interface PaymentResponse {
  id: string;
  invoiceId: string;
  vendorId: string;
  transactionReference: string;
  paymentDate: string;
  amount: number;
  currency: string;
  paymentMethod: PaymentMethod;
  status: PaymentStatus;
  notes: string | null;
  recordedBy: string;
  statusChangedBy: string | null;
  statusReason: string | null;
  statusChangedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface PaymentPageResponse {
  payments: PaymentResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
}

export interface InvoicePaymentSummary {
  invoiceId: string;
  invoiceAmount: number;
  paidAmount: number;
  outstandingBalance: number;
  currency: string;
  paymentStatus: InvoicePaymentStatus;
}
