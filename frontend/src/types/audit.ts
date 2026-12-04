import type { EmployeeRole } from './auth';
import type { AuditEventResponse } from './dashboard';

export const AUDIT_ACTIONS = [
  'PURCHASE_REQUEST_CREATED',
  'PURCHASE_REQUEST_UPDATED',
  'PURCHASE_REQUEST_CANCELLED',
  'PURCHASE_REQUEST_APPROVED',
  'PURCHASE_REQUEST_REJECTED',
  'PURCHASE_ORDER_CREATED',
  'PURCHASE_ORDER_STATUS_CHANGED',
  'PURCHASE_ORDER_REPLACED',
  'INVOICE_REGISTERED',
  'INVOICE_PROCESSED',
  'INVOICE_STATUS_CHANGED',
  'DISCREPANCY_RESOLVED',
  'PAYMENT_RECORDED',
  'PAYMENT_STATUS_CHANGED',
  'VENDOR_UPLOAD_LINK_CREATED',
  'VENDOR_UPLOAD_LINK_REVOKED',
  'VENDOR_UPLOAD_LINK_REGENERATED',
  'VENDOR_INVOICE_UPLOADED',
  'SYSTEM_SETTING_UPDATED',
  'USER_CREATED',
  'USER_UPDATED',
  'USER_ROLE_CHANGED',
  'USER_DEACTIVATED',
  'USER_REACTIVATED',
  'VENDOR_CREATED',
  'VENDOR_UPDATED',
  'VENDOR_DEACTIVATED',
  'VENDOR_REACTIVATED',
] as const;

export const AUDIT_ENTITY_TYPES = [
  'PURCHASE_REQUEST',
  'PURCHASE_ORDER',
  'INVOICE',
  'PAYMENT',
  'VENDOR_UPLOAD_LINK',
  'SYSTEM_SETTING',
  'USER',
  'VENDOR',
] as const;

export interface AuditActorSummary {
  id: string;
  fullName: string;
  email: string;
  role: EmployeeRole;
}

export interface AuditEventPageResponse {
  items: AuditEventResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
}

export interface AuditEventFilters {
  actorId?: string;
  action?: string;
  entityType?: string;
  entityId?: string;
  fromDate?: string;
  toDate?: string;
  page?: number;
  size?: number;
}
