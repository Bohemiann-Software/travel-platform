import type { Map as MlMap } from 'maplibre-gl'

/**
 * The base map: OpenFreeMap's light "positron" vector style (OpenStreetMap data, no key needed), recoloured at
 * run time with the palette of the site. The colours live here and nowhere else.
 */
export const MAP_STYLE_URL = 'https://tiles.openfreemap.org/styles/positron'

export const MAP_COLORS = {
  land: '#fbf0df',
  landuse: '#f4e6d0',
  water: '#d9c6e6',
  park: '#fbe9a6',
  building: '#efe3ee',
  street: '#ffffff',
  streetCasing: 'rgba(42, 15, 46, 0.10)',
  mainRoad: '#ffdd23',
  mainRoadCasing: 'rgba(42, 15, 46, 0.22)',
  rail: '#e4d3e6',
  boundary: 'rgba(110, 26, 114, 0.35)',
  text: '#2a0f2e',
  textHalo: '#fff7ec',
  path: '#e3cfb4',
  waterText: '#6e1a72',
  /** The route the traveller asked for, and the colour of its casing. */
  route: '#ff5a52',
} as const

type Paint = [property: string, value: string][]

function paintFor(layer: { id: string; type: string; 'source-layer'?: string }): Paint | null {
  const id = layer.id.toLowerCase()
  const source = (layer['source-layer'] ?? '').toLowerCase()
  const c = MAP_COLORS

  switch (layer.type) {
    case 'background':
      return [['background-color', c.land]]
    case 'fill': {
      if (source === 'water' || id.includes('water')) return [['fill-color', c.water]]
      if (id.includes('glacier') || id.includes('ice_shelf')) return [['fill-color', c.street]]
      if (source === 'park' || source === 'landcover' || id.includes('park') || id.includes('wood') || id.includes('grass'))
        return [['fill-color', c.park]]
      if (source === 'building' || id.includes('building')) return [['fill-color', c.building]]
      if (source === 'aeroway' || id.includes('aeroway')) return [['fill-color', c.building]]
      if (source === 'landuse' || id.includes('landuse')) return [['fill-color', c.landuse]]
      return null
    }
    case 'fill-extrusion':
      return [['fill-extrusion-color', c.building]]
    case 'line': {
      if (source === 'waterway' || id.includes('waterway')) return [['line-color', c.water]]
      if (source === 'boundary' || id.includes('boundary')) return [['line-color', c.boundary]]
      if (id.includes('rail') || id.includes('transit')) return [['line-color', c.rail]]
      if (id.includes('path') || id.includes('pier')) return [['line-color', c.path]]
      if (source === 'transportation' || id.includes('highway') || id.includes('road') || id.includes('bridge') || id.includes('tunnel')) {
        const casing = id.includes('casing')
        // bridges are drawn like the main roads, in yellow
        const main = id.includes('bridge') || /motorway|trunk|primary|secondary|major/.test(id)
        if (casing) return [['line-color', main ? c.mainRoadCasing : c.streetCasing]]
        return [['line-color', main ? c.mainRoad : c.street]]
      }
      return null
    }
    case 'symbol': {
      const water = id.includes('water') || id.includes('ocean') || id.includes('sea')
      return [
        ['text-color', water ? c.waterText : c.text],
        ['text-halo-color', c.textHalo],
      ]
    }
    default:
      return null
  }
}

/** Repaints the loaded style in the site colours; a layer the style does not know is left as it is. */
export function brandMap(map: MlMap): void {
  const loose = map as unknown as { setPaintProperty: (id: string, name: string, value: unknown) => void }
  const layers = map.getStyle().layers ?? []
  for (const layer of layers) {
    const id = layer.id.toLowerCase()
    try {
      if (layer.type === 'symbol' && (id.includes('poi') || id.includes('housenumber') || id.includes('shield'))) {
        map.setLayoutProperty(layer.id, 'visibility', 'none')
        continue
      }
      const paint = paintFor(layer as { id: string; type: string; 'source-layer'?: string })
      paint?.forEach(([property, value]) => loose.setPaintProperty(layer.id, property, value))
    } catch {
      // a property this layer cannot take: keep the style's own colour
    }
  }
}
