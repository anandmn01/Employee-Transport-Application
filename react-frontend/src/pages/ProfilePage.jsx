import React, { useState } from 'react';
import {
  BadgeCheck,
  Calendar,
  KeyRound,
  Mail,
  MapPin,
  Phone,
  Shield,
} from 'lucide-react';
import { authApi } from '../api/endpoints';
import { useAuth } from '../context/AuthContext';
import {
  AlertBanner,
  FormField,
  StatusBadge,
} from '../components/UiComponents';

export default function ProfilePage() {
  const { user, profile } = useAuth();

  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [success, setSuccess] = useState('');

  const handlePasswordChange = async (e) => {
    e.preventDefault();
    setError('');
    setSuccess('');
    setFieldErrors({});

    if (newPassword !== confirmPassword) {
      setFieldErrors({ confirmPassword: 'Passwords do not match.' });
      return;
    }

    setSaving(true);
    try {
      const res = await authApi.changePassword({
        currentPassword,
        newPassword,
      });
      setSuccess(res?.message || 'Password updated successfully.');
      setCurrentPassword('');
      setNewPassword('');
      setConfirmPassword('');
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
    } finally {
      setSaving(false);
    }
  };

  return (
    <>
      <div className="page-header">
        <div>
          <h1>Profile &amp; Security</h1>
          <p>
            Verified account details from Auth &amp; Employee services and
            self-service password controls.
          </p>
        </div>
      </div>

      <div className="grid-2">
        <div className="card">
          <div className="card-header">
            <div>
              <h2 className="card-title">Employee Identity</h2>
              <p className="card-subtitle">Synced with Employee Service</p>
            </div>
            <StatusBadge
              status={profile?.active === false ? 'INACTIVE' : 'ACTIVE'}
              label={profile?.active === false ? 'Inactive' : 'Active'}
            />
          </div>

          <div
            className="card-body"
            style={{ display: 'flex', flexDirection: 'column', gap: 14 }}
          >
            <div>
              <div style={{ fontSize: '1.25rem', fontWeight: 800 }}>
                {profile?.fullName || user?.fullName}
              </div>
              <div
                className="mono"
                style={{ fontSize: '0.86rem', color: 'var(--primary)' }}
              >
                {profile?.employeeCode || user?.employeeCode}
              </div>
            </div>

            <div
              style={{
                display: 'grid',
                gap: 12,
                paddingTop: 10,
                borderTop: '1px solid var(--border)',
                fontSize: '0.9rem',
              }}
            >
              <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                <Shield size={16} color="var(--ink-muted)" />
                <span>
                  Role: <strong>{user?.role}</strong>
                </span>
              </div>
              <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                <Mail size={16} color="var(--ink-muted)" />
                <span>{profile?.email || 'No email recorded'}</span>
              </div>
              <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                <Phone size={16} color="var(--ink-muted)" />
                <span className="mono">{profile?.phone || '—'}</span>
              </div>
              <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                <MapPin size={16} color="var(--ink-muted)" />
                <span>
                  Pickup Zone:{' '}
                  <strong>
                    {profile?.pickupAreaName || '—'}
                    {profile?.pickupAreaCode
                      ? ` (${profile.pickupAreaCode})`
                      : ''}
                  </strong>
                </span>
              </div>
              <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                <Calendar size={16} color="var(--ink-muted)" />
                <span>
                  Joining Date:{' '}
                  <span className="mono">{profile?.joiningDate || '—'}</span>
                </span>
              </div>
            </div>
          </div>
        </div>

        <div className="card">
          <div className="card-header">
            <div>
              <h2 className="card-title">Change Password</h2>
              <p className="card-subtitle">
                Requires your current password and 8–72 characters
              </p>
            </div>
            <BadgeCheck size={18} color="var(--primary)" />
          </div>

          <form
            className="card-body"
            onSubmit={handlePasswordChange}
            style={{ display: 'flex', flexDirection: 'column', gap: 14 }}
          >
            <AlertBanner
              variant="error"
              message={error}
              onDismiss={() => setError('')}
            />
            <AlertBanner
              variant="success"
              message={success}
              onDismiss={() => setSuccess('')}
            />

            <FormField
              label="Current Password"
              htmlFor="currentPassword"
              error={fieldErrors.currentPassword}
            >
              <input
                id="currentPassword"
                type="password"
                className={`input ${
                  fieldErrors.currentPassword ? 'input-error' : ''
                }`}
                value={currentPassword}
                onChange={(e) => setCurrentPassword(e.target.value)}
                autoComplete="current-password"
                required
              />
            </FormField>

            <FormField
              label="New Password"
              htmlFor="newPassword"
              error={fieldErrors.newPassword}
              hint="Between 8 and 72 characters."
            >
              <input
                id="newPassword"
                type="password"
                className={`input ${
                  fieldErrors.newPassword ? 'input-error' : ''
                }`}
                value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
                minLength={8}
                maxLength={72}
                autoComplete="new-password"
                required
              />
            </FormField>

            <FormField
              label="Confirm New Password"
              htmlFor="confirmPassword"
              error={fieldErrors.confirmPassword}
            >
              <input
                id="confirmPassword"
                type="password"
                className={`input ${
                  fieldErrors.confirmPassword ? 'input-error' : ''
                }`}
                value={confirmPassword}
                onChange={(e) => setConfirmPassword(e.target.value)}
                minLength={8}
                maxLength={72}
                autoComplete="new-password"
                required
              />
            </FormField>

            <div>
              <button
                type="submit"
                className="btn btn-primary"
                disabled={saving}
              >
                <KeyRound size={15} />
                {saving ? 'Updating...' : 'Update Password'}
              </button>
            </div>
          </form>
        </div>
      </div>
    </>
  );
}
