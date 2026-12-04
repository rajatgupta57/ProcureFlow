import type { EmployeeRole } from './auth';

export type PurchaseRequestStatus = 'PENDING_APPROVAL' | 'APPROVED' | 'REJECTED' | 'CANCELLED';
export type ApprovalDecisionType = 'APPROVED' | 'REJECTED';
export type PurchaseOrderStatus = 'CREATED' | 'SENT' | 'PARTIALLY_BILLED' | 'COMPLETED' | 'CANCELLED';
export type InvoiceStatus = 'RECEIVED' | 'UNDER_REVIEW' | 'VERIFIED' | 'REJECTED';
export type InvoicePaymentStatus = 'PENDING' | 'PARTIALLY_PAID' | 'PAID';

export interface DashboardFilterParams {
  fromDate?: string;
  toDate?: string;
  recentLimit?: number;
}

export interface AuditEventResponse {
  id: string;
  actorId: string;
  actorName?: string | null;
  actorEmail?: string | null;
  action: string;
  entityType: string;
  entityId: string;
  occurredAt: string;
  details: string;
}

export interface RecentDiscrepancyAlert {
  discrepancyId: string;
  invoiceId: string;
  invoiceNumber: string;
  vendorName: string;
  discrepancyType: string;
  description: string;
  createdAt: string;
}

export interface DiscrepancySummary {
  openCount: number;
  agingOpenCount: number;
  resolvedInPeriodCount: number;
  openByType: Record<string, number>;
  recentOpen: RecentDiscrepancyAlert[];
}

export interface MonthlyExpenditurePoint {
  month: string;
  verifiedInvoicedAmount: number;
  paidAmount: number;
}

export interface RecentPurchaseRequestSummary {
  id: string;
  requestNumber: string;
  title: string;
  vendorName: string;
  estimatedAmount: number;
  status: PurchaseRequestStatus;
  requiredDate: string;
  createdAt: string;
  updatedAt: string;
}

export interface EmployeeDashboardResponse {
  totalRequests: number;
  countsByStatus: Record<PurchaseRequestStatus, number>;
  totalEstimatedAmount: number;
  recentRequests: RecentPurchaseRequestSummary[];
  recentActivity: AuditEventResponse[];
  openDiscrepancyCount?: number;
}

export interface PendingApprovalSummary {
  requestId: string;
  requestNumber: string;
  title: string;
  requestedByName: string;
  vendorName: string;
  estimatedAmount: number;
  requiredDate: string;
  createdAt: string;
}

export interface RecentDecisionSummary {
  decisionId: string;
  purchaseRequestId: string;
  requestNumber: string;
  decision: ApprovalDecisionType;
  reason: string | null;
  decidedAt: string;
}

export interface ManagerDashboardResponse {
  pendingApprovalCount: number;
  totalDecisions: number;
  decisionCountsByType: Record<ApprovalDecisionType, number>;
  pendingRequests: PendingApprovalSummary[];
  recentDecisions: RecentDecisionSummary[];
  teamOpenDiscrepancyCount?: number;
}

export interface VendorSpendSummary {
  vendorId: string;
  vendorName: string;
  purchaseOrderCount: number;
  totalOrderedAmount: number;
  totalPaidAmount: number;
}

export interface PendingPaymentInvoiceSummary {
  invoiceId: string;
  invoiceNumber: string;
  vendorName: string;
  invoiceAmount: number;
  paymentStatus: InvoicePaymentStatus;
  dueDate: string | null;
}

export interface FinanceDashboardResponse {
  purchaseOrders: {
    totalCount: number;
    countsByStatus: Record<PurchaseOrderStatus, number>;
    totalOrderedAmount: number;
  };
  invoices: {
    totalCount: number;
    countsByStatus: Record<InvoiceStatus, number>;
    countsByPaymentStatus: Record<InvoicePaymentStatus, number>;
  };
  payments: {
    recordedCount: number;
    totalRecordedAmount: number;
    pendingInvoicesCount: number;
    totalVerifiedInvoiceAmount: number;
    outstandingPayableAmount: number;
  };
  spendByVendor: VendorSpendSummary[];
  recentPendingPayments: PendingPaymentInvoiceSummary[];
  discrepancies?: DiscrepancySummary | null;
  monthlyExpenditure?: MonthlyExpenditurePoint[];
}

export interface AuditorDashboardResponse {
  procurementOverview: {
    totalPurchaseRequests: number;
    purchaseRequestCountsByStatus: Record<PurchaseRequestStatus, number>;
    totalPurchaseOrders: number;
    purchaseOrderCountsByStatus: Record<PurchaseOrderStatus, number>;
    totalInvoices: number;
    invoiceCountsByStatus: Record<InvoiceStatus, number>;
    totalOrderedAmount: number;
    totalRecordedPayments: number;
  };
  auditSummary: {
    totalEvents: number;
    countsByAction: Record<string, number>;
    countsByEntityType: Record<string, number>;
  };
  recentAuditEvents: AuditEventResponse[];
  discrepancies?: DiscrepancySummary | null;
  monthlyExpenditure?: MonthlyExpenditurePoint[];
}

export interface AdminDashboardResponse {
  employees: {
    totalUsers: number;
    activeUsers: number;
    inactiveUsers: number;
    countsByRole: Record<EmployeeRole, number>;
  };
  vendors: {
    totalVendors: number;
    activeVendors: number;
    inactiveVendors: number;
  };
  purchaseRequests: {
    totalCount: number;
    countsByStatus: Record<PurchaseRequestStatus, number>;
    totalEstimatedAmount: number;
  };
  purchaseOrders: {
    totalCount: number;
    countsByStatus: Record<PurchaseOrderStatus, number>;
    totalOrderedAmount: number;
  };
  invoices: {
    totalCount: number;
    countsByStatus: Record<InvoiceStatus, number>;
    countsByPaymentStatus: Record<InvoicePaymentStatus, number>;
  };
  payments: {
    recordedCount: number;
    totalRecordedAmount: number;
    outstandingPayableAmount: number;
  };
  recentActivity: AuditEventResponse[];
  discrepancies?: DiscrepancySummary | null;
  monthlyExpenditure?: MonthlyExpenditurePoint[];
}
