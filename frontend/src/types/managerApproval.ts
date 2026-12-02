import type { ApprovalDecisionType } from './dashboard';

export interface ApprovalDecisionRequest {
  reason: string;
}

export interface ApprovalDecisionResponse {
  id: string;
  purchaseRequestId: string;
  requestNumber: string;
  managerId: string;
  decision: ApprovalDecisionType;
  reason: string | null;
  decidedAt: string;
}

export interface ApprovalDecisionPageResponse {
  content: ApprovalDecisionResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
}
