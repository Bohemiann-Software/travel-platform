import { BrowserRouter } from 'react-router-dom'
import { AuthProvider } from './auth/AuthProvider'
import { BackendStatus, ToastProvider } from './components'
import { AppRoutes } from './router'

/** Providers that every page relies on, plus the router. */
export function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <ToastProvider>
          <AppRoutes />
          <BackendStatus />
        </ToastProvider>
      </AuthProvider>
    </BrowserRouter>
  )
}
