/** Auth and user profile endpoints (`/api/v1/auth`, `/api/v1/users`). */
import { api } from './client'
import type {
  AuthResponse,
  ForgotPasswordRequest,
  LoginRequest,
  RegisterRequest,
  ResetPasswordRequest,
  UpdateProfileRequest,
  UserResponse,
} from './types'

export function login(payload: LoginRequest): Promise<AuthResponse> {
  return api.post<AuthResponse>('/auth/login', payload, { auth: false })
}

export function register(payload: RegisterRequest): Promise<AuthResponse> {
  return api.post<AuthResponse>('/auth/register', payload, { auth: false })
}

export function forgotPassword(payload: ForgotPasswordRequest): Promise<null> {
  return api.post<null>('/auth/forgot-password', payload, { auth: false })
}

export function resetPassword(payload: ResetPasswordRequest): Promise<null> {
  return api.post<null>('/auth/reset-password', payload, { auth: false })
}

export function me(signal?: AbortSignal): Promise<UserResponse> {
  return api.get<UserResponse>('/auth/me', { signal })
}

export function getMyProfile(signal?: AbortSignal): Promise<UserResponse> {
  return api.get<UserResponse>('/users/me', { signal })
}

export function updateMyProfile(payload: UpdateProfileRequest): Promise<UserResponse> {
  return api.put<UserResponse>('/users/me', payload)
}

export function getUser(id: number): Promise<UserResponse> {
  return api.get<UserResponse>(`/users/${id}`)
}
