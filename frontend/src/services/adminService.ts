import { apiClient } from './apiClient';
import type {
  EmployeeResponse,
  EmployeeUpdateRequest,
  SystemSettingResponse,
  UpdateSystemSettingRequest,
  UpdateUserRoleRequest,
  UserDirectoryFilters,
  UserPageResponse,
  UserProvisionRequest,
  UserResponse,
  VendorRequest,
} from '../types/admin';
import type { VendorResponse } from '../types/finance';

export const adminService = {
  async listUsers(filters: UserDirectoryFilters = {}): Promise<UserPageResponse> {
    const params: Record<string, string | number | boolean> = {
      page: filters.page ?? 0,
      size: filters.size ?? 20,
    };
    if (filters.role) params.role = filters.role;
    if (filters.active !== undefined) params.active = filters.active;
    if (filters.search?.trim()) params.search = filters.search.trim();
    const { data } = await apiClient.get<UserPageResponse>('/api/v1/users', { params });
    return data;
  },

  async getUser(id: string): Promise<UserResponse> {
    const { data } = await apiClient.get<UserResponse>(`/api/v1/users/${id}`);
    return data;
  },

  async listEmployees(): Promise<EmployeeResponse[]> {
    const { data } = await apiClient.get<EmployeeResponse[]>('/api/v1/employees');
    return data;
  },

  async getEmployee(id: string): Promise<EmployeeResponse> {
    const { data } = await apiClient.get<EmployeeResponse>(`/api/v1/employees/${id}`);
    return data;
  },

  async provisionUser(payload: UserProvisionRequest): Promise<UserResponse> {
    const { data } = await apiClient.post<UserResponse>('/api/v1/users', payload);
    return data;
  },

  async updateEmployee(id: string, payload: EmployeeUpdateRequest): Promise<EmployeeResponse> {
    const { data } = await apiClient.put<EmployeeResponse>(`/api/v1/employees/${id}`, payload);
    return data;
  },

  async deactivateEmployee(id: string): Promise<EmployeeResponse> {
    const { data } = await apiClient.patch<EmployeeResponse>(`/api/v1/employees/${id}/deactivate`);
    return data;
  },

  async updateUserRole(id: string, payload: UpdateUserRoleRequest): Promise<UserResponse> {
    const { data } = await apiClient.patch<UserResponse>(`/api/v1/users/${id}/role`, payload);
    return data;
  },

  async listVendors(): Promise<VendorResponse[]> {
    const { data } = await apiClient.get<VendorResponse[]>('/api/v1/vendors');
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

  async listSettings(): Promise<SystemSettingResponse[]> {
    const { data } = await apiClient.get<SystemSettingResponse[]>('/api/v1/admin/settings');
    return data;
  },

  async getSetting(key: string): Promise<SystemSettingResponse> {
    const { data } = await apiClient.get<SystemSettingResponse>(`/api/v1/admin/settings/${key}`);
    return data;
  },

  async updateSetting(
    key: string,
    payload: UpdateSystemSettingRequest,
  ): Promise<SystemSettingResponse> {
    const { data } = await apiClient.put<SystemSettingResponse>(
      `/api/v1/admin/settings/${key}`,
      payload,
    );
    return data;
  },
};
