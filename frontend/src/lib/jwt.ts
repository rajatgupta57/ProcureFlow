import { EMPLOYEE_ROLES, type AuthUser, type EmployeeRole } from '../types/auth';

function decodeBase64Url(segment: string): string {
  const base64 = segment.replace(/-/g, '+').replace(/_/g, '/');
  const padded = base64.padEnd(Math.ceil(base64.length / 4) * 4, '=');
  return atob(padded);
}

function isEmployeeRole(value: unknown): value is EmployeeRole {
  return typeof value === 'string' && (EMPLOYEE_ROLES as readonly string[]).includes(value);
}

export function parseAuthUserFromJwt(token: string): AuthUser | null {
  try {
    const parts = token.split('.');
    if (parts.length !== 3) return null;
    const payload = JSON.parse(decodeBase64Url(parts[1])) as Record<string, unknown>;
    const id = payload.sub;
    const email = payload.email;
    const role = payload.role;
    const exp = payload.exp;

    if (typeof id !== 'string' || typeof email !== 'string' || !isEmployeeRole(role) || typeof exp !== 'number') {
      return null;
    }

    if (exp * 1000 <= Date.now()) {
      return null;
    }

    return {
      id,
      email,
      role,
      expiresAtEpochSeconds: exp,
    };
  } catch {
    return null;
  }
}
