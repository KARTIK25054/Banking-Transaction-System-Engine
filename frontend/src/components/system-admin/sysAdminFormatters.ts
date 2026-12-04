export function formatDateTime(ts?: string | null): string {
  if (!ts) return '—';
  const d = new Date(ts);
  if (Number.isNaN(d.getTime())) return ts;
  return d.toLocaleString('en-IN', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  });
}

export function formatUptime(seconds?: number | null): string {
  if (seconds === undefined || seconds === null || seconds < 0) return 'Unavailable';
  const h = Math.floor(seconds / 3600);
  const m = Math.floor((seconds % 3600) / 60);
  const s = Math.floor(seconds % 60);
  return `${h}h ${m}m ${s}s`;
}

export function getHealthBadgeClass(status?: string): string {
  const s = (status || 'UNKNOWN').toUpperCase();
  if (s === 'OPERATIONAL' || s === 'UP' || s === 'ACTIVE' || s === 'COMPLETED' || s === 'VERIFIED') {
    return 'bg-emerald-50 text-emerald-800 border-emerald-200';
  }
  if (s === 'DEGRADED' || s === 'PENDING_APPROVAL' || s === 'WARNING' || s === 'MEDIUM') {
    return 'bg-amber-50 text-amber-800 border-amber-200';
  }
  if (s === 'UNAVAILABLE' || s === 'FAILED' || s === 'CRITICAL' || s === 'HIGH' || s === 'REVOKED' || s === 'SUSPENDED') {
    return 'bg-red-50 text-red-800 border-red-200';
  }
  return 'bg-slate-100 text-slate-700 border-slate-300';
}
