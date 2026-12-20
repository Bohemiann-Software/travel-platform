import { createRoot } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { ToastProvider } from './components'
import { AdminPackageForm } from './pages/admin/AdminPackageForm'
import { PackageListPage } from './pages/packages/PackageListPage'
import istanbulPhoto from './assets/landing/istanbul.jpg'
import '@fontsource-variable/archivo/wdth.css'
import './styles/global.css'
import './styles/reviews.css'
import './styles/flights.css'
import './styles/landing.css'
import './styles/packages.css'
import './styles/maps.css'
import './styles/hotels.css'
import './styles/search-home.css'

const hotel = {
  hotelId: null,
  source: 'MOCK',
  externalId: 'preview-hotel',
  name: 'Grand City Hotel',
  city: 'Istanbul',
  stars: 4,
  ourRating: { average: null, count: 0 },
  providerRating: 8.7,
  providerReviewCount: 1240,
  amenities: [],
  offer: {
    offerId: 'preview-offer',
    roomName: 'Double',
    boardType: 'BREAKFAST',
    nightlyAmount: 185,
    totalAmount: 370,
    currency: 'EUR',
    refundable: true,
  },
}

window.fetch = async (input, options) => {
  const url = new URL(typeof input === 'string' || input instanceof URL ? input : input.url)
  let data: unknown
  if (url.pathname === '/api/v1/hotels/search') {
    data = { content: [{ ...hotel, city: url.searchParams.get('city') }], fallbackData: true }
  } else if (url.pathname === '/api/v1/admin/hotels/select') {
    data = { ...hotel, hotelId: 101 }
  } else if (url.pathname === '/api/v1/admin/uploads' && options?.body instanceof FormData) {
    const file = options.body.get('file')
    if (!(file instanceof File)) {
      return new Response(JSON.stringify({ success: false, message: 'Choose a picture first.' }), { status: 400 })
    }
    data = { url: URL.createObjectURL(file) }
  } else if (url.pathname === '/api/v1/packages' && (!options?.method || options.method === 'GET')) {
    data = [{
      id: 1,
      title: 'Istanbul city break',
      destination: 'Istanbul',
      coverImageUrl: istanbulPhoto,
      durationDays: 3,
      pricePerPerson: 499,
      currency: 'EUR',
    }]
  } else {
    return new Response(JSON.stringify({ success: false, message: 'Preview only: this action is not saved.' }), { status: 503 })
  }
  return new Response(JSON.stringify({ success: true, data }), { headers: { 'Content-Type': 'application/json' } })
}

const root = document.getElementById('root')
if (!root) throw new Error('Missing preview root')
createRoot(root).render(
  <MemoryRouter>
    <ToastProvider>
      <div style={{ padding: '12px 24px', background: '#fff3cd', color: '#333' }}>
        Local preview only — hotel results are examples; pictures stay in this browser and packages are not saved.
        {' '}<a href="/package-preview.html">Admin editor</a> · <a href="/package-preview.html?view=package">Traveller package</a>
      </div>
      <main className="container">
        {new URLSearchParams(window.location.search).get('view') === 'package'
          ? <PackageListPage />
          : <AdminPackageForm packageId={null} onCancel={() => {}} onSaved={() => {}} />}
      </main>
    </ToastProvider>
  </MemoryRouter>,
)
