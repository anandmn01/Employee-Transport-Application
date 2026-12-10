const RAW_BASE_URL = import.meta.env.VITE_API_BASE_URL || '';

export const API_BASE_URL = RAW_BASE_URL.replace(/\/+$/, '');

const XSRF_COOKIE_NAME = 'XSRF-TOKEN';
const STATE_CHANGING_METHODS = new Set(['POST', 'PUT', 'PATCH', 'DELETE']);

const NO_AUTO_LOGOUT_PATHS = new Set([
  '/api/auth/login',
  '/api/auth/bootstrap-admin',
  '/api/auth/change-password',
  '/api/auth/logout',
]);

export function readCookie(name) {
  if (typeof document === 'undefined' || !document.cookie) {
    return null;
  }
  const cookies = document.cookie.split(';');
  for (const raw of cookies) {
    const idx = raw.indexOf('=');
    if (idx < 0) continue;
    const key = raw.slice(0, idx).trim();
    if (key === name) {
      return decodeURIComponent(raw.slice(idx + 1).trim());
    }
  }
  return null;
}

export class ApiError extends Error {
  constructor(status, message, fieldErrors = null) {
    super(message || 'Request failed');
    this.name = 'ApiError';
    this.status = status;
    this.fieldErrors = fieldErrors || {};
  }
}

let onUnauthorizedCallback = null;

export function registerUnauthorizedHandler(handler) {
  onUnauthorizedCallback = handler;
}

export async function apiRequest(path, options = {}) {
  const {
    method = 'GET',
    body,
    headers = {},
    query,
  } = options;

  let url = `${API_BASE_URL}${path}`;
  if (query && typeof query === 'object') {
    const params = new URLSearchParams();
    Object.entries(query).forEach(([key, value]) => {
      if (value !== undefined && value !== null && value !== '') {
        params.append(key, String(value));
      }
    });
    const qs = params.toString();
    if (qs) {
      url += (url.includes('?') ? '&' : '?') + qs;
    }
  }

  const normalizedMethod = method.toUpperCase();
  const finalHeaders = {
    Accept: 'application/json',
    ...headers,
  };

  if (body !== undefined && !finalHeaders['Content-Type']) {
    finalHeaders['Content-Type'] = 'application/json';
  }

  if (STATE_CHANGING_METHODS.has(normalizedMethod)) {
    const csrfToken = readCookie(XSRF_COOKIE_NAME);
    if (csrfToken && !finalHeaders['X-XSRF-TOKEN']) {
      finalHeaders['X-XSRF-TOKEN'] = csrfToken;
    }
  }

  let response;
  try {
    response = await fetch(url, {
      method: normalizedMethod,
      headers: finalHeaders,
      credentials: 'include',
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
  } catch {
    const target = API_BASE_URL || 'same-origin /api proxy (API Gateway :8081)';
    throw new ApiError(
      0,
      `Unable to reach API Gateway (${target}). Verify backend services are running.`
    );
  }

  const contentType = response.headers.get('content-type') || '';
  let payload = null;

  if (contentType.includes('application/json')) {
    try {
      payload = await response.json();
    } catch {
      payload = null;
    }
  } else {
    const text = await response.text();
    payload = text ? { message: text } : null;
  }

  if (!response.ok) {
    if (response.status === 401 && !NO_AUTO_LOGOUT_PATHS.has(path)) {
      if (onUnauthorizedCallback) {
        onUnauthorizedCallback();
      }
    }

    const message =
      payload?.message ||
      payload?.error ||
      `Request failed with HTTP ${response.status}`;

    throw new ApiError(response.status, message, payload?.fieldErrors || null);
  }

  return payload;
}
