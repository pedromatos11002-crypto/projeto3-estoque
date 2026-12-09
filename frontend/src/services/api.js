const DEFAULT_API_URL = import.meta.env.DEV
  ? 'http://localhost:8082/api'
  : 'https://projeto3-estoque-backend.onrender.com/api'

export const BASE_URL = (import.meta.env.VITE_API_BASE_URL || DEFAULT_API_URL).replace(/\/+$/, '')

const DEFAULT_TIMEOUT = import.meta.env.DEV ? 15000 : 90000

export class ApiError extends Error {
  constructor(message, status, data) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.data = data
  }
}

async function parseBody(res) {
  const text = await res.text()

  try {
    return text ? JSON.parse(text) : null
  } catch {
    return text
  }
}

function getAuthToken() {
  try {
    return localStorage.getItem('auth_token')
  } catch {
    return null
  }
}

async function fetchWithTimeout(url, options = {}, timeout = DEFAULT_TIMEOUT) {
  const controller = new AbortController()
  const id = setTimeout(() => controller.abort(), timeout)

  try {
    const token = getAuthToken()
    const headers = { ...(options.headers || {}) }
    if (token) headers['Authorization'] = `Bearer ${token}`

    const res = await fetch(url, { ...options, headers, signal: controller.signal })
    clearTimeout(id)
    if (res.status === 401 && token && !url.endsWith('/auth/login')) {
      try {
        localStorage.removeItem('auth_token')
        localStorage.removeItem('auth_user')
      } catch {}
      window.dispatchEvent(new Event('auth:expired'))
    }
    return res
  } catch (err) {
    clearTimeout(id)
    if (err.name === 'AbortError') {
      throw new Error('Tempo limite de requisição atingido.')
    }
    throw err
  }
}

export async function get(path) {
  const res = await fetchWithTimeout(`${BASE_URL}${path}`)

  const data = await parseBody(res)

  if (!res.ok) {
    throw new ApiError(data?.message || `GET ${path} falhou (${res.status})`, res.status, data)
  }

  return data
}

export async function post(path, body) {
  const res = await fetchWithTimeout(`${BASE_URL}${path}`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    body: JSON.stringify(body),
  })

  const data = await parseBody(res)

  if (!res.ok) {
    throw new ApiError(data?.message || `POST ${path} falhou (${res.status})`, res.status, data)
  }

  return data
}

export async function put(path, body) {
  const res = await fetchWithTimeout(`${BASE_URL}${path}`, {
    method: 'PUT',
    headers: {
      'Content-Type': 'application/json',
    },
    body: JSON.stringify(body),
  })

  const data = await parseBody(res)

  if (!res.ok) {
    throw new ApiError(data?.message || `PUT ${path} falhou (${res.status})`, res.status, data)
  }

  return data
}

export async function del(path) {
  const res = await fetchWithTimeout(`${BASE_URL}${path}`, {
    method: 'DELETE',
  })

  const data = await parseBody(res)

  if (!res.ok) {
    throw new ApiError(data?.message || `DELETE ${path} falhou (${res.status})`, res.status, data)
  }

  return data
}

export async function patch(path, body) {
  const res = await fetchWithTimeout(`${BASE_URL}${path}`, {
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })

  const data = await parseBody(res)

  if (!res.ok) {
    throw new ApiError(data?.message || `PATCH ${path} falhou (${res.status})`, res.status, data)
  }

  return data
}