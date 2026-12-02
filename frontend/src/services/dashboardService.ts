import { apiClient } from './apiClient';
import type {
  AdminDashboardResponse,
  AuditorDashboardResponse,
  DashboardFilterParams,
  EmployeeDashboardResponse,
  FinanceDashboardResponse,
  ManagerDashboardResponse,
} from '../types/dashboard';

function buildQueryParams(filters?: DashboardFilterParams): Record<string, string | number> {
  const params: Record<string, string | number> = {};
  if (filters?.fromDate) params.fromDate = filters.fromDate;
  if (filters?.toDate) params.toDate = filters.toDate;
  if (filters?.recentLimit !== undefined) params.recentLimit = filters.recentLimit;
  return params;
}

export const dashboardService = {
  async getEmployeeDashboard(filters?: DashboardFilterParams): Promise<EmployeeDashboardResponse> {
    const { data } = await apiClient.get<EmployeeDashboardResponse>('/api/v1/dashboard/employee', {
      params: buildQueryParams(filters),
    });
    return data;
  },

  async getManagerDashboard(filters?: DashboardFilterParams): Promise<ManagerDashboardResponse> {
    const { data } = await apiClient.get<ManagerDashboardResponse>('/api/v1/dashboard/manager', {
      params: buildQueryParams(filters),
    });
    return data;
  },

  async getFinanceDashboard(filters?: DashboardFilterParams): Promise<FinanceDashboardResponse> {
    const { data } = await apiClient.get<FinanceDashboardResponse>('/api/v1/dashboard/finance', {
      params: buildQueryParams(filters),
    });
    return data;
  },

  async getAuditorDashboard(filters?: DashboardFilterParams): Promise<AuditorDashboardResponse> {
    const { data } = await apiClient.get<AuditorDashboardResponse>('/api/v1/dashboard/auditor', {
      params: buildQueryParams(filters),
    });
    return data;
  },

  async getAdminDashboard(filters?: DashboardFilterParams): Promise<AdminDashboardResponse> {
    const { data } = await apiClient.get<AdminDashboardResponse>('/api/v1/dashboard/admin', {
      params: buildQueryParams(filters),
    });
    return data;
  },
};
