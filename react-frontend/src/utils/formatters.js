export function formatDate(value) {
  if (!value) return '—';
  return value;
}

export function formatShift(shift) {
  if (shift === 'S1') return 'S1 · Morning';
  if (shift === 'S2') return 'S2 · Evening';
  return shift || '—';
}

export function formatDirection(direction) {
  if (direction === 'TO_OFFICE') return 'To Office';
  if (direction === 'FROM_OFFICE') return 'From Office';
  return direction || '—';
}

export function getStatusVariant(status) {
  switch (status) {
    case 'COMPLETED':
    case 'ACTIVE':
      return 'badge-success';
    case 'ASSIGNED':
      return 'badge-info';
    case 'IN_PROGRESS':
      return 'badge-indigo';
    case 'PLANNING':
      return 'badge-warning';
    case 'CANCELLED':
    case 'INACTIVE':
      return 'badge-danger';
    default:
      return 'badge-neutral';
  }
}

export function getAllowedNextStatuses(currentStatus) {
  switch (currentStatus) {
    case 'PLANNING':
      return ['ASSIGNED', 'CANCELLED'];
    case 'ASSIGNED':
      return ['IN_PROGRESS', 'CANCELLED'];
    case 'IN_PROGRESS':
      return ['COMPLETED'];
    default:
      return [];
  }
}

export function formatStatusLabel(status) {
  if (!status) return 'Unknown';
  return status.replace(/_/g, ' ');
}

export function getInitials(name, fallback = 'ET') {
  if (!name) return fallback;
  const parts = name.trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) return fallback;
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase();
}
