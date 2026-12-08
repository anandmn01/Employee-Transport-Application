import React, { useCallback, useEffect, useState } from 'react';
import {
  KeyRound,
  Pencil,
  Plus,
  RefreshCw,
  Search,
  UserCheck,
  UserPlus,
  Users,
  UserX,
} from 'lucide-react';
import { authApi, employeeApi, pickupAreaApi } from '../api/endpoints';
import {
  AlertBanner,
  EmptyState,
  FormField,
  LoadingState,
  Modal,
  Pagination,
  StatusBadge,
} from '../components/UiComponents';

const EMPTY_EMP_FORM = {
  employeeCode: '',
  fullName: '',
  email: '',
  phone: '',
  pickupAreaId: '',
  joiningDate: '',
};

export default function EmployeesPage() {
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
  const [pickupAreas, setPickupAreas] = useState([]);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [toast, setToast] = useState('');

  // Create / Edit Employee modal
  const [empModalOpen, setEmpModalOpen] = useState(false);
  const [editingEmp, setEditingEmp] = useState(null);
  const [empForm, setEmpForm] = useState(EMPTY_EMP_FORM);
  const [empBusy, setEmpBusy] = useState(false);
  const [empFormError, setEmpFormError] = useState('');
  const [empFieldErrors, setEmpFieldErrors] = useState({});

  // Create Login Account modal
  const [accountModalEmp, setAccountModalEmp] = useState(null);
  const [accountPassword, setAccountPassword] = useState('');
  const [accountBusy, setAccountBusy] = useState(false);
  const [accountError, setAccountError] = useState('');
  const [accountFieldErrors, setAccountFieldErrors] = useState({});

  // Reset Password modal
  const [resetModalEmp, setResetModalEmp] = useState(null);
  const [resetPassword, setResetPassword] = useState('');
  const [resetBusy, setResetBusy] = useState(false);
  const [resetError, setResetError] = useState('');
  const [resetFieldErrors, setResetFieldErrors] = useState({});

  const loadAreas = useCallback(async () => {
    try {
      const areas = await pickupAreaApi.getActive();
      setPickupAreas(Array.isArray(areas) ? areas : []);
    } catch {
      // Errors surfaced when loading main page
    }
  }, []);

  const loadPage = useCallback(async (p, sBy, dir) => {
    setLoading(true);
    setError('');
    try {
      const data = await employeeApi.getPage({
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
    loadAreas();
  }, [loadAreas]);

  useEffect(() => {
    loadPage(page, sortBy, direction);
  }, [page, sortBy, direction, loadPage]);

  const openCreateModal = () => {
    setEditingEmp(null);
    setEmpForm({
      ...EMPTY_EMP_FORM,
      pickupAreaId: pickupAreas[0] ? String(pickupAreas[0].id) : '',
    });
    setEmpFormError('');
    setEmpFieldErrors({});
    setEmpModalOpen(true);
  };

  const openEditModal = (emp) => {
    setEditingEmp(emp);
    setEmpForm({
      employeeCode: emp.employeeCode || '',
      fullName: emp.fullName || '',
      email: emp.email || '',
      phone: emp.phone || '',
      pickupAreaId: emp.pickupAreaId ? String(emp.pickupAreaId) : '',
      joiningDate: emp.joiningDate || '',
    });
    setEmpFormError('');
    setEmpFieldErrors({});
    setEmpModalOpen(true);
  };

  const handleSaveEmployee = async (e) => {
    e.preventDefault();
    setEmpBusy(true);
    setEmpFormError('');
    setEmpFieldErrors({});

    const payload = {
      employeeCode: empForm.employeeCode.trim(),
      fullName: empForm.fullName.trim(),
      email: empForm.email.trim(),
      phone: empForm.phone.trim(),
      pickupAreaId: empForm.pickupAreaId ? Number(empForm.pickupAreaId) : null,
      joiningDate: empForm.joiningDate || null,
    };

    try {
      if (editingEmp) {
        await employeeApi.update(editingEmp.id, payload);
        setToast(`Updated ${payload.fullName}.`);
      } else {
        await employeeApi.create(payload);
        setToast(`Created employee ${payload.fullName}.`);
      }
      setEmpModalOpen(false);
      await loadPage(page, sortBy, direction);
    } catch (err) {
      setEmpFormError(err.message);
      setEmpFieldErrors(err.fieldErrors || {});
    } finally {
      setEmpBusy(false);
    }
  };

  const handleToggleActive = async (emp) => {
    setError('');
    setToast('');
    try {
      if (emp.active) {
        await employeeApi.deactivate(emp.id);
        setToast(`Deactivated ${emp.fullName}.`);
      } else {
        await employeeApi.reactivate(emp.id);
        setToast(`Reactivated ${emp.fullName}.`);
      }
      await loadPage(page, sortBy, direction);
    } catch (err) {
      setError(err.message);
    }
  };

  const handleCreateAccount = async (e) => {
    e.preventDefault();
    if (!accountModalEmp) return;
    setAccountBusy(true);
    setAccountError('');
    setAccountFieldErrors({});
    try {
      await authApi.createAccount({
        employeeCode: accountModalEmp.employeeCode,
        password: accountPassword,
      });
      setToast(
        `Login account provisioned for ${accountModalEmp.employeeCode}.`
      );
      setAccountModalEmp(null);
      setAccountPassword('');
    } catch (err) {
      setAccountError(err.message);
      setAccountFieldErrors(err.fieldErrors || {});
    } finally {
      setAccountBusy(false);
    }
  };

  const handleResetPassword = async (e) => {
    e.preventDefault();
    if (!resetModalEmp) return;
    setResetBusy(true);
    setResetError('');
    setResetFieldErrors({});
    try {
      const res = await authApi.resetEmployeePassword(
        resetModalEmp.employeeCode,
        resetPassword
      );
      setToast(
        res?.message ||
          `Password reset for ${resetModalEmp.employeeCode}.`
      );
      setResetModalEmp(null);
      setResetPassword('');
    } catch (err) {
      setResetError(err.message);
      setResetFieldErrors(err.fieldErrors || {});
    } finally {
      setResetBusy(false);
    }
  };

  const normalizedSearch = search.trim().toLowerCase();
  const rows = (pageData.content || []).filter((emp) => {
    if (!normalizedSearch) return true;
    return (
      emp.employeeCode?.toLowerCase().includes(normalizedSearch) ||
      emp.fullName?.toLowerCase().includes(normalizedSearch) ||
      emp.email?.toLowerCase().includes(normalizedSearch) ||
      emp.pickupAreaName?.toLowerCase().includes(normalizedSearch)
    );
  });

  return (
    <>
      <div className="page-header">
        <div>
          <h1>Employees &amp; Credentials</h1>
          <p>
            Manage employee profiles, pickup zones, login provisioning, and
            password resets.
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
            onClick={openCreateModal}
          >
            <Plus size={16} />
            Add Employee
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
              <option value="employeeCode">Sort: Code</option>
              <option value="fullName">Sort: Name</option>
              <option value="joiningDate">Sort: Joining Date</option>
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
          <LoadingState label="Loading employees..." />
        ) : rows.length === 0 ? (
          <EmptyState
            icon={Users}
            title="No employees found"
            description="Add your first employee or adjust page filters."
          />
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Code</th>
                  <th>Employee</th>
                  <th>Phone</th>
                  <th>Pickup Zone</th>
                  <th>Joined</th>
                  <th>Status</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((emp) => (
                  <tr key={emp.id}>
                    <td className="mono">{emp.employeeCode}</td>
                    <td>
                      <div style={{ fontWeight: 600 }}>{emp.fullName}</div>
                      <div
                        style={{
                          fontSize: '0.78rem',
                          color: 'var(--ink-muted)',
                        }}
                      >
                        {emp.email}
                      </div>
                    </td>
                    <td className="mono">{emp.phone}</td>
                    <td>
                      {emp.pickupAreaName}{' '}
                      <span
                        className="mono"
                        style={{ fontSize: '0.76rem', color: 'var(--ink-muted)' }}
                      >
                        ({emp.pickupAreaCode})
                      </span>
                    </td>
                    <td className="mono">{emp.joiningDate || '—'}</td>
                    <td>
                      <StatusBadge
                        status={emp.active ? 'ACTIVE' : 'INACTIVE'}
                        label={emp.active ? 'Active' : 'Inactive'}
                      />
                    </td>
                    <td>
                      <div className="actions-cell">
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          onClick={() => openEditModal(emp)}
                        >
                          <Pencil size={13} />
                          Edit
                        </button>
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          disabled={!emp.active}
                          onClick={() => {
                            setAccountError('');
                            setAccountFieldErrors({});
                            setAccountPassword('');
                            setAccountModalEmp(emp);
                          }}
                          title="Create login credentials"
                        >
                          <UserPlus size={13} />
                          Login
                        </button>
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          onClick={() => {
                            setResetError('');
                            setResetFieldErrors({});
                            setResetPassword('');
                            setResetModalEmp(emp);
                          }}
                          title="Reset employee password"
                        >
                          <KeyRound size={13} />
                          Reset PW
                        </button>
                        <button
                          type="button"
                          className={`btn btn-sm ${
                            emp.active ? 'btn-danger' : 'btn-success'
                          }`}
                          onClick={() => handleToggleActive(emp)}
                        >
                          {emp.active ? (
                            <>
                              <UserX size={13} />
                              Deactivate
                            </>
                          ) : (
                            <>
                              <UserCheck size={13} />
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

      {/* Create / Edit Employee Modal */}
      <Modal
        open={empModalOpen}
        onClose={() => setEmpModalOpen(false)}
        title={editingEmp ? `Edit ${editingEmp.employeeCode}` : 'Add Employee'}
        footer={
          <>
            <button
              type="button"
              className="btn btn-secondary"
              onClick={() => setEmpModalOpen(false)}
            >
              Cancel
            </button>
            <button
              type="submit"
              form="employee-form"
              className="btn btn-primary"
              disabled={empBusy}
            >
              {empBusy ? 'Saving...' : 'Save Employee'}
            </button>
          </>
        }
      >
        <form
          id="employee-form"
          onSubmit={handleSaveEmployee}
          style={{ display: 'flex', flexDirection: 'column', gap: 14 }}
        >
          <AlertBanner
            variant="error"
            message={empFormError}
            onDismiss={() => setEmpFormError('')}
          />

          <div className="grid-2">
            <FormField
              label="Employee Code"
              htmlFor="empCode"
              error={empFieldErrors.employeeCode}
            >
              <input
                id="empCode"
                className={`input ${
                  empFieldErrors.employeeCode ? 'input-error' : ''
                }`}
                value={empForm.employeeCode}
                onChange={(e) =>
                  setEmpForm((f) => ({ ...f, employeeCode: e.target.value }))
                }
                placeholder="EMP-1002"
                required
              />
            </FormField>

            <FormField
              label="Full Name"
              htmlFor="empName"
              error={empFieldErrors.fullName}
            >
              <input
                id="empName"
                className={`input ${
                  empFieldErrors.fullName ? 'input-error' : ''
                }`}
                value={empForm.fullName}
                onChange={(e) =>
                  setEmpForm((f) => ({ ...f, fullName: e.target.value }))
                }
                required
              />
            </FormField>
          </div>

          <div className="grid-2">
            <FormField
              label="Email"
              htmlFor="empEmail"
              error={empFieldErrors.email}
            >
              <input
                id="empEmail"
                type="email"
                className={`input ${empFieldErrors.email ? 'input-error' : ''}`}
                value={empForm.email}
                onChange={(e) =>
                  setEmpForm((f) => ({ ...f, email: e.target.value }))
                }
                required
              />
            </FormField>

            <FormField
              label="Phone (10 digits)"
              htmlFor="empPhone"
              error={empFieldErrors.phone}
            >
              <input
                id="empPhone"
                className={`input mono ${
                  empFieldErrors.phone ? 'input-error' : ''
                }`}
                value={empForm.phone}
                onChange={(e) =>
                  setEmpForm((f) => ({ ...f, phone: e.target.value }))
                }
                pattern="[0-9]{10}"
                placeholder="9876543210"
                required
              />
            </FormField>
          </div>

          <div className="grid-2">
            <FormField
              label="Pickup Zone"
              htmlFor="empArea"
              error={empFieldErrors.pickupAreaId}
            >
              <select
                id="empArea"
                className="select"
                value={empForm.pickupAreaId}
                onChange={(e) =>
                  setEmpForm((f) => ({ ...f, pickupAreaId: e.target.value }))
                }
                required
              >
                <option value="">Select pickup zone...</option>
                {pickupAreas.map((a) => (
                  <option key={a.id} value={a.id}>
                    {a.areaName} ({a.areaCode})
                  </option>
                ))}
              </select>
            </FormField>

            <FormField
              label="Joining Date"
              htmlFor="empJoining"
              error={empFieldErrors.joiningDate}
            >
              <input
                id="empJoining"
                type="date"
                className="input"
                value={empForm.joiningDate}
                onChange={(e) =>
                  setEmpForm((f) => ({ ...f, joiningDate: e.target.value }))
                }
              />
            </FormField>
          </div>
        </form>
      </Modal>

      {/* Provision Login Account Modal */}
      <Modal
        open={Boolean(accountModalEmp)}
        onClose={() => setAccountModalEmp(null)}
        title={`Provision Login · ${accountModalEmp?.employeeCode || ''}`}
        footer={
          <>
            <button
              type="button"
              className="btn btn-secondary"
              onClick={() => setAccountModalEmp(null)}
            >
              Cancel
            </button>
            <button
              type="submit"
              form="provision-account-form"
              className="btn btn-primary"
              disabled={accountBusy}
            >
              {accountBusy ? 'Creating...' : 'Create Account'}
            </button>
          </>
        }
      >
        <form
          id="provision-account-form"
          onSubmit={handleCreateAccount}
          style={{ display: 'flex', flexDirection: 'column', gap: 14 }}
        >
          <AlertBanner
            variant="error"
            message={accountError}
            onDismiss={() => setAccountError('')}
          />

          <FormField
            label="Employee"
            htmlFor="provisionCode"
          >
            <input
              id="provisionCode"
              className="input mono"
              value={
                accountModalEmp
                  ? `${accountModalEmp.employeeCode} · ${accountModalEmp.fullName}`
                  : ''
              }
              disabled
            />
          </FormField>

          <FormField
            label="Initial Password"
            htmlFor="provisionPassword"
            error={accountFieldErrors.password}
            hint="Between 8 and 72 characters."
          >
            <input
              id="provisionPassword"
              type="password"
              className={`input ${
                accountFieldErrors.password ? 'input-error' : ''
              }`}
              value={accountPassword}
              onChange={(e) => setAccountPassword(e.target.value)}
              minLength={8}
              maxLength={72}
              required
            />
          </FormField>
        </form>
      </Modal>

      {/* Reset Employee Password Modal */}
      <Modal
        open={Boolean(resetModalEmp)}
        onClose={() => setResetModalEmp(null)}
        title={`Reset Password · ${resetModalEmp?.employeeCode || ''}`}
        footer={
          <>
            <button
              type="button"
              className="btn btn-secondary"
              onClick={() => setResetModalEmp(null)}
            >
              Cancel
            </button>
            <button
              type="submit"
              form="reset-password-form"
              className="btn btn-primary"
              disabled={resetBusy}
            >
              {resetBusy ? 'Resetting...' : 'Reset Password'}
            </button>
          </>
        }
      >
        <form
          id="reset-password-form"
          onSubmit={handleResetPassword}
          style={{ display: 'flex', flexDirection: 'column', gap: 14 }}
        >
          <AlertBanner
            variant="error"
            message={resetError}
            onDismiss={() => setResetError('')}
          />

          <FormField
            label="New Password"
            htmlFor="resetPasswordInput"
            error={resetFieldErrors.newPassword}
            hint="Between 8 and 72 characters."
          >
            <input
              id="resetPasswordInput"
              type="password"
              className={`input ${
                resetFieldErrors.newPassword ? 'input-error' : ''
              }`}
              value={resetPassword}
              onChange={(e) => setResetPassword(e.target.value)}
              minLength={8}
              maxLength={72}
              required
            />
          </FormField>
        </form>
      </Modal>
    </>
  );
}
