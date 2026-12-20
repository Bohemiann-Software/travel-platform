/**
 * Single HTTP client for the whole frontend (WBS-13.6).
 *
 * Responsibilities:
 *  - read the base URL from VITE_API_BASE_URL,
 *  - attach the JWT as `Authorization: Bearer <token>`,
 *  - unwrap the backend `ApiResponse<T>` envelope and return `data`,
 *  - turn an error envelope into an `ApiError` that carries the backend
 *    message and, for 400 validation responses, the field error map,
 *  - notify the auth layer once when the token is rejected (401).
 *
 * Module developers must not call `fetch` directly.
 */
import type { ApiResponse } from './types'

const TOKEN_STORAGE_KEY = 'travel-platform.token'

/** Fired when the backend rejects the stored token, so AuthProvider can log out. */
export const UNAUTHORIZED_EVENT = 'travel-platform:unauthorized'

export class ApiError extends Error {
  readonly status: number
  readonly fieldErrors: Record<string, string>

  constructor(message: string, status: number, fieldErrors: Record<string, string> = {}) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.fieldErrors = fieldErrors
  }
}

export function getApiBaseUrl(): string {
  const configured = import.meta.env.VITE_API_BASE_URL
  return (configured && configured.trim()) || 'http://localhost:8080/api/v1'
}

export function getToken(): string | null {
  try {
    return window.localStorage.getItem(TOKEN_STORAGE_KEY)
  } catch {
    // private mode or blocked storage: the session simply does not survive a reload
    return null
  }
}

export function setToken(token: string | null): void {
  try {
    if (token) {
      window.localStorage.setItem(TOKEN_STORAGE_KEY, token)
    } else {
      window.localStorage.removeItem(TOKEN_STORAGE_KEY)
    }
  } catch {
    // ignore: an unavailable storage must not break the app
  }
}

export interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE'
  /** Request payload; serialized as JSON (a FormData is sent as it is). */
  body?: unknown
  /** Query parameters; `undefined`, `null` and `''` values are dropped. */
  query?: Record<string, string | number | boolean | undefined | null | (string | number)[]>
  /** Send the stored JWT (default: true when a token exists). */
  auth?: boolean
  signal?: AbortSignal
}

function buildUrl(path: string, query?: RequestOptions['query']): string {
  const base = getApiBaseUrl().replace(/\/$/, '')
  const url = new URL(`${base}${path.startsWith('/') ? path : `/${path}`}`)
  if (query) {
    for (const [key, value] of Object.entries(query)) {
      if (value === undefined || value === null || value === '') continue
      if (Array.isArray(value)) {
        value.filter((item) => item !== undefined && item !== null).forEach((item) => url.searchParams.append(key, String(item)))
      } else {
        url.searchParams.set(key, String(value))
      }
    }
  }
  return url.toString()
}

function extractFieldErrors(data: unknown): Record<string, string> {
  if (!data || typeof data !== 'object' || Array.isArray(data)) return {}
  const entries = Object.entries(data as Record<string, unknown>).filter(
    ([, value]) => typeof value === 'string',
  ) as [string, string][]
  return Object.fromEntries(entries)
}

/**
 * Perform a request and return the unwrapped `data` of the envelope.
 * Throws `ApiError` for any non-2xx response or unsuccessful envelope.
 */
export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { method = 'GET', body, query, auth, signal } = options
  const token = getToken()
  const useAuth = auth ?? Boolean(token)

  const headers: Record<string, string> = { Accept: 'application/json' }
  // a form (a picture upload) sets its own content type with the boundary
  const isForm = typeof FormData !== 'undefined' && body instanceof FormData
  if (body !== undefined && !isForm) headers['Content-Type'] = 'application/json'
  if (useAuth && token) headers.Authorization = `Bearer ${token}`

  let response: Response
  try {
    response = await fetch(buildUrl(path, query), {
      method,
      headers,
      body: body === undefined ? undefined : isForm ? (body as FormData) : JSON.stringify(body),
      signal,
    })
  } catch (cause) {
    if (cause instanceof DOMException && cause.name === 'AbortError') throw cause
    throw new ApiError('The server could not be reached. Check your connection and try again.', 0)
  }

  if (response.status === 401 && token) {
    setToken(null)
    window.dispatchEvent(new CustomEvent(UNAUTHORIZED_EVENT))
  }

  const text = await response.text()
  let envelope: ApiResponse<T> | null = null
  if (text) {
    try {
      envelope = JSON.parse(text) as ApiResponse<T>
    } catch {
      envelope = null
    }
  }

  if (!response.ok || (envelope && envelope.success === false)) {
    throw new ApiError(
      envelope?.message || defaultErrorMessage(response.status),
      response.status,
      extractFieldErrors(envelope?.data),
    )
  }

  if (!envelope) {
    // 204 and empty bodies are valid for DELETE endpoints
    return undefined as T
  }

  return envelope.data as T
}

function defaultErrorMessage(status: number): string {
  switch (status) {
    case 400:
      return 'The request was rejected. Please check the form and try again.'
    case 401:
      return 'Your session has expired. Please log in again.'
    case 403:
      return 'You do not have permission to do this.'
    case 404:
      return 'The requested item was not found.'
    case 409:
      return 'This action conflicts with the current state of the item.'
    default:
      return status >= 500
        ? 'An unexpected server error occurred. Please try again later.'
        : 'The request failed.'
  }
}

export const api = {
  get: <T>(path: string, options?: Omit<RequestOptions, 'method' | 'body'>) =>
    request<T>(path, { ...options, method: 'GET' }),
  post: <T>(path: string, body?: unknown, options?: Omit<RequestOptions, 'method' | 'body'>) =>
    request<T>(path, { ...options, method: 'POST', body }),
  put: <T>(path: string, body?: unknown, options?: Omit<RequestOptions, 'method' | 'body'>) =>
    request<T>(path, { ...options, method: 'PUT', body }),
  patch: <T>(path: string, body?: unknown, options?: Omit<RequestOptions, 'method' | 'body'>) =>
    request<T>(path, { ...options, method: 'PATCH', body }),
  delete: <T>(path: string, options?: Omit<RequestOptions, 'method' | 'body'>) =>
    request<T>(path, { ...options, method: 'DELETE' }),
}
