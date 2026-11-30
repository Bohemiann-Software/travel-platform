import { Outlet } from 'react-router-dom'
import { Container } from './Container'
import { Footer } from './Footer'
import { Navbar } from './Navbar'
import { SkipLink } from './SkipLink'

/** Frame every route renders in: navbar, page content, footer (Figure 1). */
export function AppLayout() {
  return (
    <div className="app-shell">
      <SkipLink targetId="main" />
      <Navbar />
      {/* tabIndex -1 so the skip link can move focus here */}
      <main className="app-shell__main" id="main" tabIndex={-1}>
        <Container>
          <Outlet />
        </Container>
      </main>
      <Footer />
    </div>
  )
}
