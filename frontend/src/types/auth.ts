export const EMPLOYEE_ROLES = ['EMPLOYEE', 'MANAGER', 'FINANCE', 'AUDITOR', 'ADMIN'] as const;

export type EmployeeRole = (typeof EMPLOYEE_ROLES)[number];

export interface LoginRequest {
  email: string;
  password: string;
}

export interface LoginResponse {
  accessToken: string;
  tokenType: string;
  expiresInSeconds: number;
}

export interface AuthUser {
  id: string;
  email: string;
  role: EmployeeRole;
  expiresAtEpochSeconds: number;
}

export const ROLE_DASHBOARD_PATHS: Record<EmployeeRole, string> = {
  EMPLOYEE: '/dashboard/employee',
  MANAGER: '/dashboard/manager',
  FINANCE: '/dashboard/finance',
  AUDITOR: '/dashboard/auditor',
  ADMIN: '/dashboard/admin',
};

export const ROLE_LABELS: Record<EmployeeRole, string> = {
  EMPLOYEE: 'Employee',
  MANAGER: 'Manager',
  FINANCE: 'Finance',
  AUDITOR: 'Auditor',
  ADMIN: 'Administrator',
};
