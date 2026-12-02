import type { AuditEventResponse } from './dashboard';

export const AUDIT_ACTIONS = [
  'PURCHASE_REQUEST_CREATED',
  'PURCHASE_REQUEST_UPDATED',
  'PURCHASE_REQUEST_CANCELLED',
  'PURCHASE_REQUEST_APPROVED',
  'PURCHASE_REQUEST_REJECTED',
  'PURCHASE_ORDER_CREATED',
  'PURCHASE_ORDER_STATUS_CHANGED',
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
] as const;

export const AUDIT_ENTITY_TYPES = [
  'PURCHASE_REQUEST',
  'PURCHASE_ORDER',
  'INVOICE',
  'PAYMENT',
  'VENDOR_UPLOAD_LINK',
] as const;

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
