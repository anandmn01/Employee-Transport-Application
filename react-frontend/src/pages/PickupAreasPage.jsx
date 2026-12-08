import React, { useCallback, useEffect, useState } from 'react';
import {
  CheckCircle2,
  MapPinned,
  Pencil,
  Plus,
  RefreshCw,
  Search,
  XCircle,
} from 'lucide-react';
import { pickupAreaApi } from '../api/endpoints';
import {
  AlertBanner,
  EmptyState,
  FormField,
  LoadingState,
  Modal,
  StatusBadge,
} from '../components/UiComponents';

const EMPTY_FORM = {
  areaCode: '',
  areaName: '',
  description: '',
};

export default function PickupAreasPage() {
  const [areas, setAreas] = useState([]);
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

  const loadAreas = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await pickupAreaApi.getAll();
      setAreas(Array.isArray(data) ? data : []);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadAreas();
  }, [loadAreas]);

  const openCreate = () => {
    setEditing(null);
    setForm(EMPTY_FORM);
    setFormError('');
    setFieldErrors({});
    setModalOpen(true);
  };

  const openEdit = (area) => {
    setEditing(area);
    setForm({
      areaCode: area.areaCode || '',
      areaName: area.areaName || '',
      description: area.description || '',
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
      areaCode: form.areaCode.trim(),
      areaName: form.areaName.trim(),
      description: form.description.trim(),
    };
    try {
      if (editing) {
        await pickupAreaApi.update(editing.id, payload);
        setToast(`Updated zone ${payload.areaName}.`);
      } else {
        await pickupAreaApi.create(payload);
        setToast(`Created zone ${payload.areaName}.`);
      }
      setModalOpen(false);
      await loadAreas();
    } catch (err) {
      setFormError(err.message);
      setFieldErrors(err.fieldErrors || {});
    } finally {
      setSaving(false);
    }
  };

  const handleToggleActive = async (area) => {
    setError('');
    setToast('');
    try {
      if (area.active) {
        await pickupAreaApi.deactivate(area.id);
        setToast(`Deactivated ${area.areaName}.`);
      } else {
        await pickupAreaApi.reactivate(area.id);
        setToast(`Reactivated ${area.areaName}.`);
      }
      await loadAreas();
    } catch (err) {
      setError(err.message);
    }
  };

  const q = search.trim().toLowerCase();
  const filtered = areas.filter((a) => {
    if (!q) return true;
    return (
      a.areaCode?.toLowerCase().includes(q) ||
      a.areaName?.toLowerCase().includes(q) ||
      a.description?.toLowerCase().includes(q)
    );
  });

  return (
    <>
      <div className="page-header">
        <div>
          <h1>Pickup Zones</h1>
          <p>Configure employee boarding hubs and regional clusters.</p>
        </div>
        <div className="header-actions">
          <button
            type="button"
            className="btn btn-secondary"
            onClick={loadAreas}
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
            Add Pickup Zone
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
          <div className="search-box">
            <Search size={15} />
            <input
              className="input"
              placeholder="Search pickup zones..."
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
          </div>
          <span style={{ fontSize: '0.82rem', color: 'var(--ink-muted)' }}>
            {filtered.length} zones
          </span>
        </div>

        {loading ? (
          <LoadingState label="Loading pickup zones..." />
        ) : filtered.length === 0 ? (
          <EmptyState
            icon={MapPinned}
            title="No pickup zones found"
            description="Create a pickup zone to organize employee boarding locations."
          />
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>ID</th>
                  <th>Area Code</th>
                  <th>Area Name</th>
                  <th>Description</th>
                  <th>Status</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {filtered.map((area) => (
                  <tr key={area.id}>
                    <td className="mono">#{area.id}</td>
                    <td className="mono">{area.areaCode}</td>
                    <td style={{ fontWeight: 600 }}>{area.areaName}</td>
                    <td style={{ color: 'var(--ink-secondary)' }}>
                      {area.description || '—'}
                    </td>
                    <td>
                      <StatusBadge
                        status={area.active ? 'ACTIVE' : 'INACTIVE'}
                        label={area.active ? 'Active' : 'Inactive'}
                      />
                    </td>
                    <td>
                      <div className="actions-cell">
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          onClick={() => openEdit(area)}
                        >
                          <Pencil size={13} />
                          Edit
                        </button>
                        <button
                          type="button"
                          className={`btn btn-sm ${
                            area.active ? 'btn-danger' : 'btn-success'
                          }`}
                          onClick={() => handleToggleActive(area)}
                        >
                          {area.active ? (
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
      </div>

      <Modal
        open={modalOpen}
        onClose={() => setModalOpen(false)}
        title={editing ? `Edit ${editing.areaCode}` : 'Add Pickup Zone'}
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
              form="pickup-area-form"
              className="btn btn-primary"
              disabled={saving}
            >
              {saving ? 'Saving...' : 'Save Zone'}
            </button>
          </>
        }
      >
        <form
          id="pickup-area-form"
          onSubmit={handleSave}
          style={{ display: 'flex', flexDirection: 'column', gap: 14 }}
        >
          <AlertBanner
            variant="error"
            message={formError}
            onDismiss={() => setFormError('')}
          />

          <FormField
            label="Area Code"
            htmlFor="areaCode"
            error={fieldErrors.areaCode}
          >
            <input
              id="areaCode"
              className={`input mono ${
                fieldErrors.areaCode ? 'input-error' : ''
              }`}
              value={form.areaCode}
              onChange={(e) =>
                setForm((f) => ({ ...f, areaCode: e.target.value }))
              }
              placeholder="SEC-24"
              required
            />
          </FormField>

          <FormField
            label="Area Name"
            htmlFor="areaName"
            error={fieldErrors.areaName}
          >
            <input
              id="areaName"
              className={`input ${fieldErrors.areaName ? 'input-error' : ''}`}
              value={form.areaName}
              onChange={(e) =>
                setForm((f) => ({ ...f, areaName: e.target.value }))
              }
              placeholder="Sector 24 Hub"
              required
            />
          </FormField>

          <FormField
            label="Description"
            htmlFor="areaDesc"
            error={fieldErrors.description}
          >
            <textarea
              id="areaDesc"
              rows={3}
              className="textarea"
              value={form.description}
              onChange={(e) =>
                setForm((f) => ({ ...f, description: e.target.value }))
              }
              placeholder="Pickup landmarks or gate instructions..."
            />
          </FormField>
        </form>
      </Modal>
    </>
  );
}
