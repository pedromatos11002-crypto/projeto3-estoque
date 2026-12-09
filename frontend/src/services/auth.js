import { get, patch, post } from './api'

const USER_KEY = 'auth_user'

try {
  // Remove JWTs left by versions that stored credentials in localStorage.
  localStorage.removeItem('auth_token')
} catch {}

function saveUser(user) {
  try {
    if (user) localStorage.setItem(USER_KEY, JSON.stringify(user))
    else localStorage.removeItem(USER_KEY)
  } catch {}
}

export async function login(email, senha) {
  const res = await post('/auth/login', { email, senha })
  saveUser(res?.user)
  if (res?.user) window.dispatchEvent(new Event('auth:authenticated'))
  return res
}

export async function registerAdministrator(data) {
  return post('/auth/cadastro-administrador', data)
}

export function logout() {
  clearUser()
  return post('/auth/logout', {}).catch(() => null)
}

export function clearUser() {
  saveUser(null)
  try { localStorage.removeItem('auth_token') } catch {}
}

export function getUser() {
  try { return JSON.parse(localStorage.getItem(USER_KEY)) } catch { return null }
}

export function isAuthenticated() {
  // This is only a UI hint; the HttpOnly cookie is validated by /auth/me.
  return !!getUser()
}

export async function currentUser() {
  const user = await get('/auth/me')
  saveUser(user)
  return user
}

export async function updateProfile(profile) {
  const res = await patch('/auth/me', profile)
  saveUser(res?.user)
  return res?.user
}
