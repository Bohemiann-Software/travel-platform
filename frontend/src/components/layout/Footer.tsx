import { Container } from './Container'

/** Static footer; hidden in the itinerary print view. */
export function Footer() {
  return (
    <footer className="footer">
      <Container>
        <span>
          TravelPlatform — BLG 411E course project, Bohemian Software. Prices and availability come
          from external providers in test mode.
        </span>
      </Container>
    </footer>
  )
}
