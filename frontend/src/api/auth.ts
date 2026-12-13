/** Auth endpoints (`/api/v1/auth`, backend AuthController). */
import { api } from './client'
import type { AuthResponse, LoginRequest, RegisterRequest, UserResponse } from './types'

export function login(payload: LoginRequest): Promise<AuthResponse> {
  return api.post<AuthResponse>('/auth/login', payload, { auth: false })
}

export function register(payload: RegisterRequest): Promise<AuthResponse> {
  return api.post<AuthResponse>('/auth/register', payload, { auth: false })
}

export function me(signal?: AbortSignal): Promise<UserResponse> {
  return api.get<UserResponse>('/auth/me', { signal })
}

export function getUser(id: number): Promise<UserResponse> {
  return api.get<UserResponse>(`/users/${id}`)
}
