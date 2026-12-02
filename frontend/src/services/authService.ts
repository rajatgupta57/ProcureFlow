import { publicApiClient } from './apiClient';
import type { LoginRequest, LoginResponse } from '../types/auth';

export const authService = {
  async login(credentials: LoginRequest): Promise<LoginResponse> {
    const { data } = await publicApiClient.post<LoginResponse>('/api/v1/auth/login', credentials);
    return data;
  },
};
