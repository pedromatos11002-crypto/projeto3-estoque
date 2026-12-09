export const BASE_URL = '/api'

const DEFAULT_TIMEOUT = import.meta.env.DEV ? 15000 : 90000
let csrfRequest = null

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

function getCsrfCookie() {
  const match = document.cookie.match(/(?:^|;\s*)XSRF-TOKEN=([^;]+)/)
  return match ? decodeURIComponent(match[1]) : null
}

async function ensureCsrfToken() {
  const existing = getCsrfCookie()
  if (existing) return existing

  if (!csrfRequest) {
    csrfRequest = fetch(`${BASE_URL}/auth/csrf`, {
      method: 'GET',
      credentials: 'same-origin',
      cache: 'no-store',
    }).then(async (response) => {
      if (!response.ok) throw new Error('Não foi possível iniciar a proteção da sessão.')
      const token = getCsrfCookie()
      if (!token) throw new Error('O servidor não forneceu o token de proteção da sessão.')
      return token
    }).finally(() => {
      csrfRequest = null
    })
  }

  return csrfRequest
}

export async function request(path, options = {}, timeout = DEFAULT_TIMEOUT) {
  const url = `${BASE_URL}${path}`
  const method = (options.method || 'GET').toUpperCase()
  const headers = new Headers(options.headers || {})
  const controller = new AbortController()
  const id = setTimeout(() => controller.abort(), timeout)

  try {
    if (!['GET', 'HEAD', 'OPTIONS', 'TRACE'].includes(method)) {
      headers.set('X-XSRF-TOKEN', await ensureCsrfToken())
    }

    const response = await fetch(url, {
      ...options,
      method,
      headers,
      credentials: 'same-origin',
      cache: options.cache || 'no-store',
      signal: controller.signal,
    })

    if (response.status === 401 && !url.endsWith('/auth/login')
        && !url.endsWith('/auth/cadastro-administrador')
        && !url.endsWith('/auth/csrf') && !url.endsWith('/auth/logout')) {
      window.dispatchEvent(new Event('auth:expired'))
    }

    return response
  } catch (error) {
    if (error.name === 'AbortError') throw new Error('Tempo limite de requisição atingido.')
    throw error
  } finally {
    clearTimeout(id)
  }
}

async function checked(path, options) {
  const response = await request(path, options)
  const data = await parseBody(response)
  if (!response.ok) {
    throw new ApiError(data?.message || `${options.method || 'GET'} ${path} falhou (${response.status})`, response.status, data)
  }
  return data
}

export async function get(path) {
  return checked(path, { method: 'GET' })
}

export async function post(path, body) {
  return checked(path, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body ?? {}),
  })
}

export async function put(path, body) {
  return checked(path, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
}

export async function del(path) {
  return checked(path, { method: 'DELETE' })
}

export async function patch(path, body) {
  return checked(path, {
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
}
