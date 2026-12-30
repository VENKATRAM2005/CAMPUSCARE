import { Role } from '../types';
import { apiFetch } from './apiClient';

export interface LoginRequest {
  loginId: string;
  password: string;
}

export interface LoginResponse {
  token: string;
  loginId: string;
  name: string;
  role: Role;
  department: string | null;
  year: number | null;
  firstLogin: boolean;
}

export interface ChangePasswordRequest {
  oldPassword: string;
  newPassword: string;
}

export interface ChangePasswordResponse {
  message: string;
  firstLogin: boolean;
}

export interface RegisterRequest {
  loginId: string;
  name: string;
  email: string;
  password: string;
  role: Role;
  department: string;
  year?: number;
}

export interface RegisterResponse {
  message: string;
}

export interface UserLookupResponse {
  name: string;
  department: string | null;
  year: number | null;
  role: Role;
}

export async function login(request: LoginRequest): Promise<LoginResponse> {
  return apiFetch<LoginResponse>('/api/auth/login', {
    method: 'POST',
    body: JSON.stringify(request),
    requiresAuth: false,
  });
}

export async function changePassword(
  request: ChangePasswordRequest
): Promise<ChangePasswordResponse> {
  return apiFetch<ChangePasswordResponse>('/api/auth/change-password', {
    method: 'PUT',
    body: JSON.stringify(request),
    requiresAuth: true,
  });
}

export async function registerUser(
  request: RegisterRequest
): Promise<RegisterResponse> {
  const response = await apiFetch<RegisterResponse | null>('/api/auth/register', {
    method: 'POST',
    body: JSON.stringify(request),
    requiresAuth: true,
  });
  return {
    message: response?.message || 'Registration Successful',
  };
}

export async function lookupUserByLoginId(
  loginId: string
): Promise<UserLookupResponse> {
  return apiFetch<UserLookupResponse>(
    `/api/auth/user/${encodeURIComponent(loginId.trim())}`,
    {
      method: 'GET',
      requiresAuth: true,
    }
  );
}
