import React, { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  ArrowRight,
  CalendarClock,
  CarFront,
  MapPinned,
  Phone,
  RefreshCw,
  Route,
  UserCheck,
  Users,
} from 'lucide-react';
import {
  driverApi,
  employeeApi,
  pickupAreaApi,
  tripApi,
  vehicleApi,
} from '../api/endpoints';
import { useAuth } from '../context/AuthContext';
import TripDetailModal from '../components/TripDetailModal';
import {
  AlertBanner,
  EmptyState,
  LoadingState,
  StatusBadge,
} from '../components/UiComponents';
import { formatDirection, formatShift } from '../utils/formatters';

export default function DashboardPage() {
  const { user, profile, isAdmin } = useAuth();
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [adminStats, setAdminStats] = useState({
    activeEmployees: 0,
    activeDrivers: 0,
    activeVehicles: 0,
    activeAreas: 0,
    trips: [],
    tripStats: {
      totalTrips: 0,
      planningCount: 0,
      assignedCount: 0,
      inProgressCount: 0,
      completedCount: 0,
      cancelledCount: 0,
    },
  });
  const [myTrips, setMyTrips] = useState([]);
  const [pickupAreas, setPickupAreas] = useState([]);
  const [detailTripId, setDetailTripId] = useState(null);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      if (isAdmin) {
        const [emps, drivers, vehicles, areas, tripStats, tripsPage] =
          await Promise.all([
            employeeApi.getActive(),
            driverApi.getActive(),
            vehicleApi.getActive(),
            pickupAreaApi.getActive(),
            tripApi.getStats(),
            tripApi.getPage({
              page: 0,
              size: 8,
              sortBy: 'tripDate',
              direction: 'desc',
            }),
          ]);
        setAdminStats({
          activeEmployees: emps.length,
          activeDrivers: drivers.length,
          activeVehicles: vehicles.length,
          activeAreas: areas.length,
          trips: Array.isArray(tripsPage?.content) ? tripsPage.content : [],
          tripStats: tripStats || {
            totalTrips: 0,
            planningCount: 0,
            assignedCount: 0,
            inProgressCount: 0,
            completedCount: 0,
            cancelledCount: 0,
          },
        });
      } else {
        const [trips, areas] = await Promise.all([
          tripApi.getMyTrips(),
          pickupAreaApi.getActive(),
        ]);
        setMyTrips(trips);
        setPickupAreas(areas);
      }
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [isAdmin]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  if (loading) {
    return <LoadingState label="Loading your dashboard..." />;
  }

  if (isAdmin) {
    const {
      totalTrips = 0,
      planningCount = 0,
      assignedCount = 0,
      inProgressCount = 0,
      completedCount = 0,
    } = adminStats.tripStats || {};
    const activeTripCount = assignedCount + inProgressCount;

    return (
      <>
        <div className="page-header">
          <div>
            <h1>Operations Overview</h1>
            <p>
              Welcome back, {user?.fullName || user?.employeeCode}. Live fleet
              capacity and trip status summary.
            </p>
          </div>
          <div className="header-actions">
            <button
              type="button"
              className="btn btn-secondary"
              onClick={loadData}
            >
              <RefreshCw size={15} />
              Refresh
            </button>
            <Link to="/trips" className="btn btn-primary">
              <Route size={16} />
              Open Trip Dispatch
            </Link>
          </div>
        </div>

        <AlertBanner
          variant="error"
          message={error}
          onDismiss={() => setError('')}
        />

        <div className="stats-grid">
          <div className="stat-card">
            <div>
              <div className="stat-label">Active Employees</div>
              <div className="stat-value">{adminStats.activeEmployees}</div>
              <div className="stat-note">
                Across {adminStats.activeAreas} active pickup zones
              </div>
            </div>
            <div className="stat-icon">
              <Users size={20} />
            </div>
          </div>

          <div className="stat-card">
            <div>
              <div className="stat-label">Active Drivers</div>
              <div className="stat-value">{adminStats.activeDrivers}</div>
              <div className="stat-note">Available for shift dispatch</div>
            </div>
            <div className="stat-icon">
              <UserCheck size={20} />
            </div>
          </div>

          <div className="stat-card">
            <div>
              <div className="stat-label">Active Vehicles</div>
              <div className="stat-value">{adminStats.activeVehicles}</div>
              <div className="stat-note">Fleet ready for assignment</div>
            </div>
            <div className="stat-icon">
              <CarFront size={20} />
            </div>
          </div>

          <div className="stat-card">
            <div>
              <div className="stat-label">Trips Pipeline</div>
              <div className="stat-value">{totalTrips}</div>
              <div className="stat-note">
                {planningCount} planning · {activeTripCount} active ·{' '}
                {completedCount} completed
              </div>
            </div>
            <div className="stat-icon">
              <CalendarClock size={20} />
            </div>
          </div>
        </div>

        <div className="card">
          <div className="card-header">
            <div>
              <h2 className="card-title">Recent &amp; Active Trips</h2>
              <p className="card-subtitle">
                Latest scheduled trips across all pickup zones
              </p>
            </div>
            <Link to="/trips" className="btn btn-ghost btn-sm">
              View All <ArrowRight size={15} />
            </Link>
          </div>

          {adminStats.trips.length === 0 ? (
            <EmptyState
              icon={Route}
              title="No trips scheduled yet"
              description="Preview passenger groups by shift or create a trip manually from Trip Dispatch."
              action={
                <Link to="/trips" className="btn btn-primary btn-sm">
                  Go to Trip Dispatch
                </Link>
              }
            />
          ) : (
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>ID</th>
                    <th>Date</th>
                    <th>Shift / Direction</th>
                    <th>Pickup Area</th>
                    <th>Driver &amp; Vehicle</th>
                    <th>Passengers</th>
                    <th>Status</th>
                  </tr>
                </thead>
                <tbody>
                  {adminStats.trips.slice(0, 8).map((trip) => (
                    <tr
                      key={trip.id}
                      style={{ cursor: 'pointer' }}
                      onClick={() => setDetailTripId(trip.id)}
                    >
                      <td className="mono">#{trip.id}</td>
                      <td className="mono">{trip.tripDate}</td>
                      <td>
                        <div style={{ fontWeight: 600 }}>
                          {formatShift(trip.shift)}
                        </div>
                        <div
                          style={{
                            fontSize: '0.77rem',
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
                            <div style={{ fontWeight: 600 }}>
                              {trip.driverName}
                            </div>
                            <div
                              className="mono"
                              style={{
                                fontSize: '0.78rem',
                                color: 'var(--ink-muted)',
                              }}
                            >
                              {trip.vehicleNumber || 'No vehicle'}
                            </div>
                          </div>
                        ) : (
                          <span style={{ color: 'var(--ink-muted)' }}>
                            Unassigned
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
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>

        <TripDetailModal
          tripId={detailTripId}
          open={Boolean(detailTripId)}
          onClose={() => setDetailTripId(null)}
        />
      </>
    );
  }

  const featuredTrip =
    myTrips.find((t) => t.status === 'IN_PROGRESS') ||
    myTrips.find((t) => t.status === 'ASSIGNED') ||
    myTrips.find((t) => t.status === 'PLANNING') ||
    myTrips[0];

  return (
    <>
      <div className="page-header">
        <div>
          <h1>Hello, {profile?.fullName || user?.fullName}</h1>
          <p>
            Your assigned pickup zone is{' '}
            <strong>{profile?.pickupAreaName || 'Configured on profile'}</strong>.
          </p>
        </div>
        <div className="header-actions">
          <button
            type="button"
            className="btn btn-secondary"
            onClick={loadData}
          >
            <RefreshCw size={15} />
            Refresh
          </button>
          <Link to="/my-trips" className="btn btn-primary">
            View Full Schedule
          </Link>
        </div>
      </div>

      <AlertBanner
        variant="error"
        message={error}
        onDismiss={() => setError('')}
      />

      {featuredTrip ? (
        <div className="hero-trip-card">
          <div
            style={{
              display: 'flex',
              justifyContent: 'space-between',
              alignItems: 'flex-start',
              gap: 12,
              flexWrap: 'wrap',
            }}
          >
            <div>
              <div
                style={{
                  fontSize: '0.78rem',
                  textTransform: 'uppercase',
                  letterSpacing: '0.08em',
                  color: '#99f6e4',
                  fontWeight: 700,
                }}
              >
                Upcoming / Latest Commute · Trip #{featuredTrip.id}
              </div>
              <h2 style={{ margin: '6px 0 4px', fontSize: '1.45rem' }}>
                {featuredTrip.tripDate} · {formatShift(featuredTrip.shift)}
              </h2>
              <div style={{ color: '#cbd5e1', fontSize: '0.92rem' }}>
                {formatDirection(featuredTrip.direction)} · Pickup Zone:{' '}
                <strong>
                  {featuredTrip.pickupAreaName || featuredTrip.pickupAreaId}
                </strong>
              </div>
            </div>

            <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
              <StatusBadge status={featuredTrip.status} />
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => setDetailTripId(featuredTrip.id)}
              >
                Inspect Details
              </button>
            </div>
          </div>

          <div className="hero-trip-meta">
            <div>
              <div className="hero-meta-label">Driver</div>
              <div className="hero-meta-value">
                {featuredTrip.driverName || 'Pending Assignment'}
              </div>
              {featuredTrip.driverPhone && (
                <div
                  style={{
                    marginTop: 4,
                    display: 'flex',
                    alignItems: 'center',
                    gap: 5,
                    fontSize: '0.84rem',
                    color: '#5eead4',
                  }}
                >
                  <Phone size={13} />
                  <span>{featuredTrip.driverPhone}</span>
                </div>
              )}
            </div>

            <div>
              <div className="hero-meta-label">Vehicle</div>
              <div className="hero-meta-value mono">
                {featuredTrip.vehicleNumber || 'Pending Assignment'}
              </div>
              {featuredTrip.vehicleType && (
                <div style={{ fontSize: '0.82rem', color: '#cbd5e1' }}>
                  {featuredTrip.vehicleType} ({featuredTrip.vehicleCapacity}{' '}
                  seats)
                </div>
              )}
            </div>

            <div>
              <div className="hero-meta-label">Co-Passengers</div>
              <div className="hero-meta-value">
                {featuredTrip.passengerCount} reserved
              </div>
            </div>
          </div>
        </div>
      ) : (
        <div className="card">
          <EmptyState
            icon={CalendarClock}
            title="No trips scheduled for you yet"
            description="Once fleet operations groups commuters for your shift and pickup zone, your cab details will appear here."
          />
        </div>
      )}

      <div className="card">
        <div className="card-header">
          <div>
            <h2 className="card-title">Active Pickup Zones</h2>
            <p className="card-subtitle">
              Supported boarding hubs across corporate routes
            </p>
          </div>
        </div>
        <div className="card-body">
          {pickupAreas.length === 0 ? (
            <span style={{ color: 'var(--ink-muted)' }}>
              No active pickup areas configured.
            </span>
          ) : (
            <div className="grid-3">
              {pickupAreas.map((area) => (
                <div
                  key={area.id}
                  style={{
                    padding: 14,
                    borderRadius: 10,
                    border: '1px solid var(--border)',
                    background:
                      area.id === profile?.pickupAreaId
                        ? 'var(--primary-soft)'
                        : 'var(--surface-subtle)',
                  }}
                >
                  <div
                    style={{
                      display: 'flex',
                      alignItems: 'center',
                      justifyContent: 'space-between',
                      gap: 8,
                    }}
                  >
                    <strong style={{ fontSize: '0.92rem' }}>
                      {area.areaName}
                    </strong>
                    <span className="mono" style={{ fontSize: '0.75rem' }}>
                      {area.areaCode}
                    </span>
                  </div>
                  {area.description && (
                    <div
                      style={{
                        marginTop: 5,
                        fontSize: '0.8rem',
                        color: 'var(--ink-secondary)',
                      }}
                    >
                      {area.description}
                    </div>
                  )}
                  {area.id === profile?.pickupAreaId && (
                    <div
                      style={{
                        marginTop: 8,
                        display: 'inline-flex',
                        alignItems: 'center',
                        gap: 4,
                        fontSize: '0.76rem',
                        fontWeight: 700,
                        color: 'var(--primary)',
                      }}
                    >
                      <MapPinned size={13} />
                      Your Primary Zone
                    </div>
                  )}
                </div>
              ))}
            </div>
          )}
        </div>
      </div>

      <TripDetailModal
        tripId={detailTripId}
        open={Boolean(detailTripId)}
        onClose={() => setDetailTripId(null)}
      />
    </>
  );
}
