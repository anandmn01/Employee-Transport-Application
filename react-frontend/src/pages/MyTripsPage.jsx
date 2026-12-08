import React, { useCallback, useEffect, useState } from 'react';
import { CalendarClock, Eye, Phone, RefreshCw } from 'lucide-react';
import { tripApi } from '../api/endpoints';
import TripDetailModal from '../components/TripDetailModal';
import {
  AlertBanner,
  EmptyState,
  LoadingState,
  StatusBadge,
} from '../components/UiComponents';
import { formatDirection, formatShift } from '../utils/formatters';

export default function MyTripsPage() {
  const [trips, setTrips] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [shiftFilter, setShiftFilter] = useState('');
  const [selectedTripId, setSelectedTripId] = useState(null);

  const loadTrips = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await tripApi.getMyTrips();
      setTrips(Array.isArray(data) ? data : []);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadTrips();
  }, [loadTrips]);

  const filtered = trips.filter((t) => {
    if (statusFilter && t.status !== statusFilter) return false;
    if (shiftFilter && t.shift !== shiftFilter) return false;
    return true;
  });

  return (
    <>
      <div className="page-header">
        <div>
          <h1>My Trips</h1>
          <p>
            All upcoming, active, completed, and cancelled commute assignments for
            your account.
          </p>
        </div>
        <div className="header-actions">
          <button
            type="button"
            className="btn btn-secondary"
            onClick={loadTrips}
            disabled={loading}
          >
            <RefreshCw size={15} />
            Refresh
          </button>
        </div>
      </div>

      <AlertBanner
        variant="error"
        message={error}
        onDismiss={() => setError('')}
      />

      <div className="card">
        <div className="card-header">
          <div className="filters-row">
            <select
              className="select"
              style={{ width: 170 }}
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value)}
            >
              <option value="">All Statuses</option>
              <option value="PLANNING">Planning</option>
              <option value="ASSIGNED">Assigned</option>
              <option value="IN_PROGRESS">In Progress</option>
              <option value="COMPLETED">Completed</option>
              <option value="CANCELLED">Cancelled</option>
            </select>

            <select
              className="select"
              style={{ width: 160 }}
              value={shiftFilter}
              onChange={(e) => setShiftFilter(e.target.value)}
            >
              <option value="">All Shifts</option>
              <option value="S1">S1 · Morning</option>
              <option value="S2">S2 · Evening</option>
            </select>
          </div>

          <span style={{ fontSize: '0.82rem', color: 'var(--ink-muted)' }}>
            Showing {filtered.length} of {trips.length} trips
          </span>
        </div>

        {loading ? (
          <LoadingState label="Loading your trips..." />
        ) : filtered.length === 0 ? (
          <EmptyState
            icon={CalendarClock}
            title="No matching trips"
            description="Try clearing filters or check back after the transport team schedules your shift."
          />
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Trip</th>
                  <th>Date</th>
                  <th>Shift &amp; Direction</th>
                  <th>Pickup Zone</th>
                  <th>Driver &amp; Cab</th>
                  <th>Seats</th>
                  <th>Status</th>
                  <th>Details</th>
                </tr>
              </thead>
              <tbody>
                {filtered.map((trip) => (
                  <tr key={trip.id}>
                    <td className="mono">#{trip.id}</td>
                    <td className="mono">{trip.tripDate}</td>
                    <td>
                      <div style={{ fontWeight: 600 }}>
                        {formatShift(trip.shift)}
                      </div>
                      <div
                        style={{
                          fontSize: '0.78rem',
                          color: 'var(--ink-muted)',
                        }}
                      >
                        {formatDirection(trip.direction)}
                      </div>
                    </td>
                    <td>{trip.pickupAreaName || `#${trip.pickupAreaId}`}</td>
                    <td>
                      {trip.driverName ? (
                        <div>
                          <div style={{ fontWeight: 600 }}>{trip.driverName}</div>
                          <div
                            style={{
                              fontSize: '0.78rem',
                              color: 'var(--ink-muted)',
                              display: 'flex',
                              alignItems: 'center',
                              gap: 8,
                            }}
                          >
                            {trip.vehicleNumber && (
                              <span className="mono">{trip.vehicleNumber}</span>
                            )}
                            {trip.driverPhone && (
                              <span
                                style={{
                                  display: 'inline-flex',
                                  alignItems: 'center',
                                  gap: 3,
                                }}
                              >
                                <Phone size={12} />
                                {trip.driverPhone}
                              </span>
                            )}
                          </div>
                        </div>
                      ) : (
                        <span style={{ color: 'var(--ink-muted)' }}>
                          Pending assignment
                        </span>
                      )}
                    </td>
                    <td>
                      <strong>{trip.passengerCount}</strong>
                      {trip.vehicleCapacity ? ` / ${trip.vehicleCapacity}` : ''}
                    </td>
                    <td>
                      <StatusBadge status={trip.status} />
                    </td>
                    <td>
                      <button
                        type="button"
                        className="btn btn-secondary btn-sm"
                        onClick={() => setSelectedTripId(trip.id)}
                      >
                        <Eye size={14} />
                        View
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      <TripDetailModal
        tripId={selectedTripId}
        open={Boolean(selectedTripId)}
        onClose={() => setSelectedTripId(null)}
      />
    </>
  );
}
