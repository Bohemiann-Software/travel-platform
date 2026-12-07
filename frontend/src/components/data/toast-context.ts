import { createContext, useContext } from 'react'

export type ToastTone = 'info' | 'success' | 'error'

export interface Toast {
  id: number
  tone: ToastTone
  message: string
}

export interface ToastContextValue {
  toasts: Toast[]
  /** Show a message; it disappears on its own after a few seconds. */
  showToast: (message: string, tone?: ToastTone) => void
  dismissToast: (id: number) => void
}

export const ToastContext = createContext<ToastContextValue | null>(null)

export function useToast(): ToastContextValue {
  const value = useContext(ToastContext)
  if (!value) {
    throw new Error('useToast must be used inside <ToastProvider>')
  }
  return value
}
