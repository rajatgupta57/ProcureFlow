import { apiClient } from './apiClient';
import type { AuditActorSummary, AuditEventFilters, AuditEventPageResponse } from '../types/audit';
import type { AuditEventResponse } from '../types/dashboard';

export const auditService = {
  async getById(id: string): Promise<AuditEventResponse> {
    const { data } = await apiClient.get<AuditEventResponse>(`/api/v1/audit-events/${id}`);
    return data;
  },

  async listActors(): Promise<AuditActorSummary[]> {
    const { data } = await apiClient.get<AuditActorSummary[]>('/api/v1/audit-events/actors');
    return data;
  },

  async search(filters: AuditEventFilters): Promise<AuditEventPageResponse> {
    const params: Record<string, string | number> = {
      page: filters.page ?? 0,
      size: filters.size ?? 20,
    };
    if (filters.actorId?.trim()) params.actorId = filters.actorId.trim();
    if (filters.action?.trim()) params.action = filters.action.trim();
    if (filters.entityType?.trim()) params.entityType = filters.entityType.trim();
    if (filters.entityId?.trim()) params.entityId = filters.entityId.trim();
    if (filters.fromDate) params.from = `${filters.fromDate}T00:00:00Z`;
    if (filters.toDate) params.to = `${filters.toDate}T23:59:59Z`;

    const { data } = await apiClient.get<AuditEventPageResponse>('/api/v1/audit-events', {
      params,
    });
    return data;
  },
};
