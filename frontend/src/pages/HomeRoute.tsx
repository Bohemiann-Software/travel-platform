import { useAuth } from '../auth/auth-context'
import { Spinner } from '../components'
import { HomePage } from './HomePage'
import { LandingPage } from './landing/LandingPage'

/** "/" shows the opening page to a visitor and the search home to a signed-in traveller. */
export function HomeRoute() {
  const { status } = useAuth()
  if (status === 'loading') return <Spinner label="Loading" />
  return status === 'authenticated' ? <HomePage /> : <LandingPage />
}
