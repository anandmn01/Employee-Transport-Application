import React, { useCallback, useEffect, useState } from 'react';
import {
  AlertTriangle,
  CheckSquare,
  Layers,
  Plus,
  RefreshCw,
  Route,
  SlidersHorizontal,
} from 'lucide-react';
import {
  driverApi,
  employeeApi,
  pickupAreaApi,
  tripApi,
  vehicleApi,
} from '../api/endpoints';
import TripDetailModal from '../components/TripDetailModal';
import {
  AlertBanner,
  EmptyState,
  FormField,
  LoadingState,
  Modal,
  StatusBadge,
} from '../components/UiComponents';
import { formatDirection, formatShift } from '../utils/formatters';

function todayIsoDate() {
  const now = new Date();
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, '0');
  const d = String(now.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

export default function TripsPage() {
  const [trips, setTrips] = useState([]);
  const [pickupAreas, setPickupAreas] = useState([]);
  const [drivers, setDrivers] = useState([]);
  const [vehicles, setVehicles] = useState([]);
  const [activeEmployees, setActiveEmployees] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [filters, setFilters] = useState({
    tripDate: '',
    shift: '',
    status: '',
  });

  const [detailTripId, setDetailTripId] = useState(null);

  // Create Trip modal
  const [createOpen, setCreateOpen] = useState(false);
  const [createForm, setCreateForm] = useState({
    tripDate: todayIsoDate(),
    shift: 'S1',
    direction: 'TO_OFFICE',
    pickupAreaId: '',
  });
  const [createBusy, setCreateBusy] = useState(false);
  const [createError, setCreateError] = useState('');
  const [createFieldErrors, setCreateFieldErrors] = useState({});

  // Auto-Batch Group Preview modal
  const [batchOpen, setBatchOpen] = useState(false);
  const [batchQuery, setBatchQuery] = useState({
    tripDate: todayIsoDate(),
    shift: 'S1',
    direction: 'TO_OFFICE',
    maxCapacity: '',
  });
  const [previews, setPreviews] = useState([]);
  const [selectedByBatch, setSelectedByBatch] = useState({});
  const [previewLoading, setPreviewLoading] = useState(false);
  const [batchBusyKey, setBatchBusyKey] = useState(null);
  const [batchError, setBatchError] = useState('');
  const [batchSuccess, setBatchSuccess] = useState('');

  const loadReferenceData = useCallback(async () => {
    const [areas, activeDrivers, activeVehicles, emps] = await Promise.all([
      pickupAreaApi.getActive(),
      driverApi.getActive(),
      vehicleApi.getActive(),
      employeeApi.getActive(),
    ]);
    setPickupAreas(areas);
    setDrivers(activeDrivers);
    setVehicles(activeVehicles);
    setActiveEmployees(emps);
    setCreateForm((prev) =>
      prev.pickupAreaId || areas.length === 0
        ? prev
        : { ...prev, pickupAreaId: String(areas[0].id) }
    );
  }, []);

  const loadTrips = useCallback(async (activeFilters) => {
    setLoading(true);
    setError('');
    try {
      const data = await tripApi.getFiltered(activeFilters);
      setTrips(Array.isArray(data) ? data : []);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    Promise.all([loadReferenceData(), loadTrips(filters)]).catch((err) => {
      setError(err.message);
      setLoading(false);
    });
    // Initial load only; subsequent reloads triggered explicitly
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const handleApplyFilters = (e) => {
    e.preventDefault();
    loadTrips(filters);
  };

  const handleResetFilters = () => {
    const empty = { tripDate: '', shift: '', status: '' };
    setFilters(empty);
    loadTrips(empty);
  };

  const handleCreateTrip = async (e) => {
    e.preventDefault();
    setCreateBusy(true);
    setCreateError('');
    setCreateFieldErrors({});
    try {
      await tripApi.create({
        ...createForm,
        pickupAreaId: createForm.pickupAreaId
          ? Number(createForm.pickupAreaId)
          : null,
      });
      setCreateOpen(false);
      await loadTrips(filters);
    } catch (err) {
      setCreateError(err.message);
      setCreateFieldErrors(err.fieldErrors || {});
    } finally {
      setCreateBusy(false);
    }
  };

  const getBatchKey = (group) =>
    `${group.pickupAreaId}-${group.batchNumber || 1}`;

  const handlePreviewGroups = async (e) => {
    e.preventDefault();
    setPreviewLoading(true);
    setBatchError('');
    setBatchSuccess('');
    try {
      const data = await tripApi.previewGroups({
        tripDate: batchQuery.tripDate,
        shift: batchQuery.shift,
        direction: batchQuery.direction,
        maxCapacity: batchQuery.maxCapacity
          ? Number(batchQuery.maxCapacity)
          : undefined,
      });
      const list = Array.isArray(data) ? data : [];
      setPreviews(list);
      const initialSelections = {};
      list.forEach((group) => {
        initialSelections[getBatchKey(group)] = [...group.employeeIds];
      });
      setSelectedByBatch(initialSelections);
    } catch (err) {
      setBatchError(err.message);
    } finally {
      setPreviewLoading(false);
    }
  };

  const toggleGroupEmployee = (batchKey, empId) => {
    setSelectedByBatch((prev) => {
      const current = prev[batchKey] || [];
      const exists = current.includes(empId);
      const updated = exists
        ? current.filter((id) => id !== empId)
        : [...current, empId];
      return { ...prev, [batchKey]: updated };
    });
  };

  const handleConfirmGroup = async (group) => {
    const batchKey = getBatchKey(group);
    const employeeIds = selectedByBatch[batchKey] || [];
    if (employeeIds.length === 0) {
      setBatchError('Select at least one employee before confirming a group.');
      return;
    }

    setBatchBusyKey(batchKey);
    setBatchError('');
    setBatchSuccess('');
    try {
      const created = await tripApi.confirmGroup({
        tripDate: group.tripDate,
        shift: group.shift,
        direction: group.direction,
        pickupAreaId: group.pickupAreaId,
        employeeIds,
      });
      setPreviews((prev) => prev.filter((g) => getBatchKey(g) !== batchKey));
      setBatchSuccess(
        `Created Trip #${created.id} with ${created.passengerCount} passengers.`
      );
      await loadTrips(filters);
    } catch (err) {
      setBatchError(err.message);
    } finally {
      setBatchBusyKey(null);
    }
  };

  const areaById = new Map(pickupAreas.map((a) => [a.id, a]));
  const empById = new Map(activeEmployees.map((e) => [e.id, e]));

  return (
    <>
      <div className="page-header">
        <div>
          <h1>Trip Dispatch &amp; Orchestration</h1>
          <p>
            Batch eligible commuters by pickup zone, assign fleet resources, and
            manage trip lifecycles.
          </p>
        </div>
        <div className="header-actions">
          <button
            type="button"
            className="btn btn-secondary"
            onClick={() => {
              setBatchError('');
              setBatchSuccess('');
              setBatchOpen(true);
            }}
          >
            <Layers size={16} />
            Auto-Batch Groups
          </button>
          <button
            type="button"
            className="btn btn-primary"
            onClick={() => {
              setCreateError('');
              setCreateFieldErrors({});
              setCreateOpen(true);
            }}
          >
            <Plus size={16} />
            Create Trip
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
          <form onSubmit={handleApplyFilters} className="filters-row">
            <SlidersHorizontal size={16} color="var(--ink-muted)" />
            <input
              type="date"
              className="input"
              style={{ width: 165 }}
              value={filters.tripDate}
              onChange={(e) =>
                setFilters((f) => ({ ...f, tripDate: e.target.value }))
              }
            />
            <select
              className="select"
              style={{ width: 145 }}
              value={filters.shift}
              onChange={(e) =>
                setFilters((f) => ({ ...f, shift: e.target.value }))
              }
            >
              <option value="">All Shifts</option>
              <option value="S1">S1 · Morning</option>
              <option value="S2">S2 · Evening</option>
            </select>
            <select
              className="select"
              style={{ width: 160 }}
              value={filters.status}
              onChange={(e) =>
                setFilters((f) => ({ ...f, status: e.target.value }))
              }
            >
              <option value="">All Statuses</option>
              <option value="PLANNING">Planning</option>
              <option value="ASSIGNED">Assigned</option>
              <option value="IN_PROGRESS">In Progress</option>
              <option value="COMPLETED">Completed</option>
              <option value="CANCELLED">Cancelled</option>
            </select>

            <button type="submit" className="btn btn-primary btn-sm">
              Apply
            </button>
            <button
              type="button"
              className="btn btn-ghost btn-sm"
              onClick={handleResetFilters}
            >
              Reset
            </button>
          </form>

          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => loadTrips(filters)}
          >
            <RefreshCw size={14} />
            Refresh
          </button>
        </div>

        {loading ? (
          <LoadingState label="Loading trips..." />
        ) : trips.length === 0 ? (
          <EmptyState
            icon={Route}
            title="No trips found"
            description="No trips matched the current filters. Create a trip or preview commute groups."
          />
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>ID</th>
                  <th>Date</th>
                  <th>Shift &amp; Route</th>
                  <th>Pickup Zone</th>
                  <th>Driver</th>
                  <th>Vehicle</th>
                  <th>Passengers</th>
                  <th>Status</th>
                  <th>Action</th>
                </tr>
              </thead>
              <tbody>
                {trips.map((trip) => (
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
                    <td>
                      <div>{trip.pickupAreaName || `#${trip.pickupAreaId}`}</div>
                      {trip.pickupAreaCode && (
                        <div
                          className="mono"
                          style={{
                            fontSize: '0.76rem',
                            color: 'var(--ink-muted)',
                          }}
                        >
                          {trip.pickupAreaCode}
                        </div>
                      )}
                    </td>
                    <td>
                      {trip.driverName ? (
                        <div>
                          <div style={{ fontWeight: 600 }}>
                            {trip.driverName}
                          </div>
                          <div
                            className="mono"
                            style={{
                              fontSize: '0.76rem',
                              color: 'var(--ink-muted)',
                            }}
                          >
                            {trip.driverPhone || trip.driverCode}
                          </div>
                        </div>
                      ) : (
                        <span style={{ color: 'var(--ink-muted)' }}>
                          Unassigned
                        </span>
                      )}
                    </td>
                    <td>
                      {trip.vehicleNumber ? (
                        <div>
                          <div className="mono" style={{ fontWeight: 600 }}>
                            {trip.vehicleNumber}
                          </div>
                          <div
                            style={{
                              fontSize: '0.76rem',
                              color: 'var(--ink-muted)',
                            }}
                          >
                            {trip.vehicleType}
                          </div>
                        </div>
                      ) : (
                        <span style={{ color: 'var(--ink-muted)' }}>—</span>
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
                        onClick={() => setDetailTripId(trip.id)}
                      >
                        Manage
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {/* Create Trip Modal */}
      <Modal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        title="Create New Trip"
        footer={
          <>
            <button
              type="button"
              className="btn btn-secondary"
              onClick={() => setCreateOpen(false)}
            >
              Cancel
            </button>
            <button
              type="submit"
              form="create-trip-form"
              className="btn btn-primary"
              disabled={createBusy}
            >
              {createBusy ? 'Creating...' : 'Create Trip'}
            </button>
          </>
        }
      >
        <form
          id="create-trip-form"
          onSubmit={handleCreateTrip}
          style={{ display: 'flex', flexDirection: 'column', gap: 14 }}
        >
          <AlertBanner
            variant="error"
            message={createError}
            onDismiss={() => setCreateError('')}
          />

          <FormField
            label="Trip Date"
            htmlFor="createTripDate"
            error={createFieldErrors.tripDate}
          >
            <input
              id="createTripDate"
              type="date"
              className="input"
              value={createForm.tripDate}
              onChange={(e) =>
                setCreateForm((f) => ({ ...f, tripDate: e.target.value }))
              }
              required
            />
          </FormField>

          <div className="grid-2">
            <FormField label="Shift" htmlFor="createShift">
              <select
                id="createShift"
                className="select"
                value={createForm.shift}
                onChange={(e) =>
                  setCreateForm((f) => ({ ...f, shift: e.target.value }))
                }
              >
                <option value="S1">S1 · Morning</option>
                <option value="S2">S2 · Evening</option>
              </select>
            </FormField>

            <FormField label="Direction" htmlFor="createDirection">
              <select
                id="createDirection"
                className="select"
                value={createForm.direction}
                onChange={(e) =>
                  setCreateForm((f) => ({ ...f, direction: e.target.value }))
                }
              >
                <option value="TO_OFFICE">To Office</option>
                <option value="FROM_OFFICE">From Office</option>
              </select>
            </FormField>
          </div>

          <FormField
            label="Active Pickup Area"
            htmlFor="createAreaId"
            error={createFieldErrors.pickupAreaId}
          >
            <select
              id="createAreaId"
              className="select"
              value={createForm.pickupAreaId}
              onChange={(e) =>
                setCreateForm((f) => ({ ...f, pickupAreaId: e.target.value }))
              }
              required
            >
              <option value="">Select pickup area...</option>
              {pickupAreas.map((area) => (
                <option key={area.id} value={area.id}>
                  {area.areaName} ({area.areaCode})
                </option>
              ))}
            </select>
          </FormField>
        </form>
      </Modal>

      {/* Auto-Batch Preview Modal */}
      <Modal
        open={batchOpen}
        onClose={() => setBatchOpen(false)}
        size="lg"
        title="Auto-Batch Commute Groups"
        footer={
          <button
            type="button"
            className="btn btn-secondary"
            onClick={() => setBatchOpen(false)}
          >
            Done
          </button>
        }
      >
        <form
          onSubmit={handlePreviewGroups}
          style={{
            display: 'grid',
            gridTemplateColumns: 'repeat(auto-fit, minmax(150px, 1fr))',
            gap: 10,
            alignItems: 'end',
          }}
        >
          <FormField label="Trip Date" htmlFor="batchDate">
            <input
              id="batchDate"
              type="date"
              className="input"
              value={batchQuery.tripDate}
              onChange={(e) =>
                setBatchQuery((q) => ({ ...q, tripDate: e.target.value }))
              }
              required
            />
          </FormField>
          <FormField label="Shift" htmlFor="batchShift">
            <select
              id="batchShift"
              className="select"
              value={batchQuery.shift}
              onChange={(e) =>
                setBatchQuery((q) => ({ ...q, shift: e.target.value }))
              }
            >
              <option value="S1">S1 · Morning</option>
              <option value="S2">S2 · Evening</option>
            </select>
          </FormField>
          <FormField label="Direction" htmlFor="batchDirection">
            <select
              id="batchDirection"
              className="select"
              value={batchQuery.direction}
              onChange={(e) =>
                setBatchQuery((q) => ({ ...q, direction: e.target.value }))
              }
            >
              <option value="TO_OFFICE">To Office</option>
              <option value="FROM_OFFICE">From Office</option>
            </select>
          </FormField>
          <FormField label="Max Seats / Trip" htmlFor="batchCapacity">
            <input
              id="batchCapacity"
              type="number"
              min={1}
              className="input"
              placeholder="Auto (Fleet)"
              value={batchQuery.maxCapacity}
              onChange={(e) =>
                setBatchQuery((q) => ({ ...q, maxCapacity: e.target.value }))
              }
            />
          </FormField>
          <button
            type="submit"
            className="btn btn-primary"
            disabled={previewLoading}
          >
            {previewLoading ? 'Scanning...' : 'Preview Groups'}
          </button>
        </form>

        <AlertBanner
          variant="error"
          message={batchError}
          onDismiss={() => setBatchError('')}
        />
        <AlertBanner
          variant="success"
          message={batchSuccess}
          onDismiss={() => setBatchSuccess('')}
        />

        {previewLoading ? (
          <LoadingState label="Grouping unassigned active commuters..." />
        ) : previews.length === 0 ? (
          <div
            style={{
              padding: 20,
              borderRadius: 10,
              border: '1px dashed var(--border-strong)',
              textAlign: 'center',
              color: 'var(--ink-muted)',
              fontSize: '0.88rem',
            }}
          >
            Run <strong>Preview Groups</strong> above to inspect unbooked active
            employees clustered by pickup zone.
          </div>
        ) : (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
            {previews.map((group) => {
              const area = areaById.get(group.pickupAreaId);
              const batchKey = getBatchKey(group);
              const selected = selectedByBatch[batchKey] || [];
              const isBusy = batchBusyKey === batchKey;

              return (
                <div
                  key={batchKey}
                  className="card"
                  style={{ background: 'var(--surface-subtle)' }}
                >
                  <div className="card-body" style={{ padding: 14 }}>
                    <div
                      style={{
                        display: 'flex',
                        justifyContent: 'space-between',
                        alignItems: 'center',
                        gap: 10,
                        flexWrap: 'wrap',
                        marginBottom: 10,
                      }}
                    >
                      <div>
                        <strong>
                          {area ? area.areaName : `Pickup Zone #${group.pickupAreaId}`}
                        </strong>{' '}
                        {area && (
                          <span className="mono" style={{ fontSize: '0.78rem' }}>
                            ({area.areaCode})
                          </span>
                        )}
                        {group.totalBatches > 1 && (
                          <span
                            className="badge badge-info"
                            style={{ marginLeft: 8 }}
                          >
                            Batch {group.batchNumber} of {group.totalBatches}
                          </span>
                        )}
                        <div
                          style={{
                            fontSize: '0.79rem',
                            color: 'var(--ink-muted)',
                            marginTop: 2,
                          }}
                        >
                          {selected.length} of {group.employeeIds.length}{' '}
                          employees selected
                          {group.suggestedVehicleNumber
                            ? ` · Suggested vehicle: ${group.suggestedVehicleNumber} (${group.suggestedVehicleCapacity} seats)`
                            : group.suggestedVehicleCapacity
                              ? ` · Capacity limit: ${group.suggestedVehicleCapacity} seats`
                              : ''}
                        </div>
                      </div>

                      <div className="filters-row">
                        {group.requiresAdminReview && (
                          <span className="badge badge-warning">
                            <AlertTriangle size={12} />
                            {!group.suggestedVehicleId &&
                            group.employeeIds.length > 2
                              ? 'Needs Vehicle Review'
                              : 'Needs Admin Review'}
                          </span>
                        )}
                        <button
                          type="button"
                          className="btn btn-primary btn-sm"
                          disabled={isBusy || selected.length === 0}
                          onClick={() => handleConfirmGroup(group)}
                        >
                          <CheckSquare size={14} />
                          {isBusy ? 'Confirming...' : 'Confirm Trip'}
                        </button>
                      </div>
                    </div>

                    <div
                      style={{
                        display: 'flex',
                        flexWrap: 'wrap',
                        gap: 8,
                      }}
                    >
                      {group.employeeIds.map((empId) => {
                        const emp = empById.get(empId);
                        const checked = selected.includes(empId);
                        return (
                          <label
                            key={empId}
                            style={{
                              display: 'inline-flex',
                              alignItems: 'center',
                              gap: 6,
                              padding: '6px 10px',
                              borderRadius: 8,
                              background: checked
                                ? 'var(--surface)'
                                : 'transparent',
                              border: `1px solid ${
                                checked
                                  ? 'var(--primary-border)'
                                  : 'var(--border)'
                              }`,
                              fontSize: '0.82rem',
                              cursor: 'pointer',
                            }}
                          >
                            <input
                              type="checkbox"
                              checked={checked}
                              onChange={() =>
                                toggleGroupEmployee(batchKey, empId)
                              }
                            />
                            <span>
                              {emp ? emp.fullName : `Employee #${empId}`}
                            </span>
                            {emp && (
                              <span
                                className="mono"
                                style={{
                                  fontSize: '0.74rem',
                                  color: 'var(--ink-muted)',
                                }}
                              >
                                {emp.employeeCode}
                              </span>
                            )}
                          </label>
                        );
                      })}
                    </div>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </Modal>

      <TripDetailModal
        tripId={detailTripId}
        open={Boolean(detailTripId)}
        onClose={() => setDetailTripId(null)}
        isAdminMode
        drivers={drivers}
        vehicles={vehicles}
        activeEmployees={activeEmployees}
        onTripUpdated={() => loadTrips(filters)}
      />
    </>
  );
}
