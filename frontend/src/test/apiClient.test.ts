import { AxiosHeaders, type AxiosAdapter } from 'axios';
import { describe, expect, it, vi } from 'vitest';
import { ApiError, apiClient, configureApiAuth, publicApiClient } from '../services/apiClient';

describe('API Client', () => {
  it('attaches Bearer token and triggers unauthorized callback on 401 for protected routes', async () => {
    const onUnauthorized = vi.fn();
    configureApiAuth(() => 'my-jwt-token', onUnauthorized);

    let capturedAuthHeader: string | undefined;
    const mockAdapter: AxiosAdapter = async (config) => {
      capturedAuthHeader = config.headers.Authorization as string | undefined;
      throw {
        isAxiosError: true,
        config,
        response: {
          status: 401,
          statusText: 'Unauthorized',
          headers: new AxiosHeaders(),
          config,
          data: { status: 401, error: 'Unauthorized', message: 'Token expired' },
        },
      };
    };

    await expect(
      apiClient.get('/api/v1/dashboard/employee', { adapter: mockAdapter }),
    ).rejects.toMatchObject({
      name: 'ApiError',
      status: 401,
      message: 'Token expired',
    });

    expect(capturedAuthHeader).toBe('Bearer my-jwt-token');
    expect(onUnauthorized).toHaveBeenCalledTimes(1);
  });

  it('normalizes 403 ProblemDetail without triggering unauthorized logout', async () => {
    const onUnauthorized = vi.fn();
    configureApiAuth(() => 'my-jwt-token', onUnauthorized);

    const mockAdapter: AxiosAdapter = async (config) => {
      throw {
        isAxiosError: true,
        config,
        response: {
          status: 403,
          statusText: 'Forbidden',
          headers: new AxiosHeaders(),
          config,
          data: { status: 403, title: 'Forbidden', detail: 'Access denied' },
        },
      };
    };

    let caught: unknown;
    try {
      await apiClient.get('/api/v1/dashboard/admin', { adapter: mockAdapter });
    } catch (err) {
      caught = err;
    }

    expect(caught).toBeInstanceOf(ApiError);
    expect((caught as ApiError).status).toBe(403);
    expect((caught as ApiError).message).toBe('Access denied');
    expect(onUnauthorized).not.toHaveBeenCalled();
  });

  it('configures finite request timeouts and maps ECONNABORTED to Request Timeout', async () => {
    expect(apiClient.defaults.timeout).toBe(65_000);
    expect(publicApiClient.defaults.timeout).toBe(65_000);

    const mockAdapter: AxiosAdapter = async (config) => {
      throw {
        isAxiosError: true,
        code: 'ECONNABORTED',
        message: 'timeout of 65000ms exceeded',
        config,
      };
    };

    await expect(
      publicApiClient.post('/api/v1/auth/login', {}, { adapter: mockAdapter }),
    ).rejects.toMatchObject({
      name: 'ApiError',
      status: 0,
      title: 'Request Timeout',
      message: 'The request timed out. The server may still be waking up—please try again.',
    });
  });
});
