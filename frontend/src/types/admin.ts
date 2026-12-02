import type { EmployeeRole } from './auth';

export interface EmployeeResponse {
  id: string;
  fullName: string;
  email: string;
  managerId: string | null;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface EmployeeUpdateRequest {
  fullName: string;
  email: string;
  managerId?: string | null;
}

export interface UserProvisionRequest {
  fullName: string;
  email: string;
  password: string;
  role: EmployeeRole;
  managerId?: string | null;
}

export interface UpdateUserRoleRequest {
  role: EmployeeRole;
}

export interface UserResponse {
  id: string;
  fullName: string;
  email: string;
  role: EmployeeRole;
  managerId: string | null;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface VendorRequest {
  companyName: string;
  contactPerson?: string;
  email: string;
  phone?: string;
  gstin?: string;
  address?: string;
  city?: string;
  state?: string;
  pincode?: string;
}
