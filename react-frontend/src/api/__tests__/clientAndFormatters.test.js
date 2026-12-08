import { describe, expect, it, vi, beforeEach } from 'vitest';
import {
  formatDirection,
  formatShift,
  getAllowedNextStatuses,
  getInitials,
  getStatusVariant,
} from '../../utils/formatters';
import {
  ApiError,
  apiRequest,
  registerUnauthorizedHandler,
  setStoredToken,
} from '../client';

describe('formatters', () => {
  it('formats shifts, directions, status styles, and initials', () => {
    expect(formatShift('S1')).toBe('S1 · Morning');
    expect(formatShift('S2')).toBe('S2 · Evening');
    expect(formatDirection('TO_OFFICE')).toBe('To Office');
    expect(formatDirection('FROM_OFFICE')).toBe('From Office');
    expect(getStatusVariant('PLANNING')).toBe('badge-warning');
    expect(getStatusVariant('COMPLETED')).toBe('badge-success');
    expect(getInitials('Ananya Sharma')).toBe('AS');
  });

  it('returns valid workflow transitions matching TripService state machine', () => {
    expect(getAllowedNextStatuses('PLANNING')).toEqual(['ASSIGNED', 'CANCELLED']);
    expect(getAllowedNextStatuses('ASSIGNED')).toEqual(['IN_PROGRESS', 'CANCELLED']);
    expect(getAllowedNextStatuses('IN_PROGRESS')).toEqual(['COMPLETED']);
    expect(getAllowedNextStatuses('COMPLETED')).toEqual([]);
    expect(getAllowedNextStatuses('CANCELLED')).toEqual([]);
  });
});

describe('apiRequest', () => {
  beforeEach(() => {
    const store = new Map();
    vi.stubGlobal('localStorage', {
      getItem: (k) => store.get(k) ?? null,
      setItem: (k, v) => store.set(k, String(v)),
      removeItem: (k) => store.delete(k),
    });
    registerUnauthorizedHandler(null);
  });

  it('attaches Bearer token and parses structured backend fieldErrors', async () => {
    setStoredToken('jwt-abc');
    const onUnauthorized = vi.fn();
    registerUnauthorizedHandler(onUnauthorized);

    vi.stubGlobal(
      'fetch',
      vi.fn(async () => ({
        ok: false,
        status: 400,
        headers: new Headers({ 'content-type': 'application/json' }),
        json: async () => ({
          status: 400,
          message: 'Validation failed.',
          fieldErrors: { phone: 'Phone must contain exactly 10 digits' },
        }),
      }))
    );

    await expect(apiRequest('/api/employees', { method: 'POST', body: {} })).rejects.toMatchObject({
      name: 'ApiError',
      status: 400,
      message: 'Validation failed.',
      fieldErrors: { phone: 'Phone must contain exactly 10 digits' },
    });

    expect(fetch).toHaveBeenCalledTimes(1);
    const [, init] = fetch.mock.calls[0];
    expect(init.headers.Authorization).toBe('Bearer jwt-abc');
    expect(onUnauthorized).not.toHaveBeenCalled();
  });

  it('clears token on protected 401 but keeps session on change-password 401', async () => {
    setStoredToken('jwt-abc');
    const onUnauthorized = vi.fn();
    registerUnauthorizedHandler(onUnauthorized);

    vi.stubGlobal(
      'fetch',
      vi.fn(async () => ({
        ok: false,
        status: 401,
        headers: new Headers({ 'content-type': 'application/json' }),
        json: async () => ({ status: 401, message: 'Current password is incorrect.' }),
      }))
    );

    await expect(
      apiRequest('/api/auth/change-password', { method: 'PUT', body: {} })
    ).rejects.toBeInstanceOf(ApiError);
    expect(onUnauthorized).not.toHaveBeenCalled();

    await expect(apiRequest('/api/trips/my')).rejects.toBeInstanceOf(ApiError);
    expect(onUnauthorized).toHaveBeenCalledTimes(1);
  });
});
