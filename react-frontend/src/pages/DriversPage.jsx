import React, { useCallback, useEffect, useState } from 'react';
import {
  CheckCircle2,
  Pencil,
  Plus,
  RefreshCw,
  Search,
  UserCheck,
  XCircle,
} from 'lucide-react';
import { driverApi } from '../api/endpoints';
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
  driverCode: '',
  fullName: '',
  phone: '',
  licenseNumber: '',
};

export default function DriversPage() {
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
      const data = await driverApi.getPage({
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

  const openEdit = (driver) => {
    setEditing(driver);
    setForm({
      driverCode: driver.driverCode || '',
      fullName: driver.fullName || '',
      phone: driver.phone || '',
      licenseNumber: driver.licenseNumber || '',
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
      driverCode: form.driverCode.trim(),
      fullName: form.fullName.trim(),
      phone: form.phone.trim(),
      licenseNumber: form.licenseNumber.trim(),
    };
    try {
      if (editing) {
        await driverApi.update(editing.id, payload);
        setToast(`Updated driver ${payload.fullName}.`);
      } else {
        await driverApi.create(payload);
        setToast(`Added driver ${payload.fullName}.`);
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

  const handleToggleActive = async (driver) => {
    setError('');
    setToast('');
    try {
      if (driver.active) {
        await driverApi.deactivate(driver.id);
        setToast(`Deactivated ${driver.fullName}.`);
      } else {
        await driverApi.reactivate(driver.id);
        setToast(`Reactivated ${driver.fullName}.`);
      }
      await loadPage(page, sortBy, direction);
    } catch (err) {
      setError(err.message);
    }
  };

  const q = search.trim().toLowerCase();
  const rows = (pageData.content || []).filter((d) => {
    if (!q) return true;
    return (
      d.driverCode?.toLowerCase().includes(q) ||
      d.fullName?.toLowerCase().includes(q) ||
      d.phone?.toLowerCase().includes(q) ||
      d.licenseNumber?.toLowerCase().includes(q)
    );
  });

  return (
    <>
      <div className="page-header">
        <div>
          <h1>Drivers Directory</h1>
          <p>Register drivers, manage licenses, and toggle active shift status.</p>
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
            Add Driver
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
              style={{ width: 165 }}
              value={sortBy}
              onChange={(e) => {
                setPage(0);
                setSortBy(e.target.value);
              }}
            >
              <option value="id">Sort: ID</option>
              <option value="driverCode">Sort: Driver Code</option>
              <option value="fullName">Sort: Full Name</option>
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
          <LoadingState label="Loading drivers..." />
        ) : rows.length === 0 ? (
          <EmptyState
            icon={UserCheck}
            title="No drivers found"
            description="Add drivers to make them available for trip dispatch."
          />
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Code</th>
                  <th>Full Name</th>
                  <th>Phone</th>
                  <th>License Number</th>
                  <th>Status</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((driver) => (
                  <tr key={driver.id}>
                    <td className="mono">{driver.driverCode}</td>
                    <td style={{ fontWeight: 600 }}>{driver.fullName}</td>
                    <td className="mono">{driver.phone}</td>
                    <td className="mono">{driver.licenseNumber}</td>
                    <td>
                      <StatusBadge
                        status={driver.active ? 'ACTIVE' : 'INACTIVE'}
                        label={driver.active ? 'Active' : 'Inactive'}
                      />
                    </td>
                    <td>
                      <div className="actions-cell">
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          onClick={() => openEdit(driver)}
                        >
                          <Pencil size={13} />
                          Edit
                        </button>
                        <button
                          type="button"
                          className={`btn btn-sm ${
                            driver.active ? 'btn-danger' : 'btn-success'
                          }`}
                          onClick={() => handleToggleActive(driver)}
                        >
                          {driver.active ? (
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
        title={editing ? `Edit ${editing.driverCode}` : 'Add Driver'}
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
              form="driver-form"
              className="btn btn-primary"
              disabled={saving}
            >
              {saving ? 'Saving...' : 'Save Driver'}
            </button>
          </>
        }
      >
        <form
          id="driver-form"
          onSubmit={handleSave}
          style={{ display: 'flex', flexDirection: 'column', gap: 14 }}
        >
          <AlertBanner
            variant="error"
            message={formError}
            onDismiss={() => setFormError('')}
          />

          <FormField
            label="Driver Code"
            htmlFor="driverCode"
            error={fieldErrors.driverCode}
          >
            <input
              id="driverCode"
              className={`input mono ${
                fieldErrors.driverCode ? 'input-error' : ''
              }`}
              value={form.driverCode}
              onChange={(e) =>
                setForm((f) => ({ ...f, driverCode: e.target.value }))
              }
              placeholder="DRV-101"
              required
            />
          </FormField>

          <FormField
            label="Full Name"
            htmlFor="driverName"
            error={fieldErrors.fullName}
          >
            <input
              id="driverName"
              className={`input ${fieldErrors.fullName ? 'input-error' : ''}`}
              value={form.fullName}
              onChange={(e) =>
                setForm((f) => ({ ...f, fullName: e.target.value }))
              }
              required
            />
          </FormField>

          <div className="grid-2">
            <FormField
              label="Phone (10 digits)"
              htmlFor="driverPhone"
              error={fieldErrors.phone}
            >
              <input
                id="driverPhone"
                className={`input mono ${
                  fieldErrors.phone ? 'input-error' : ''
                }`}
                value={form.phone}
                onChange={(e) =>
                  setForm((f) => ({ ...f, phone: e.target.value }))
                }
                pattern="[0-9]{10}"
                placeholder="9876543210"
                required
              />
            </FormField>

            <FormField
              label="License Number"
              htmlFor="driverLicense"
              error={fieldErrors.licenseNumber}
            >
              <input
                id="driverLicense"
                className={`input mono ${
                  fieldErrors.licenseNumber ? 'input-error' : ''
                }`}
                value={form.licenseNumber}
                onChange={(e) =>
                  setForm((f) => ({ ...f, licenseNumber: e.target.value }))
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
