import { getApiBaseUrl } from '../api/client'

/**
 * The address a picture is shown from. The admin's uploads are kept by the backend and are written as /uploads/x.jpg;
 * the page may run on another address than the backend, so they get the backend's address in front. Other addresses
 * (and the pictures that come with the site) are left as they are.
 */
export function assetUrl(url: string): string {
  if (!url.startsWith('/uploads/')) return url
  const origin = getApiBaseUrl().replace(/\/api\/v\d+\/?$/, '').replace(/\/$/, '')
  return `${origin}${url}`
}
