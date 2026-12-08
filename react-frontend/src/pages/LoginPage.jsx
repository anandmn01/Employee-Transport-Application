import React, { useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import {
  Bus,
  ChevronDown,
  ChevronUp,
  KeyRound,
  Lock,
  ShieldCheck,
  Users,
} from 'lucide-react';
import { authApi } from '../api/endpoints';
import { useAuth } from '../context/AuthContext';
import { AlertBanner, FormField } from '../components/UiComponents';

export default function LoginPage() {
  const { login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const from = location.state?.from?.pathname || '/dashboard';

  const [employeeCode, setEmployeeCode] = useState('');
  const [password, setPassword] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});

  const [showBootstrap, setShowBootstrap] = useState(false);
  const [bootstrapSecret, setBootstrapSecret] = useState('');
  const [adminPassword, setAdminPassword] = useState('');
  const [bootstrapLoading, setBootstrapLoading] = useState(false);
  const [bootstrapError, setBootstrapError] = useState('');
  const [bootstrapFieldErrors, setBootstrapFieldErrors] = useState({});
  const [bootstrapSuccess, setBootstrapSuccess] = useState('');

  const handleLogin = async (e) => {
    e.preventDefault();
    setSubmitting(true);
    setError('');
    setFieldErrors({});
    try {
      await login(employeeCode.trim(), password);
      navigate(from, { replace: true });
    } catch (err) {
      setError(err.message);
      setFieldErrors(err.fieldErrors || {});
    } finally {
      setSubmitting(false);
    }
  };

  const handleBootstrapAdmin = async (e) => {
    e.preventDefault();
    setBootstrapLoading(true);
    setBootstrapError('');
    setBootstrapFieldErrors({});
    setBootstrapSuccess('');
    try {
      const res = await authApi.bootstrapAdmin(bootstrapSecret, adminPassword);
      setBootstrapSuccess(
        res?.message || 'Initial administrator account provisioned.'
      );
      setBootstrapSecret('');
      setAdminPassword('');
    } catch (err) {
      setBootstrapError(err.message);
      setBootstrapFieldErrors(err.fieldErrors || {});
    } finally {
      setBootstrapLoading(false);
    }
  };

  return (
    <div className="auth-page">
      <section className="auth-hero">
        <div>
          <div style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
            <div className="brand-mark">
              <Bus size={22} />
            </div>
            <div>
              <div style={{ fontWeight: 800, fontSize: '1.1rem' }}>
                FleetPulse Portal
              </div>
              <div style={{ fontSize: '0.8rem', color: '#99f6e4' }}>
                Corporate Mobility Platform
              </div>
            </div>
          </div>

          <h1>Corporate commute & dispatch in one place.</h1>
          <p>
            Manage daily shift batching, driver &amp; vehicle assignments, pickup
            zones, and live employee trip rosters through the API Gateway.
          </p>

          <div className="auth-feature-list">
            <div className="auth-feature">
              <ShieldCheck size={20} color="#5eead4" style={{ flexShrink: 0 }} />
              <div>
                <div style={{ fontWeight: 700, fontSize: '0.92rem' }}>
                  Role-Aware Access Control
                </div>
                <div style={{ fontSize: '0.82rem', color: '#cbd5e1' }}>
                  Dedicated portals for Fleet Administrators and Commuters.
                </div>
              </div>
            </div>

            <div className="auth-feature">
              <Users size={20} color="#5eead4" style={{ flexShrink: 0 }} />
              <div>
                <div style={{ fontWeight: 700, fontSize: '0.92rem' }}>
                  Automated Shift Batching
                </div>
                <div style={{ fontSize: '0.82rem', color: '#cbd5e1' }}>
                  Preview pickup-zone ride groups and confirm capacity-checked
                  trips in seconds.
                </div>
              </div>
            </div>
          </div>
        </div>

        <div style={{ fontSize: '0.8rem', color: '#94a3b8' }}>
          Connected via Spring Cloud Gateway · Port 8081
        </div>
      </section>

      <section className="auth-form-col">
        <div className="auth-card">
          <div>
            <h2 style={{ margin: 0, fontSize: '1.45rem', fontWeight: 800 }}>
              Sign in
            </h2>
            <p
              style={{
                margin: '4px 0 0',
                fontSize: '0.88rem',
                color: 'var(--ink-muted)',
              }}
            >
              Use your employee code and password to continue.
            </p>
          </div>

          <AlertBanner
            variant="error"
            message={error}
            onDismiss={() => setError('')}
          />

          <form
            onSubmit={handleLogin}
            style={{ display: 'flex', flexDirection: 'column', gap: 14 }}
          >
            <FormField
              label="Employee Code"
              htmlFor="employeeCode"
              error={fieldErrors.employeeCode}
            >
              <input
                id="employeeCode"
                className={`input ${
                  fieldErrors.employeeCode ? 'input-error' : ''
                }`}
                placeholder="e.g. EMP-1001"
                value={employeeCode}
                onChange={(e) => setEmployeeCode(e.target.value)}
                autoComplete="username"
                required
              />
            </FormField>

            <FormField
              label="Password"
              htmlFor="password"
              error={fieldErrors.password}
            >
              <input
                id="password"
                type="password"
                className={`input ${fieldErrors.password ? 'input-error' : ''}`}
                placeholder="Enter your password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                autoComplete="current-password"
                required
              />
            </FormField>

            <button
              type="submit"
              className="btn btn-primary"
              disabled={submitting}
              style={{ width: '100%', marginTop: 4 }}
            >
              <Lock size={16} />
              {submitting ? 'Signing in...' : 'Sign In'}
            </button>
          </form>

          <div
            style={{
              borderTop: '1px solid var(--border)',
              paddingTop: 14,
            }}
          >
            <button
              type="button"
              className="btn btn-ghost btn-sm"
              style={{ width: '100%', justifyContent: 'space-between' }}
              onClick={() => setShowBootstrap((v) => !v)}
            >
              <span style={{ display: 'flex', alignItems: 'center', gap: 7 }}>
                <KeyRound size={15} />
                First-Time Admin Bootstrap
              </span>
              {showBootstrap ? <ChevronUp size={15} /> : <ChevronDown size={15} />}
            </button>

            {showBootstrap && (
              <form
                onSubmit={handleBootstrapAdmin}
                style={{
                  marginTop: 12,
                  padding: 14,
                  borderRadius: 10,
                  background: 'var(--surface-subtle)',
                  border: '1px solid var(--border)',
                  display: 'flex',
                  flexDirection: 'column',
                  gap: 12,
                }}
              >
                <div style={{ fontSize: '0.79rem', color: 'var(--ink-muted)' }}>
                  Provisions the configured initial administrator account (
                  <code className="mono">EMP-1001</code> by default) using{' '}
                  <code className="mono">ADMIN_BOOTSTRAP_SECRET</code>.
                </div>

                <AlertBanner
                  variant="error"
                  message={bootstrapError}
                  onDismiss={() => setBootstrapError('')}
                />
                <AlertBanner
                  variant="success"
                  message={bootstrapSuccess}
                  onDismiss={() => setBootstrapSuccess('')}
                />

                <FormField label="Bootstrap Secret" htmlFor="bootstrapSecret">
                  <input
                    id="bootstrapSecret"
                    type="password"
                    className="input"
                    value={bootstrapSecret}
                    onChange={(e) => setBootstrapSecret(e.target.value)}
                    placeholder="X-Admin-Bootstrap-Secret"
                    required
                  />
                </FormField>

                <FormField
                  label="Initial Admin Password"
                  htmlFor="adminPassword"
                  error={bootstrapFieldErrors.password}
                  hint="Must be 12–72 characters."
                >
                  <input
                    id="adminPassword"
                    type="password"
                    className={`input ${
                      bootstrapFieldErrors.password ? 'input-error' : ''
                    }`}
                    value={adminPassword}
                    onChange={(e) => setAdminPassword(e.target.value)}
                    minLength={12}
                    maxLength={72}
                    required
                  />
                </FormField>

                <button
                  type="submit"
                  className="btn btn-secondary btn-sm"
                  disabled={bootstrapLoading}
                >
                  {bootstrapLoading ? 'Provisioning...' : 'Provision Admin'}
                </button>
              </form>
            )}
          </div>
        </div>
      </section>
    </div>
  );
}
