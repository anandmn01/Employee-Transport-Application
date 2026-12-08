import React, { useEffect } from 'react';
import {
  AlertCircle,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Info,
  X,
} from 'lucide-react';
import { formatStatusLabel, getStatusVariant } from '../utils/formatters';

export function StatusBadge({ status, label }) {
  return (
    <span className={`badge ${getStatusVariant(status)}`}>
      {label || formatStatusLabel(status)}
    </span>
  );
}

export function AlertBanner({
  variant = 'error',
  message,
  onDismiss,
}) {
  if (!message) return null;

  const Icon =
    variant === 'success'
      ? CheckCircle2
      : variant === 'info'
        ? Info
        : AlertCircle;

  return (
    <div className={`alert alert-${variant}`} role="alert">
      <div className="alert-content">
        <Icon size={18} style={{ flexShrink: 0, marginTop: 2 }} />
        <span>{message}</span>
      </div>
      {onDismiss && (
        <button
          type="button"
          className="btn btn-ghost btn-sm"
          onClick={onDismiss}
          aria-label="Dismiss message"
        >
          <X size={15} />
        </button>
      )}
    </div>
  );
}

export function FormField({
  label,
  htmlFor,
  error,
  hint,
  children,
}) {
  return (
    <div className="field">
      {label && <label htmlFor={htmlFor}>{label}</label>}
      {children}
      {error && <span className="field-error-text">{error}</span>}
      {!error && hint && <span className="field-hint">{hint}</span>}
    </div>
  );
}

export function Modal({
  open,
  title,
  onClose,
  size = 'md',
  footer,
  children,
}) {
  useEffect(() => {
    if (!open) return undefined;
    const handleKey = (event) => {
      if (event.key === 'Escape') {
        onClose();
      }
    };
    window.addEventListener('keydown', handleKey);
    return () => window.removeEventListener('keydown', handleKey);
  }, [open, onClose]);

  if (!open) return null;

  return (
    <div
      className="modal-backdrop"
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
    >
      <div
        className={`modal-panel ${size === 'lg' ? 'modal-lg' : ''}`}
        role="dialog"
        aria-modal="true"
      >
        <div className="modal-header">
          <h2>{title}</h2>
          <button
            type="button"
            className="btn btn-ghost btn-sm"
            onClick={onClose}
            aria-label="Close dialog"
          >
            <X size={18} />
          </button>
        </div>
        <div className="modal-body">{children}</div>
        {footer && <div className="modal-footer">{footer}</div>}
      </div>
    </div>
  );
}

export function Pagination({
  page,
  totalPages,
  totalElements,
  onPageChange,
}) {
  if (!totalPages && totalElements === 0) return null;

  return (
    <div className="pagination-bar">
      <span>
        Showing page <strong>{page + 1}</strong> of{' '}
        <strong>{Math.max(totalPages, 1)}</strong> ({totalElements} total records)
      </span>
      <div className="filters-row">
        <button
          type="button"
          className="btn btn-secondary btn-sm"
          disabled={page <= 0}
          onClick={() => onPageChange(page - 1)}
        >
          <ChevronLeft size={15} />
          Prev
        </button>
        <button
          type="button"
          className="btn btn-secondary btn-sm"
          disabled={page + 1 >= totalPages}
          onClick={() => onPageChange(page + 1)}
        >
          Next
          <ChevronRight size={15} />
        </button>
      </div>
    </div>
  );
}

export function EmptyState({ icon: Icon, title, description, action }) {
  return (
    <div className="empty-state">
      {Icon && <Icon size={34} strokeWidth={1.6} />}
      <h3>{title}</h3>
      {description && <p style={{ margin: 0, maxWidth: 400 }}>{description}</p>}
      {action && <div style={{ marginTop: 10 }}>{action}</div>}
    </div>
  );
}

export function LoadingState({ label = 'Loading data...' }) {
  return (
    <div className="empty-state">
      <div className="spinner" />
      <span>{label}</span>
    </div>
  );
}
