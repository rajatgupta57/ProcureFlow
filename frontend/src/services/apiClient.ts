import axios, { type AxiosError } from 'axios';

export interface ApiValidationParam {
  field: string;
  reason: string;
}

export class ApiError extends Error {
  readonly status: number;
  readonly title: string;
  readonly invalidParams?: ApiValidationParam[];

  constructor(status: number, title: string, message: string, invalidParams?: ApiValidationParam[]) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.title = title;
    this.invalidParams = invalidParams;
  }
}

let tokenGetter: () => string | null = () => null;
let unauthorizedHandler: (() => void) | null = null;

export function configureApiAuth(
  getToken: () => string | null,
  onUnauthorized: () => void,
): void {
  tokenGetter = getToken;
  unauthorizedHandler = onUnauthorized;
}

const DEFAULT_TIMEOUT_MS = 65_000;

export const apiClient = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080',
  timeout: DEFAULT_TIMEOUT_MS,
  headers: {
    Accept: 'application/json',
  },
});

export const publicApiClient = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080',
  timeout: DEFAULT_TIMEOUT_MS,
  headers: {
    Accept: 'application/json',
  },
});

function toApiError(error: AxiosError<Record<string, unknown>>): ApiError {
  const status = error.response?.status ?? 0;
  const data = error.response?.data;
  const isTimeout =
    status === 0 &&
    (error.code === 'ECONNABORTED' ||
      (typeof error.message === 'string' && error.message.toLowerCase().includes('timeout')));

  const title =
    typeof data?.title === 'string'
      ? data.title
      : typeof data?.error === 'string'
        ? data.error
        : isTimeout
          ? 'Request Timeout'
          : status === 0
            ? 'Network Error'
            : 'Request Failed';

  const message =
    typeof data?.detail === 'string'
      ? data.detail
      : typeof data?.message === 'string'
        ? data.message
        : status === 401
          ? 'Your session has expired or is invalid. Please sign in again.'
          : status === 403
            ? 'You do not have permission to access this resource.'
            : isTimeout
              ? 'The request timed out. The server may still be waking up—please try again.'
              : status === 0
                ? 'Unable to reach the ProcureFlow server. Check that the backend is running.'
                : 'An unexpected error occurred while processing your request.';

  const invalidParams = Array.isArray(data?.invalidParams)
    ? (data.invalidParams as ApiValidationParam[])
    : undefined;

  return new ApiError(status, title, message, invalidParams);
}

apiClient.interceptors.request.use((config) => {
  const token = tokenGetter();
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

apiClient.interceptors.response.use(
  (response) => response,
  (error: AxiosError<Record<string, unknown>>) => {
    const apiError = toApiError(error);
    const requestUrl = error.config?.url ?? '';
    if (apiError.status === 401 && !requestUrl.includes('/api/v1/auth/login')) {
      unauthorizedHandler?.();
    }
    return Promise.reject(apiError);
  },
);

publicApiClient.interceptors.response.use(
  (response) => response,
  (error: AxiosError<Record<string, unknown>>) => Promise.reject(toApiError(error)),
);
