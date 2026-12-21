import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { App } from './App'
import '@fontsource-variable/archivo/wdth.css'
import 'react-datepicker/dist/react-datepicker.css'
import './styles/global.css'
import './styles/reviews.css'
import './styles/flights.css'
import './styles/landing.css'
import './styles/packages.css'
import './styles/home.css'
import './styles/maps.css'
import './styles/search-home.css'
import './styles/hotels.css'

const container = document.getElementById('root')
if (!container) {
  throw new Error('Root element #root is missing from index.html')
}

createRoot(container).render(
  <StrictMode>
    <App />
  </StrictMode>,
)
