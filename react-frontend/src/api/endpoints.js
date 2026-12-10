import { apiRequest } from './client';

export const healthApi = {
  getGatewayHealth: () => apiRequest('/actuator/health', { skipAuth: true }),
};

export const authApi = {
  login: (payload) =>
    apiRequest('/api/auth/login', {
      method: 'POST',
      body: payload,
      skipAuth: true,
    }),

  logout: () =>
    apiRequest('/api/auth/logout', {
      method: 'POST',
    }),

  bootstrapAdmin: (bootstrapSecret, password) =>
    apiRequest('/api/auth/bootstrap-admin', {
      method: 'POST',
      headers: { 'X-Admin-Bootstrap-Secret': bootstrapSecret },
      body: { password },
      skipAuth: true,
    }),

  getCurrentUser: () => apiRequest('/api/auth/me'),

  changePassword: (payload) =>
    apiRequest('/api/auth/change-password', {
      method: 'PUT',
      body: payload,
    }),

  createAccount: (payload) =>
    apiRequest('/api/auth/accounts', {
      method: 'POST',
      body: payload,
    }),

  resetEmployeePassword: (employeeCode, newPassword) =>
    apiRequest(
      `/api/auth/accounts/${encodeURIComponent(employeeCode)}/password`,
      {
        method: 'PUT',
        body: { newPassword },
      }
    ),
};

export const employeeApi = {
  getMe: () => apiRequest('/api/employees/me'),
  getAll: () => apiRequest('/api/employees'),
  getActive: () => apiRequest('/api/employees/active'),
  getPage: (params) => apiRequest('/api/employees/page', { query: params }),
  getByPickupArea: (pickupAreaId) =>
    apiRequest(`/api/employees/active/pickup-area/${pickupAreaId}`),
  create: (payload) =>
    apiRequest('/api/employees', { method: 'POST', body: payload }),
  update: (id, payload) =>
    apiRequest(`/api/employees/${id}`, { method: 'PUT', body: payload }),
  deactivate: (id) =>
    apiRequest(`/api/employees/${id}/deactivate`, { method: 'PATCH' }),
  reactivate: (id) =>
    apiRequest(`/api/employees/${id}/reactivate`, { method: 'PATCH' }),
};

export const pickupAreaApi = {
  getAll: () => apiRequest('/api/pickup-areas'),
  getActive: () => apiRequest('/api/pickup-areas/active'),
  create: (payload) =>
    apiRequest('/api/pickup-areas', { method: 'POST', body: payload }),
  update: (id, payload) =>
    apiRequest(`/api/pickup-areas/${id}`, { method: 'PUT', body: payload }),
  deactivate: (id) =>
    apiRequest(`/api/pickup-areas/${id}/deactivate`, { method: 'PATCH' }),
  reactivate: (id) =>
    apiRequest(`/api/pickup-areas/${id}/reactivate`, { method: 'PATCH' }),
};

export const driverApi = {
  getAll: () => apiRequest('/api/drivers'),
  getActive: () => apiRequest('/api/drivers/active'),
  getPage: (params) => apiRequest('/api/drivers/page', { query: params }),
  create: (payload) =>
    apiRequest('/api/drivers', { method: 'POST', body: payload }),
  update: (id, payload) =>
    apiRequest(`/api/drivers/${id}`, { method: 'PUT', body: payload }),
  deactivate: (id) =>
    apiRequest(`/api/drivers/${id}/deactivate`, { method: 'PATCH' }),
  reactivate: (id) =>
    apiRequest(`/api/drivers/${id}/reactivate`, { method: 'PATCH' }),
};

export const vehicleApi = {
  getAll: () => apiRequest('/api/vehicles'),
  getActive: () => apiRequest('/api/vehicles/active'),
  getPage: (params) => apiRequest('/api/vehicles/page', { query: params }),
  create: (payload) =>
    apiRequest('/api/vehicles', { method: 'POST', body: payload }),
  update: (id, payload) =>
    apiRequest(`/api/vehicles/${id}`, { method: 'PUT', body: payload }),
  deactivate: (id) =>
    apiRequest(`/api/vehicles/${id}/deactivate`, { method: 'PATCH' }),
  reactivate: (id) =>
    apiRequest(`/api/vehicles/${id}/reactivate`, { method: 'PATCH' }),
};

export const tripApi = {
  getFiltered: (params) => apiRequest('/api/trips', { query: params }),
  getPage: (params) => apiRequest('/api/trips/page', { query: params }),
  getStats: () => apiRequest('/api/trips/stats'),
  getAvailability: (params) =>
    apiRequest('/api/trips/availability', { query: params }),
  getOutbox: () => apiRequest('/api/trips/outbox'),
  getMyTrips: () => apiRequest('/api/trips/my'),
  getMyTripsPage: (params) => apiRequest('/api/trips/my/page', { query: params }),
  getById: (id) => apiRequest(`/api/trips/${id}`),
  getPassengers: (tripId) => apiRequest(`/api/trips/${tripId}/passengers`),
  create: (payload) =>
    apiRequest('/api/trips', { method: 'POST', body: payload }),
  previewGroups: (params) =>
    apiRequest('/api/trips/group-preview', { query: params }),
  confirmGroup: (payload) =>
    apiRequest('/api/trips/confirm-group', { method: 'POST', body: payload }),
  assignDriverAndVehicle: (tripId, driverId, vehicleId) =>
    apiRequest(`/api/trips/${tripId}/assign`, {
      method: 'PUT',
      query: { driverId, vehicleId },
    }),
  assignEmployee: (tripId, employeeId) =>
    apiRequest(`/api/trips/${tripId}/employees/${employeeId}`, {
      method: 'POST',
    }),
  removeEmployee: (tripId, employeeId) =>
    apiRequest(`/api/trips/${tripId}/employees/${employeeId}`, {
      method: 'DELETE',
    }),
  updateStatus: (tripId, status) =>
    apiRequest(`/api/trips/${tripId}/status`, {
      method: 'PUT',
      body: { status },
    }),
};
