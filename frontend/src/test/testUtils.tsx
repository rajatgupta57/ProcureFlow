import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { AuthProvider } from '../features/auth/AuthContext';
import { ThemeProvider } from '../features/theme/ThemeContext';
import type { EmployeeRole } from '../types/auth';

export function createTestJwt(
  role: EmployeeRole,
  options?: { email?: string; sub?: string; expOffsetSeconds?: number },
): string {
  const encode = (obj: object) =>
    btoa(JSON.stringify(obj)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  const now = Math.floor(Date.now() / 1000);
  const header = encode({ alg: 'HS256', typ: 'JWT' });
  const payload = encode({
    sub: options?.sub ?? '11111111-1111-1111-1111-111111111111',
    email: options?.email ?? `${role.toLowerCase()}@procureflow.test`,
    role,
    iat: now,
    exp: now + (options?.expOffsetSeconds ?? 900),
  });
  return `${header}.${payload}.test-signature`;
}

export function renderWithProviders(
  ui: React.ReactElement,
  options?: { initialEntries?: string[]; token?: string },
) {
  if (options?.token) {
    sessionStorage.setItem('procureflow.accessToken', options.token);
  }
  const queryClient = new QueryClient({
    defaultOptions: {
      queries: { retry: false },
    },
  });
  return render(
    <ThemeProvider>
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={options?.initialEntries ?? ['/']}>
          <AuthProvider>{ui}</AuthProvider>
        </MemoryRouter>
      </QueryClientProvider>
    </ThemeProvider>,
  );
}
