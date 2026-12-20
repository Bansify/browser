import { REPORTS_API_BASE } from './reports.js'

const OAUTH_CLIENT_ID = 'browser'
const OAUTH_AUTHORIZE_URL = 'https://accounts.bansify.com/api/oauth/authorize'
const OAUTH_TOKEN_URL = 'https://accounts.bansify.com/api/oauth/token'
const OAUTH_REVOKE_URL = 'https://accounts.bansify.com/api/oauth/revoke'
const OAUTH_SCOPE = 'profile email'
const PKCE_SESSION_KEY = 'bansify_oauth_pkce_v1'

// Access token stays strictly in JS memory — never persisted to localStorage or sessionStorage.
let memoryAccessToken = ''
let memoryAdminInfo = null
const listeners = new Set()

function notifyListeners() {
  const snapshot = getAdminSession()
  for (const listener of listeners) {
    try {
      listener(snapshot)
    } catch {
      // Ignore subscriber errors
    }
  }
}

export function subscribeAdminSession(listener) {
  listeners.add(listener)
  return () => listeners.delete(listener)
}

export function getAdminSession() {
  return {
    accessToken: memoryAccessToken,
    isAdmin: Boolean(memoryAdminInfo?.isAdmin),
    emailMasked: memoryAdminInfo?.emailMasked || '',
    signedIn: Boolean(memoryAccessToken)
  }
}

export function getAccessToken() {
  return memoryAccessToken
}

function redirectUri() {
  return `${window.location.origin}/oauth/callback`
}

function base64Url(bytes) {
  let binary = ''
  for (const b of bytes) binary += String.fromCharCode(b)
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
}

async function createPkcePair() {
  const verifierBytes = new Uint8Array(48)
  crypto.getRandomValues(verifierBytes)
  const verifier = base64Url(verifierBytes)
  const challengeBytes = new Uint8Array(
    await crypto.subtle.digest('SHA-256', new TextEncoder().encode(verifier))
  )
  const challenge = base64Url(challengeBytes)
  const stateBytes = new Uint8Array(24)
  crypto.getRandomValues(stateBytes)
  const state = base64Url(stateBytes)
  return { verifier, challenge, state }
}

export async function beginAdminOAuthLogin(returnPath = '/reports') {
  const pkce = await createPkcePair()
  try {
    window.sessionStorage.setItem(
      PKCE_SESSION_KEY,
      JSON.stringify({ verifier: pkce.verifier, state: pkce.state, returnPath })
    )
  } catch {
    throw new Error('Unable to start sign-in in this browser context.')
  }

  const params = new URLSearchParams({
    client_id: OAUTH_CLIENT_ID,
    redirect_uri: redirectUri(),
    response_type: 'code',
    scope: OAUTH_SCOPE,
    code_challenge: pkce.challenge,
    code_challenge_method: 'S256',
    state: pkce.state
  })
  window.location.assign(`${OAUTH_AUTHORIZE_URL}?${params.toString()}`)
}

export async function completeOAuthCallbackIfPresent() {
  if (window.location.pathname.replace(/\/+$/, '') !== '/oauth/callback') {
    return { handled: false }
  }

  const params = new URLSearchParams(window.location.search)
  const code = params.get('code') || ''
  const state = params.get('state') || ''
  const oauthError = params.get('error') || ''

  let stored = null
  try {
    const raw = window.sessionStorage.getItem(PKCE_SESSION_KEY)
    window.sessionStorage.removeItem(PKCE_SESSION_KEY)
    stored = raw ? JSON.parse(raw) : null
  } catch {
    stored = null
  }

  const targetPath = '/reports'
  // Always clear authorization code and state from browser URL immediately.
  window.history.replaceState({}, '', targetPath)

  if (oauthError) {
    return { handled: true, ok: false, returnPath: targetPath, error: 'Sign-in was cancelled or denied.' }
  }
  if (!code || !state || !stored || stored.state !== state || !stored.verifier) {
    return { handled: true, ok: false, returnPath: targetPath, error: 'Sign-in session expired. Please try again.' }
  }

  const form = new URLSearchParams({
    grant_type: 'authorization_code',
    client_id: OAUTH_CLIENT_ID,
    code,
    redirect_uri: redirectUri(),
    code_verifier: stored.verifier
  })

  try {
    const res = await fetch(OAUTH_TOKEN_URL, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/x-www-form-urlencoded',
        Accept: 'application/json'
      },
      body: form.toString()
    })
    const data = await res.json().catch(() => null)
    if (!res.ok || !data?.access_token) {
      return { handled: true, ok: false, returnPath: targetPath, error: data?.error_description || 'Could not complete sign-in.' }
    }

    memoryAccessToken = String(data.access_token)
    const adminCheck = await verifyAdminSession(memoryAccessToken)
    if (!adminCheck.ok) {
      memoryAdminInfo = { isAdmin: false, emailMasked: '' }
      notifyListeners()
      return { handled: true, ok: false, returnPath: targetPath, error: adminCheck.message }
    }

    memoryAdminInfo = { isAdmin: true, emailMasked: adminCheck.emailMasked || '' }
    notifyListeners()
    return { handled: true, ok: true, returnPath: targetPath }
  } catch {
    return { handled: true, ok: false, returnPath: targetPath, error: 'Unable to reach Bansify Accounts right now.' }
  }
}

export async function verifyAdminSession(token = memoryAccessToken) {
  if (!token) return { ok: false, message: 'Not signed in.' }
  const res = await fetch(`${REPORTS_API_BASE}/v1/admin/me`, {
    method: 'GET',
    headers: {
      Authorization: `Bearer ${token}`,
      Accept: 'application/json'
    },
    cache: 'no-store'
  })
  const data = await res.json().catch(() => null)
  if (!res.ok || !data?.ok || !data?.isAdmin) {
    return {
      ok: false,
      message: res.status === 403
        ? 'This Bansify account does not have admin access.'
        : (data?.message || 'Admin verification failed.')
    }
  }
  return { ok: true, emailMasked: data.emailMasked || '' }
}

export async function signOutAdmin() {
  const token = memoryAccessToken
  memoryAccessToken = ''
  memoryAdminInfo = null
  notifyListeners()
  if (token) {
    try {
      await fetch(OAUTH_REVOKE_URL, {
        method: 'POST',
        headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
        body: new URLSearchParams({ token, client_id: OAUTH_CLIENT_ID }).toString()
      })
    } catch {
      // Ignore revoke network errors after clearing local state
    }
  }
}
