import { useEffect, useMemo, useState } from 'react'
import {
  TRAVEL_MODE_LABELS,
  directionsUrl,
  distanceKm,
  estimateMinutes,
  formatKm,
  formatMinutes,
  type LatLon,
  type TravelMode,
} from '../../lib/geo'
import { fetchRoute, type RoadRoute } from '../../lib/routing'
import { RouteMap, type MapLeg, type MapPin } from './RouteMap'

export interface Stop extends LatLon {
  id: string
  name: string
  /** The number shown in the pin; the stops without a place are simply not given to this component. */
  number?: number
  tone?: MapPin['tone']
}

const MODES: TravelMode[] = ['walking', 'driving', 'transit']

/**
 * Stops on a map with a tag on the way between each two that follow each other. The tag says the straight-line
 * distance and an estimated time; a click on it asks for the real road route, draws it in red and opens a small
 * panel to switch between walking and driving, or to open the directions in Google Maps for public transport.
 */
export function StopsMap({
  stops,
  description,
  height = 340,
  selectedId,
  onSelect,
  connect = true,
  compact = false,
  legId,
  onLegChange,
}: {
  stops: Stop[]
  description: string
  height?: number
  selectedId?: string | null
  onSelect?: (id: string) => void
  /** Draw the distance tags and the route between stops that follow each other (false: only the places). */
  connect?: boolean
  /**
   * A calm map: the legs are thin lines and only the chosen one carries its tag, route and way of travelling. The
   * legs are chosen from a row of small buttons under the map instead of from tags on the map.
   */
  compact?: boolean
  /** The chosen leg, when the page keeps it (ids look like `fromId>toId`). */
  legId?: string | null
  onLegChange?: (id: string | null) => void
}) {
  const [innerLeg, setInnerLeg] = useState<string | null>(null)
  const openLeg = legId !== undefined ? legId : innerLeg
  const setOpenLeg = (next: string | null | ((current: string | null) => string | null)) => {
    const value = typeof next === 'function' ? next(openLeg) : next
    setInnerLeg(value)
    onLegChange?.(value)
  }
  const [chosenMode, setMode] = useState<TravelMode | null>(null)
  // nobody chose yet: walk when it is close, drive when it is far
  const modeFor = (km: number): TravelMode => chosenMode ?? (km > 3 ? 'driving' : 'walking')
  const [route, setRoute] = useState<{ key: string; data: RoadRoute } | null>(null)
  const [failed, setFailed] = useState<string | null>(null)
  const [bigMap, setBigMap] = useState(false)

  // the parent may hand over a new array with the same stops on every render
  const stopsKey = JSON.stringify(stops)
  const pairs = useMemo(() => {
    const list = JSON.parse(stopsKey) as Stop[]
    if (!connect) return []
    return list.slice(0, -1).map((from, index) => ({
      id: `${from.id}>${list[index + 1].id}`,
      from,
      to: list[index + 1],
    }))
  }, [stopsKey, connect])
  const active = pairs.find((pair) => pair.id === openLeg) ?? null
  const mode: TravelMode = active ? modeFor(distanceKm(active.from, active.to)) : (chosenMode ?? 'walking')
  const key = active ? `${active.id}:${mode}` : null
  const road = route && route.key === key ? route.data : null

  useEffect(() => {
    if (!active || mode === 'transit') return
    let ignore = false
    fetchRoute(active.from, active.to, mode)
      .then((data) => {
        if (!ignore) {
          setFailed(null)
          setRoute({ key: `${active.id}:${mode}`, data })
        }
      })
      .catch((error: unknown) => {
        if (!ignore) setFailed(error instanceof Error ? error.message : 'The route could not be loaded.')
      })
    return () => {
      ignore = true
    }
  }, [active, mode])

  const legs: MapLeg[] = pairs.map((pair) => {
    const km = distanceKm(pair.from, pair.to)
    const isActive = pair.id === openLeg
    const legMode = modeFor(km)
    const label =
      isActive && road
        ? `${formatMinutes(road.minutes)} · ${formatKm(road.distanceKm)}`
        : `${formatKm(km)} · about ${formatMinutes(estimateMinutes(km, legMode === 'transit' ? 'walking' : legMode))}`
    return {
      id: pair.id,
      from: pair.from,
      to: pair.to,
      label: compact && !isActive ? '' : label,
      active: isActive,
      path: isActive && road ? road.path : undefined,
    }
  })

  const pins: MapPin[] = stops.map((stop) => ({
    id: stop.id,
    label: stop.name,
    lat: stop.lat,
    lon: stop.lon,
    tone: stop.tone ?? 'stop',
    number: stop.number,
  }))

  // the same panel sits below the map, and on the map while it is open big
  const legPanel = active ? (
    <div className="map-leg-panel">
      <span className="map-leg-panel__title">
        {active.from.name} to {active.to.name}
      </span>
      <span className="map-leg-panel__modes" role="group" aria-label="How to get there">
        {MODES.map((option) => (
          <button key={option} type="button" aria-pressed={mode === option} onClick={() => setMode(option)}>
            {TRAVEL_MODE_LABELS[option]}
          </button>
        ))}
      </span>
      <a
        href={directionsUrl(active.from, active.to, mode)}
        target="_blank"
        rel="noreferrer"
      >
        Open directions in Google Maps
      </a>
      <p className="map-leg-panel__note" role="status">
        {mode === 'transit'
          ? 'Public transport times change by the hour, so Google Maps shows the lines that run when you travel.'
          : failed
            ? failed
            : road
              ? 'The red line is the road route.'
              : 'Loading the road route…'}
      </p>
    </div>
  ) : null

  return (
    <div className="stops-map">
      <RouteMap
        pins={pins}
        arc={false}
        legs={legs}
        description={description}
        height={height}
        selectedId={selectedId}
        onSelect={onSelect}
        overlay={legPanel}
        onExpandedChange={setBigMap}
        onLegClick={(id) => {
          setFailed(null)
          setOpenLeg((current) => (current === id ? null : id))
        }}
      />
      {compact && pairs.length > 0 ? (
        <div className="leg-chips" role="group" aria-label="Distances between the stops">
          {pairs.map((pair) => {
            const km = distanceKm(pair.from, pair.to)
            const number = (stop: Stop) => stop.number ?? stops.findIndex((item) => item.id === stop.id) + 1
            return (
              <button
                key={pair.id}
                type="button"
                className={`leg-chip${pair.id === openLeg ? ' leg-chip--active' : ''}`}
                aria-pressed={pair.id === openLeg}
                onClick={() => {
                  setFailed(null)
                  setOpenLeg((current) => (current === pair.id ? null : pair.id))
                }}
              >
                {number(pair.from)} → {number(pair.to)} · {formatKm(km)}
              </button>
            )
          })}
        </div>
      ) : null}
      {!bigMap ? legPanel : null}
    </div>
  )
}
