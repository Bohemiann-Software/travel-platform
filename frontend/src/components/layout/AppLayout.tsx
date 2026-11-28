import { Outlet } from 'react-router-dom'
import { Container } from './Container'
import { Footer } from './Footer'
import { Navbar } from './Navbar'

/** Frame every route renders in: navbar, page content, footer (Figure 1). */
export function AppLayout() {
  return (
    <div className="app-shell">
      <Navbar />
      <main className="app-shell__main" id="main">
        <Container>
          <Outlet />
        </Container>
      </main>
      <Footer />
    </div>
  )
}
