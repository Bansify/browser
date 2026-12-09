/**
 * Reads the newest published release of Bansify/browser from the public GitHub API and
 * maps its assets to the four platforms this site offers.
 *
 * The API allows 60 unauthenticated calls per hour per IP, so the result is cached in
 * sessionStorage for ten minutes. If the call fails (rate limit, offline, GitHub down),
 * every link falls back to the releases page, which always resolves to the latest build.
 */

export const REPO = 'Bansify/browser'
export const RELEASES_PAGE = `https://github.com/${REPO}/releases`
export const LATEST_PAGE = `${RELEASES_PAGE}/latest`
const API_URL = `https://api.github.com/repos/${REPO}/releases/latest`
const CACHE_KEY = 'bansify-browser-release'
const CACHE_TTL_MS = 10 * 60 * 1000

export const PLATFORMS = {
  android: {
    id: 'android',
    label: 'Android TV, Google TV, phone, tablet',
    short: 'Android',
    match: (name) => name.endsWith('-Release.apk') || name.endsWith('-Debug.apk'),
    fallbackLabel: 'Download APK'
  },
  linux: {
    id: 'linux',
    label: 'Linux (.deb)',
    short: 'Linux',
    match: (name) => name.endsWith('.deb'),
    fallbackLabel: 'Download .deb'
  },
  linuxArchive: {
    id: 'linuxArchive',
    label: 'Linux (universal .tar.gz)',
    short: 'Linux archive',
    match: (name) => name.includes('linux') && name.endsWith('.tar.gz'),
    fallbackLabel: 'Download .tar.gz'
  },
  windows: {
    id: 'windows',
    label: 'Windows 10 / 11',
    short: 'Windows',
    match: (name) => name.includes('windows') && name.endsWith('.zip'),
    fallbackLabel: 'Download .zip'
  },
  macos: {
    id: 'macos',
    label: 'macOS (Apple Silicon and Intel)',
    short: 'macOS',
    match: (name) => name.includes('macos') && name.endsWith('.zip'),
    fallbackLabel: 'Download .zip'
  }
}

export function detectPlatform() {
  const ua = navigator.userAgent.toLowerCase()
  if (ua.includes('android')) return 'android'
  if (ua.includes('win')) return 'windows'
  if (ua.includes('mac')) return 'macos'
  if (ua.includes('linux') || ua.includes('x11')) return 'linux'
  return 'android'
}

export function formatBytes(bytes) {
  if (!bytes && bytes !== 0) return ''
  const mb = bytes / (1024 * 1024)
  if (mb >= 1) return `${mb.toFixed(1)} MB`
  return `${Math.max(1, Math.round(bytes / 1024))} KB`
}

export function formatDate(iso) {
  if (!iso) return ''
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) return ''
  return date.toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' })
}

function readCache() {
  try {
    const raw = sessionStorage.getItem(CACHE_KEY)
    if (!raw) return null
    const parsed = JSON.parse(raw)
    if (!parsed || Date.now() - parsed.at > CACHE_TTL_MS) return null
    return parsed.data
  } catch {
    return null
  }
}

function writeCache(data) {
  try {
    sessionStorage.setItem(CACHE_KEY, JSON.stringify({ at: Date.now(), data }))
  } catch {
    /* storage can be disabled; the page still works */
  }
}

function normalise(json) {
  const assets = Array.isArray(json.assets) ? json.assets : []
  const files = assets.map((asset) => ({
    name: asset.name,
    url: asset.browser_download_url,
    size: asset.size,
    sizeLabel: formatBytes(asset.size),
    downloads: asset.download_count
  }))

  const byPlatform = {}
  for (const platform of Object.values(PLATFORMS)) {
    const file = files.find((item) => platform.match(item.name))
    byPlatform[platform.id] = file || null
  }

  return {
    version: String(json.tag_name || '').replace(/^v/, ''),
    tag: json.tag_name || '',
    name: json.name || json.tag_name || '',
    publishedAt: json.published_at || '',
    publishedLabel: formatDate(json.published_at),
    pageUrl: json.html_url || LATEST_PAGE,
    body: json.body || '',
    files,
    byPlatform,
    primary: byPlatform.android || files[0] || null
  }
}

export async function fetchLatestRelease() {
  const cached = readCache()
  if (cached) return cached

  const response = await fetch(API_URL, {
    headers: { Accept: 'application/vnd.github+json' },
    cache: 'no-store'
  })
  if (!response.ok) throw new Error(`GitHub API returned ${response.status}`)
  const json = await response.json()
  const data = normalise(json)
  writeCache(data)
  return data
}

export function downloadUrlFor(release, platformId) {
  if (!release) return LATEST_PAGE
  const platform = PLATFORMS[platformId]
  const file = platform ? release.byPlatform[platform.id] : null
  return file ? file.url : release.pageUrl || LATEST_PAGE
}
