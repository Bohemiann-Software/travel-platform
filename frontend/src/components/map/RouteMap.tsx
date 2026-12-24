import { useEffect, useRef, useState, type ReactNode } from 'react'
import type { GeoJSONSource, Map as MlMap, Marker as MlMarker } from 'maplibre-gl'
import 'maplibre-gl/dist/maplibre-gl.css'
import { greatCircle, type LatLon } from '../../lib/geo'
import { MAP_COLORS, MAP_STYLE_URL, brandMap } from './map-style'

export interface MapPin extends LatLon {
  id: string
  /** The words on the pin: "IST · Istanbul", a price for a stay, the name of a stop. */
  label: string
  tone?: 'from' | 'to' | 'stay' | 'stop' | 'airport' | 'hotel'
  /** The number of a stop in its order, shown inside the pin. */
  number?: number
}

/** The way between two pins: a dashed straight line, or the real route once it is asked for and has arrived. */
export interface MapLeg {
  id: string
  from: LatLon
  to: LatLon
  /** What the small tag on the line says, such as "12 min · 900 m". */
  label: string
  active?: boolean
  path?: LatLon[]
}

const lngLat = (place: LatLon): [number, number] => [place.lon, place.lat]

/**
 * A real map (OpenStreetMap streets as vector tiles, dressed in the site colours) with a pin for each place, an
 * optional flight arc between the first two pins and tagged legs between stops. The tiles belong to MapLibre, so
 * there is no keyboard or screen-reader way into them and the box carries a plain description instead. Where the
 * browser cannot draw the map (no WebGL) the box stays empty and the page around it still works.
 */
export function RouteMap({
  pins,
  arc = true,
  description,
  height = 320,
  center,
  selectedId,
  onSelect,
  legs = [],
  onLegClick,
  onMapClick,
  overlay,
  onExpandedChange,
}: {
  pins: MapPin[]
  /** Draw the flight arc between the first two pins. */
  arc?: boolean
  description: string
  height?: number
  /** Used when there are no pins (a city without known hotel positions). */
  center?: LatLon & { zoom?: number }
  /** The pin to highlight and fly to; stays and stops are the pins that can be picked. */
  selectedId?: string | null
  onSelect?: (id: string) => void
  legs?: MapLeg[]
  onLegClick?: (id: string) => void
  /** Makes the map pick a place: a click gives the point under it. */
  onMapClick?: (place: LatLon) => void
  /** Shown on the map while it is open big, where the things below the map are out of reach. */
  overlay?: ReactNode
  /** Told when the map is opened big or shrunk back. */
  onExpandedChange?: (expanded: boolean) => void
}) {
  const box = useRef<HTMLDivElement | null>(null)
  const mapRef = useRef<MlMap | null>(null)
  const pinEls = useRef<Map<string, { marker: MlMarker; el: HTMLElement }>>(new Map())
  const legMarkers = useRef<MlMarker[]>([])
  const drawLegs = useRef<((next: MapLeg[]) => void) | null>(null)
  const latestLegs = useRef(legs)
  const onSelectRef = useRef(onSelect)
  const onLegRef = useRef(onLegClick)
  const onMapClickRef = useRef(onMapClick)
  const picking = Boolean(onMapClick)
  const [expanded, setExpanded] = useState(false)
  const onExpandedRef = useRef(onExpandedChange)
  useEffect(() => {
    onExpandedRef.current = onExpandedChange
  }, [onExpandedChange])
  useEffect(() => {
    onExpandedRef.current?.(expanded)
  }, [expanded])
  useEffect(() => {
    onSelectRef.current = onSelect
    onLegRef.current = onLegClick
    onMapClickRef.current = onMapClick
    latestLegs.current = legs
  })
  const signature = JSON.stringify([pins, arc, center])
  const legSignature = JSON.stringify(legs)

  useEffect(() => {
    const element = box.current
    if (!element || (pins.length === 0 && !center)) return
    let cancelled = false

    void (async () => {
      try {
        const ml = await import('maplibre-gl')
        // Vite moves the library, so the worker is not next to it any more: hand it its address.
        const worker = await import('maplibre-gl/dist/maplibre-gl-worker.mjs?worker&url')
        ml.setWorkerUrl(worker.default)
        if (cancelled) return
        const start = center ?? pins[0]
        const map = new ml.Map({
          container: element,
          style: MAP_STYLE_URL,
          center: lngLat(start),
          zoom: center?.zoom ?? 5,
          attributionControl: { compact: true },
          scrollZoom: false,
          dragRotate: false,
          pitchWithRotate: false,
        })
        mapRef.current = map
        if (picking) {
          map.getCanvas().style.cursor = 'crosshair'
          map.on('click', (event) => onMapClickRef.current?.({ lat: event.lngLat.lat, lon: event.lngLat.lng }))
        }
        map.addControl(new ml.NavigationControl({ showCompass: false }), 'top-left')

        pins.forEach((pin) => {
          const el = pinElement(pin)
          const marker = new ml.Marker({ element: el, anchor: pin.tone === 'stay' ? 'bottom' : 'center' })
            .setLngLat(lngLat(pin))
            .addTo(map)
          if (pin.tone === 'stay' || pin.tone === 'stop' || pin.number !== undefined) {
            el.addEventListener('click', (event) => {
              event.stopPropagation()
              onSelectRef.current?.(pin.id)
            })
          }
          pinEls.current.set(pin.id, { marker, el })
        })

        const bounds = new ml.LngLatBounds()
        pins.forEach((pin) => bounds.extend(lngLat(pin)))
        const fit = () => {
          if (pins.length === 0) return
          if (pins.length === 1) map.jumpTo({ center: lngLat(pins[0]), zoom: arc ? 8 : 14 })
          else map.fitBounds(bounds, { padding: 64, maxZoom: arc ? 8 : 15, duration: 0 })
        }
        fit()

        map.on('style.load', () => {
          if (cancelled) return
          // the box may have got its final size after the map was made: measure again, then frame the pins
          map.resize()
          if (!center) fit()
          brandMap(map)

          if (arc && pins.length >= 2) {
            const path = greatCircle(pins[0], pins[1]).map(lngLat)
            map.addSource('arc', {
              type: 'geojson',
              data: { type: 'Feature', properties: {}, geometry: { type: 'LineString', coordinates: path } },
            })
            map.addLayer({
              id: 'arc-line',
              type: 'line',
              source: 'arc',
              layout: { 'line-cap': 'round' },
              paint: { 'line-color': '#6e1a72', 'line-width': 3, 'line-dasharray': [0.1, 2.4] },
            })
          }

          map.addSource('legs', { type: 'geojson', data: { type: 'FeatureCollection', features: [] } })
          map.addLayer({
            id: 'legs-straight',
            type: 'line',
            source: 'legs',
            filter: ['==', ['get', 'kind'], 'straight'],
            layout: { 'line-cap': 'round' },
            paint: { 'line-color': '#6e1a72', 'line-width': 3, 'line-dasharray': [1, 2] },
          })
          map.addLayer({
            id: 'legs-route-casing',
            type: 'line',
            source: 'legs',
            filter: ['==', ['get', 'kind'], 'route'],
            layout: { 'line-cap': 'round', 'line-join': 'round' },
            paint: { 'line-color': '#ffffff', 'line-width': 10 },
          })
          map.addLayer({
            id: 'legs-route',
            type: 'line',
            source: 'legs',
            filter: ['==', ['get', 'kind'], 'route'],
            layout: { 'line-cap': 'round', 'line-join': 'round' },
            paint: { 'line-color': MAP_COLORS.route, 'line-width': 6 },
          })

          drawLegs.current = (next) => {
            const source = map.getSource('legs') as GeoJSONSource | undefined
            if (!source) return
            source.setData({
              type: 'FeatureCollection',
              features: next.map((leg) => {
                const route = leg.active && leg.path && leg.path.length > 1
                return {
                  type: 'Feature',
                  properties: { kind: route ? 'route' : 'straight' },
                  geometry: {
                    type: 'LineString',
                    coordinates: route ? leg.path!.map(lngLat) : [lngLat(leg.from), lngLat(leg.to)],
                  },
                }
              }),
            })
            legMarkers.current.forEach((marker) => marker.remove())
            legMarkers.current = next.filter((leg) => leg.label).map((leg) => {
              const mid =
                leg.active && leg.path && leg.path.length > 1
                  ? leg.path[Math.floor(leg.path.length / 2)]
                  : { lat: (leg.from.lat + leg.to.lat) / 2, lon: (leg.from.lon + leg.to.lon) / 2 }
              const tag = document.createElement('button')
              tag.type = 'button'
              tag.className = `leg-tag${leg.active ? ' leg-tag--active' : ''}`
              tag.textContent = leg.label
              tag.setAttribute('aria-pressed', String(Boolean(leg.active)))
              tag.addEventListener('click', (event) => {
                event.stopPropagation()
                onLegRef.current?.(leg.id)
              })
              return new ml.Marker({ element: tag, anchor: 'center' }).setLngLat(lngLat(mid)).addTo(map)
            })
          }
          drawLegs.current(latestLegs.current)
        })
      } catch {
        // no WebGL (or the library could not load): the page works without the picture
      }
    })()

    return () => {
      cancelled = true
      drawLegs.current = null
      legMarkers.current = []
      pinEls.current = new Map()
      mapRef.current?.remove()
      mapRef.current = null
    }
    // the pins are read from the signature, so a new array with the same places does not rebuild the map
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [signature])

  useEffect(() => {
    drawLegs.current?.(latestLegs.current)
  }, [legSignature])

  useEffect(() => {
    pinEls.current.forEach(({ el }, id) => el.classList.toggle('map-pin-wrap--active', id === selectedId))
    const picked = selectedId ? pinEls.current.get(selectedId) : undefined
    const map = mapRef.current
    if (picked && map) {
      map.flyTo({ center: picked.marker.getLngLat(), zoom: Math.max(map.getZoom(), 14), duration: 800 })
    }
  }, [selectedId, signature])

  // the big view: Escape closes it, and the page behind does not scroll while it is open
  useEffect(() => {
    if (!expanded) return
    const onKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setExpanded(false)
    }
    window.addEventListener('keydown', onKey)
    const before = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    return () => {
      window.removeEventListener('keydown', onKey)
      document.body.style.overflow = before
    }
  }, [expanded])

  // the box changed size: let the map measure it again
  useEffect(() => {
    const timer = window.setTimeout(() => mapRef.current?.resize(), 60)
    return () => window.clearTimeout(timer)
  }, [expanded])

  const drawn = pins.length > 0 || Boolean(center)
  return (
    <div className="route-map-slot" style={{ height }}>
      <div className={`route-map-frame${expanded ? ' route-map-frame--expanded' : ''}`}>
        <div ref={box} className="route-map" role="img" aria-label={description} />
        {drawn ? (
          <button type="button" className="route-map__expand" onClick={() => setExpanded((open) => !open)}>
            {expanded ? 'Shrink map' : 'Expand map'}
          </button>
        ) : null}
        {expanded && overlay ? <div className="route-map__overlay">{overlay}</div> : null}
      </div>
    </div>
  )
}

function pinElement(pin: MapPin): HTMLElement {
  const el = document.createElement('div')
  el.className = 'map-pin-wrap'
  if (pin.tone === 'stay') {
    const bubble = document.createElement('span')
    bubble.className = 'stay-pin'
    bubble.textContent = pin.label
    el.append(bubble)
  } else if (pin.tone === 'stop' || ((pin.tone === 'hotel' || pin.tone === 'airport') && pin.number !== undefined)) {
    const dot = document.createElement('span')
    dot.className = `stop-pin${pin.tone === 'hotel' || pin.tone === 'airport' ? ` stop-pin--${pin.tone}` : ''}`
    dot.textContent = pin.number === undefined ? '' : String(pin.number)
    const label = document.createElement('span')
    label.className = 'map-pin__label'
    label.textContent = pin.label
    el.append(dot, label)
  } else {
    const dot = document.createElement('span')
    dot.className = `map-pin map-pin--${pin.tone ?? 'to'}`
    const label = document.createElement('span')
    label.className = 'map-pin__label'
    label.textContent = pin.label
    el.append(dot, label)
  }
  return el
}
