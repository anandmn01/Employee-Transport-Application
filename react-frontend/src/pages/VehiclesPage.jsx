import React, { useCallback, useEffect, useState } from 'react';
import {
  CarFront,
  CheckCircle2,
  Pencil,
  Plus,
  RefreshCw,
  Search,
  XCircle,
} from 'lucide-react';
import { vehicleApi } from '../api/endpoints';
import {
  AlertBanner,
  EmptyState,
  FormField,
  LoadingState,
  Modal,
  Pagination,
  StatusBadge,
} from '../components/UiComponents';

const EMPTY_FORM = {
  vehicleNumber: '',
  vehicleType: 'Sedan',
  capacity: '4',
};

export default function VehiclesPage() {
  const [pageData, setPageData] = useState({
    content: [],
    totalPages: 0,
    totalElements: 0,
    number: 0,
  });
  const [page, setPage] = useState(0);
  const [sortBy, setSortBy] = useState('id');
  const [direction, setDirection] = useState('asc');
  const [search, setSearch] = useState('');

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [toast, setToast] = useState('');

  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState(null);
  const [form, setForm] = useState(EMPTY_FORM);
  const [saving, setSaving] = useState(false);
  const [formError, setFormError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});

  const loadPage = useCallback(async (p, sBy, dir) => {
    setLoading(true);
    setError('');
    try {
      const data = await vehicleApi.getPage({
        page: p,
        size: 10,
        sortBy: sBy,
        direction: dir,
      });
      setPageData(data);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadPage(page, sortBy, direction);
  }, [page, sortBy, direction, loadPage]);

  const openCreate = () => {
    setEditing(null);
    setForm(EMPTY_FORM);
    setFormError('');
    setFieldErrors({});
    setModalOpen(true);
  };

  const openEdit = (vehicle) => {
    setEditing(vehicle);
    setForm({
      vehicleNumber: vehicle.vehicleNumber || '',
      vehicleType: vehicle.vehicleType || '',
      capacity: vehicle.capacity != null ? String(vehicle.capacity) : '4',
    });
    setFormError('');
    setFieldErrors({});
    setModalOpen(true);
  };

  const handleSave = async (e) => {
    e.preventDefault();
    setSaving(true);
    setFormError('');
    setFieldErrors({});
    const payload = {
      vehicleNumber: form.vehicleNumber.trim(),
      vehicleType: form.vehicleType.trim(),
      capacity: Number(form.capacity),
    };
    try {
      if (editing) {
        await vehicleApi.update(editing.id, payload);
        setToast(`Updated vehicle ${payload.vehicleNumber}.`);
      } else {
        await vehicleApi.create(payload);
        setToast(`Added vehicle ${payload.vehicleNumber}.`);
      }
      setModalOpen(false);
      await loadPage(page, sortBy, direction);
    } catch (err) {
      setFormError(err.message);
      setFieldErrors(err.fieldErrors || {});
    } finally {
      setSaving(false);
    }
  };

  const handleToggleActive = async (vehicle) => {
    setError('');
    setToast('');
    try {
      if (vehicle.active) {
        await vehicleApi.deactivate(vehicle.id);
        setToast(`Deactivated ${vehicle.vehicleNumber}.`);
      } else {
        await vehicleApi.reactivate(vehicle.id);
        setToast(`Reactivated ${vehicle.vehicleNumber}.`);
      }
      await loadPage(page, sortBy, direction);
    } catch (err) {
      setError(err.message);
    }
  };

  const q = search.trim().toLowerCase();
  const rows = (pageData.content || []).filter((v) => {
    if (!q) return true;
    return (
      v.vehicleNumber?.toLowerCase().includes(q) ||
      v.vehicleType?.toLowerCase().includes(q)
    );
  });

  return (
    <>
      <div className="page-header">
        <div>
          <h1>Vehicle Fleet</h1>
          <p>
            Manage cabs, SUVs, vans, seating capacities, and availability flags.
          </p>
        </div>
        <div className="header-actions">
          <button
            type="button"
            className="btn btn-secondary"
            onClick={() => loadPage(page, sortBy, direction)}
          >
            <RefreshCw size={15} />
            Refresh
          </button>
          <button
            type="button"
            className="btn btn-primary"
            onClick={openCreate}
          >
            <Plus size={16} />
            Add Vehicle
          </button>
        </div>
      </div>

      <AlertBanner
        variant="error"
        message={error}
        onDismiss={() => setError('')}
      />
      <AlertBanner
        variant="success"
        message={toast}
        onDismiss={() => setToast('')}
      />

      <div className="card">
        <div className="card-header">
          <div className="filters-row">
            <div className="search-box">
              <Search size={15} />
              <input
                className="input"
                placeholder="Filter current page..."
                value={search}
                onChange={(e) => setSearch(e.target.value)}
              />
            </div>

            <select
              className="select"
              style={{ width: 175 }}
              value={sortBy}
              onChange={(e) => {
                setPage(0);
                setSortBy(e.target.value);
              }}
            >
              <option value="id">Sort: ID</option>
              <option value="vehicleNumber">Sort: Number</option>
              <option value="vehicleType">Sort: Type</option>
              <option value="capacity">Sort: Capacity</option>
            </select>

            <select
              className="select"
              style={{ width: 115 }}
              value={direction}
              onChange={(e) => {
                setPage(0);
                setDirection(e.target.value);
              }}
            >
              <option value="asc">Asc</option>
              <option value="desc">Desc</option>
            </select>
          </div>
        </div>

        {loading ? (
          <LoadingState label="Loading vehicles..." />
        ) : rows.length === 0 ? (
          <EmptyState
            icon={CarFront}
            title="No vehicles found"
            description="Register vehicles to assign them to upcoming trips."
          />
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>ID</th>
                  <th>Vehicle Number</th>
                  <th>Type</th>
                  <th>Capacity</th>
                  <th>Status</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((v) => (
                  <tr key={v.id}>
                    <td className="mono">#{v.id}</td>
                    <td className="mono" style={{ fontWeight: 700 }}>
                      {v.vehicleNumber}
                    </td>
                    <td>{v.vehicleType}</td>
                    <td>{v.capacity} seats</td>
                    <td>
                      <StatusBadge
                        status={v.active ? 'ACTIVE' : 'INACTIVE'}
                        label={v.active ? 'Active' : 'Inactive'}
                      />
                    </td>
                    <td>
                      <div className="actions-cell">
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          onClick={() => openEdit(v)}
                        >
                          <Pencil size={13} />
                          Edit
                        </button>
                        <button
                          type="button"
                          className={`btn btn-sm ${
                            v.active ? 'btn-danger' : 'btn-success'
                          }`}
                          onClick={() => handleToggleActive(v)}
                        >
                          {v.active ? (
                            <>
                              <XCircle size={13} />
                              Deactivate
                            </>
                          ) : (
                            <>
                              <CheckCircle2 size={13} />
                              Reactivate
                            </>
                          )}
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        <Pagination
          page={pageData.number || 0}
          totalPages={pageData.totalPages || 0}
          totalElements={pageData.totalElements || 0}
          onPageChange={setPage}
        />
      </div>

      <Modal
        open={modalOpen}
        onClose={() => setModalOpen(false)}
        title={editing ? `Edit ${editing.vehicleNumber}` : 'Add Vehicle'}
        footer={
          <>
            <button
              type="button"
              className="btn btn-secondary"
              onClick={() => setModalOpen(false)}
            >
              Cancel
            </button>
            <button
              type="submit"
              form="vehicle-form"
              className="btn btn-primary"
              disabled={saving}
            >
              {saving ? 'Saving...' : 'Save Vehicle'}
            </button>
          </>
        }
      >
        <form
          id="vehicle-form"
          onSubmit={handleSave}
          style={{ display: 'flex', flexDirection: 'column', gap: 14 }}
        >
          <AlertBanner
            variant="error"
            message={formError}
            onDismiss={() => setFormError('')}
          />

          <FormField
            label="Vehicle Number"
            htmlFor="vehicleNumber"
            error={fieldErrors.vehicleNumber}
          >
            <input
              id="vehicleNumber"
              className={`input mono ${
                fieldErrors.vehicleNumber ? 'input-error' : ''
              }`}
              value={form.vehicleNumber}
              onChange={(e) =>
                setForm((f) => ({ ...f, vehicleNumber: e.target.value }))
              }
              placeholder="HR26AB1234"
              maxLength={20}
              required
            />
          </FormField>

          <div className="grid-2">
            <FormField
              label="Vehicle Type"
              htmlFor="vehicleType"
              error={fieldErrors.vehicleType}
            >
              <input
                id="vehicleType"
                className={`input ${
                  fieldErrors.vehicleType ? 'input-error' : ''
                }`}
                value={form.vehicleType}
                onChange={(e) =>
                  setForm((f) => ({ ...f, vehicleType: e.target.value }))
                }
                placeholder="Sedan / SUV / Van"
                maxLength={50}
                required
              />
            </FormField>

            <FormField
              label="Seating Capacity"
              htmlFor="vehicleCapacity"
              error={fieldErrors.capacity}
            >
              <input
                id="vehicleCapacity"
                type="number"
                min={1}
                className={`input ${
                  fieldErrors.capacity ? 'input-error' : ''
                }`}
                value={form.capacity}
                onChange={(e) =>
                  setForm((f) => ({ ...f, capacity: e.target.value }))
                }
                required
              />
            </FormField>
          </div>
        </form>
      </Modal>
    </>
  );
}
