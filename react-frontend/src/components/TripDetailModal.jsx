import React, { useCallback, useEffect, useState } from 'react';
import {
  CarFront,
  CheckCircle2,
  MapPin,
  Phone,
  Trash2,
  UserPlus,
  Users,
} from 'lucide-react';
import { tripApi } from '../api/endpoints';
import {
  formatDirection,
  formatShift,
  formatStatusLabel,
  getAllowedNextStatuses,
} from '../utils/formatters';
import {
  AlertBanner,
  LoadingState,
  Modal,
  StatusBadge,
} from './UiComponents';

export default function TripDetailModal({
  tripId,
  open,
  onClose,
  isAdminMode = false,
  drivers = [],
  vehicles = [],
  activeEmployees = [],
  onTripUpdated,
}) {
  const [trip, setTrip] = useState(null);
  const [passengers, setPassengers] = useState([]);
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  const [selectedDriverId, setSelectedDriverId] = useState('');
  const [selectedVehicleId, setSelectedVehicleId] = useState('');
  const [selectedEmployeeId, setSelectedEmployeeId] = useState('');

  const loadTripDetails = useCallback(async () => {
    if (!tripId) return;
    setLoading(true);
    setError('');
    try {
      const tripData = await tripApi.getById(tripId);
      setTrip(tripData);
      setSelectedDriverId(tripData.driverId ? String(tripData.driverId) : '');
      setSelectedVehicleId(tripData.vehicleId ? String(tripData.vehicleId) : '');

      const canLoadPassengers =
        isAdminMode || tripData.status !== 'CANCELLED';

      if (canLoadPassengers) {
        try {
          const pax = await tripApi.getPassengers(tripId);
          setPassengers(Array.isArray(pax) ? pax : []);
        } catch {
          setPassengers([]);
        }
      } else {
        setPassengers([]);
      }
    } catch (err) {
      setError(err.message || 'Unable to load trip details.');
    } finally {
      setLoading(false);
    }
  }, [tripId, isAdminMode]);

  useEffect(() => {
    if (open && tripId) {
      setSuccess('');
      setSelectedEmployeeId('');
      loadTripDetails();
    } else {
      setTrip(null);
      setPassengers([]);
      setError('');
      setSuccess('');
    }
  }, [open, tripId, loadTripDetails]);

  const handleAssignFleet = async (e) => {
    e.preventDefault();
    if (!selectedDriverId || !selectedVehicleId) {
      setError('Select both a driver and a vehicle first.');
      return;
    }
    setBusy(true);
    setError('');
    setSuccess('');
    try {
      const updated = await tripApi.assignDriverAndVehicle(
        trip.id,
        selectedDriverId,
        selectedVehicleId
      );
      setTrip(updated);
      setSuccess('Driver and vehicle assigned.');
      if (onTripUpdated) onTripUpdated(updated);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleStatusChange = async (nextStatus) => {
    setBusy(true);
    setError('');
    setSuccess('');
    try {
      const updated = await tripApi.updateStatus(trip.id, nextStatus);
      setTrip(updated);
      if (nextStatus === 'CANCELLED') {
        setPassengers([]);
      } else {
        await loadTripDetails();
      }
      setSuccess(`Trip moved to ${formatStatusLabel(nextStatus)}.`);
      if (onTripUpdated) onTripUpdated(updated);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleAddPassenger = async (e) => {
    e.preventDefault();
    if (!selectedEmployeeId) return;
    setBusy(true);
    setError('');
    setSuccess('');
    try {
      const updated = await tripApi.assignEmployee(trip.id, selectedEmployeeId);
      setTrip(updated);
      setSelectedEmployeeId('');
      await loadTripDetails();
      setSuccess('Passenger added to trip.');
      if (onTripUpdated) onTripUpdated(updated);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleRemovePassenger = async (employeeId) => {
    setBusy(true);
    setError('');
    setSuccess('');
    try {
      const updated = await tripApi.removeEmployee(trip.id, employeeId);
      setTrip(updated);
      await loadTripDetails();
      setSuccess('Passenger removed from trip.');
      if (onTripUpdated) onTripUpdated(updated);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const passengerIdsSet = new Set(passengers.map((p) => p.id));
  const eligibleEmployees = trip
    ? activeEmployees.filter(
        (emp) =>
          emp.pickupAreaId === trip.pickupAreaId &&
          !passengerIdsSet.has(emp.id)
      )
    : [];

  const nextStatuses = trip ? getAllowedNextStatuses(trip.status) : [];
  const isPlanning = trip?.status === 'PLANNING';

  return (
    <Modal
      open={open}
      onClose={onClose}
      size="lg"
      title={trip ? `Trip #${trip.id} · ${trip.tripDate}` : 'Trip Details'}
      footer={
        <button type="button" className="btn btn-secondary" onClick={onClose}>
          Close
        </button>
      }
    >
      {loading && <LoadingState label="Loading trip details..." />}

      {!loading && error && (
        <AlertBanner
          variant="error"
          message={error}
          onDismiss={() => setError('')}
        />
      )}

      {!loading && success && (
        <AlertBanner
          variant="success"
          message={success}
          onDismiss={() => setSuccess('')}
        />
      )}

      {!loading && trip && (
        <>
          <div
            style={{
              display: 'flex',
              justifyContent: 'space-between',
              alignItems: 'center',
              flexWrap: 'wrap',
              gap: 12,
              padding: 14,
              borderRadius: 10,
              background: 'var(--surface-subtle)',
              border: '1px solid var(--border)',
            }}
          >
            <div>
              <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                <StatusBadge status={trip.status} />
                <span className="badge badge-neutral">
                  {formatShift(trip.shift)}
                </span>
                <span className="badge badge-neutral">
                  {formatDirection(trip.direction)}
                </span>
              </div>
              <div
                style={{
                  marginTop: 8,
                  display: 'flex',
                  alignItems: 'center',
                  gap: 6,
                  fontSize: '0.88rem',
                  color: 'var(--ink-secondary)',
                }}
              >
                <MapPin size={15} />
                <strong>{trip.pickupAreaName || `Area #${trip.pickupAreaId}`}</strong>
                {trip.pickupAreaCode && (
                  <span className="mono">({trip.pickupAreaCode})</span>
                )}
              </div>
            </div>

            <div style={{ textAlign: 'right' }}>
              <div style={{ fontSize: '0.78rem', color: 'var(--ink-muted)' }}>
                Occupancy
              </div>
              <div style={{ fontSize: '1.15rem', fontWeight: 800 }}>
                {trip.passengerCount}
                {trip.vehicleCapacity ? ` / ${trip.vehicleCapacity}` : ''} seats
              </div>
            </div>
          </div>

          <div className="grid-2">
            <div className="card">
              <div className="card-body" style={{ padding: 14 }}>
                <div
                  style={{
                    fontSize: '0.75rem',
                    textTransform: 'uppercase',
                    letterSpacing: '0.06em',
                    color: 'var(--ink-muted)',
                    fontWeight: 700,
                    marginBottom: 6,
                  }}
                >
                  Assigned Driver
                </div>
                {trip.driverId ? (
                  <div>
                    <div style={{ fontWeight: 700 }}>{trip.driverName}</div>
                    <div
                      className="mono"
                      style={{ fontSize: '0.8rem', color: 'var(--ink-muted)' }}
                    >
                      {trip.driverCode}
                    </div>
                    {trip.driverPhone && (
                      <div
                        style={{
                          marginTop: 6,
                          display: 'flex',
                          alignItems: 'center',
                          gap: 6,
                          fontSize: '0.85rem',
                          color: 'var(--primary)',
                        }}
                      >
                        <Phone size={14} />
                        <a
                          href={`tel:${trip.driverPhone}`}
                          style={{ color: 'inherit', fontWeight: 600 }}
                        >
                          {trip.driverPhone}
                        </a>
                      </div>
                    )}
                  </div>
                ) : (
                  <span style={{ color: 'var(--ink-muted)', fontSize: '0.86rem' }}>
                    Not assigned yet
                  </span>
                )}
              </div>
            </div>

            <div className="card">
              <div className="card-body" style={{ padding: 14 }}>
                <div
                  style={{
                    fontSize: '0.75rem',
                    textTransform: 'uppercase',
                    letterSpacing: '0.06em',
                    color: 'var(--ink-muted)',
                    fontWeight: 700,
                    marginBottom: 6,
                  }}
                >
                  Assigned Vehicle
                </div>
                {trip.vehicleId ? (
                  <div>
                    <div
                      className="mono"
                      style={{ fontWeight: 700, fontSize: '0.96rem' }}
                    >
                      {trip.vehicleNumber}
                    </div>
                    <div
                      style={{
                        marginTop: 4,
                        display: 'flex',
                        alignItems: 'center',
                        gap: 6,
                        fontSize: '0.85rem',
                        color: 'var(--ink-secondary)',
                      }}
                    >
                      <CarFront size={15} />
                      <span>
                        {trip.vehicleType} · {trip.vehicleCapacity} seats
                      </span>
                    </div>
                  </div>
                ) : (
                  <span style={{ color: 'var(--ink-muted)', fontSize: '0.86rem' }}>
                    Not assigned yet
                  </span>
                )}
              </div>
            </div>
          </div>

          {isAdminMode && isPlanning && (
            <form
              onSubmit={handleAssignFleet}
              className="card"
              style={{ background: 'var(--surface-subtle)' }}
            >
              <div className="card-body" style={{ padding: 14 }}>
                <div
                  style={{ fontWeight: 700, fontSize: '0.9rem', marginBottom: 10 }}
                >
                  Assign Driver & Vehicle
                </div>
                <div className="grid-2">
                  <select
                    className="select"
                    value={selectedDriverId}
                    onChange={(e) => setSelectedDriverId(e.target.value)}
                    disabled={busy}
                  >
                    <option value="">Select active driver...</option>
                    {drivers.map((d) => (
                      <option key={d.id} value={d.id}>
                        {d.fullName} ({d.driverCode}) · {d.phone}
                      </option>
                    ))}
                  </select>

                  <select
                    className="select"
                    value={selectedVehicleId}
                    onChange={(e) => setSelectedVehicleId(e.target.value)}
                    disabled={busy}
                  >
                    <option value="">Select active vehicle...</option>
                    {vehicles.map((v) => (
                      <option key={v.id} value={v.id}>
                        {v.vehicleNumber} ({v.vehicleType}, {v.capacity} seats)
                      </option>
                    ))}
                  </select>
                </div>
                <div style={{ marginTop: 10, display: 'flex', justifyContent: 'flex-end' }}>
                  <button
                    type="submit"
                    className="btn btn-primary btn-sm"
                    disabled={busy || !selectedDriverId || !selectedVehicleId}
                  >
                    Save Fleet Assignment
                  </button>
                </div>
              </div>
            </form>
          )}

          {isAdminMode && nextStatuses.length > 0 && (
            <div
              style={{
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'space-between',
                gap: 10,
                flexWrap: 'wrap',
                padding: '10px 14px',
                borderRadius: 10,
                border: '1px solid var(--border)',
              }}
            >
              <span style={{ fontSize: '0.86rem', fontWeight: 600 }}>
                Workflow Actions:
              </span>
              <div className="filters-row">
                {nextStatuses.map((next) => (
                  <button
                    key={next}
                    type="button"
                    disabled={busy}
                    className={`btn btn-sm ${
                      next === 'CANCELLED' ? 'btn-danger' : 'btn-success'
                    }`}
                    onClick={() => handleStatusChange(next)}
                  >
                    <CheckCircle2 size={14} />
                    Mark {formatStatusLabel(next)}
                  </button>
                ))}
              </div>
            </div>
          )}

          <div>
            <div
              style={{
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'space-between',
                gap: 10,
                marginBottom: 10,
                flexWrap: 'wrap',
              }}
            >
              <div style={{ display: 'flex', alignItems: 'center', gap: 7, fontWeight: 700 }}>
                <Users size={16} />
                <span>Passengers ({passengers.length})</span>
              </div>

              {isAdminMode && isPlanning && (
                <form
                  onSubmit={handleAddPassenger}
                  className="filters-row"
                  style={{ flexWrap: 'nowrap' }}
                >
                  <select
                    className="select"
                    style={{ minWidth: 230 }}
                    value={selectedEmployeeId}
                    onChange={(e) => setSelectedEmployeeId(e.target.value)}
                    disabled={busy}
                  >
                    <option value="">
                      {eligibleEmployees.length > 0
                        ? 'Add eligible employee from pickup zone...'
                        : 'No unassigned active employees in zone'}
                    </option>
                    {eligibleEmployees.map((emp) => (
                      <option key={emp.id} value={emp.id}>
                        {emp.fullName} ({emp.employeeCode})
                      </option>
                    ))}
                  </select>
                  <button
                    type="submit"
                    className="btn btn-primary btn-sm"
                    disabled={busy || !selectedEmployeeId}
                  >
                    <UserPlus size={14} />
                    Add
                  </button>
                </form>
              )}
            </div>

            {trip.status === 'CANCELLED' && !isAdminMode ? (
              <AlertBanner
                variant="info"
                message="This trip was cancelled, so active passenger reservations were cleared."
              />
            ) : passengers.length === 0 ? (
              <div
                style={{
                  padding: 18,
                  borderRadius: 10,
                  border: '1px dashed var(--border-strong)',
                  color: 'var(--ink-muted)',
                  fontSize: '0.86rem',
                  textAlign: 'center',
                }}
              >
                No active passengers assigned to this trip yet.
              </div>
            ) : (
              <div className="card">
                <div className="table-wrap">
                  <table>
                    <thead>
                      <tr>
                        <th>Code</th>
                        <th>Employee</th>
                        <th>Phone</th>
                        <th>Pickup Area</th>
                        {isAdminMode && isPlanning && <th>Action</th>}
                      </tr>
                    </thead>
                    <tbody>
                      {passengers.map((pax) => (
                        <tr key={pax.id}>
                          <td className="mono">{pax.employeeCode}</td>
                          <td>
                            <div style={{ fontWeight: 600 }}>{pax.fullName}</div>
                            <div
                              style={{
                                fontSize: '0.77rem',
                                color: 'var(--ink-muted)',
                              }}
                            >
                              {pax.email}
                            </div>
                          </td>
                          <td className="mono">{pax.phone}</td>
                          <td>{pax.pickupAreaName}</td>
                          {isAdminMode && isPlanning && (
                            <td>
                              <button
                                type="button"
                                className="btn btn-danger btn-sm"
                                disabled={busy}
                                onClick={() => handleRemovePassenger(pax.id)}
                                title="Remove passenger from trip"
                              >
                                <Trash2 size={14} />
                                Remove
                              </button>
                            </td>
                          )}
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>
            )}
          </div>
        </>
      )}
    </Modal>
  );
}
