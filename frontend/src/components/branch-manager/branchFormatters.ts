export const formatInr = (val?: number | null) => {
  if (val === null || val === undefined || Number.isNaN(Number(val))) return 'Unavailable';
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 2,
  }).format(Number(val));
};

export const formatDateTime = (iso?: string | null) => {
  if (!iso) return 'Unavailable';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleString('en-IN', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
};

export const statusBadge = (status?: string | null) => {
  const s = (status || '').toUpperCase();
  if (['APPROVED', 'VERIFIED', 'SUCCESS', 'OPEN', 'ACTIVE', 'RESOLVED', 'DISBURSED', 'PAID'].includes(s)) {
    return 'bg-emerald-100 text-emerald-800 border-emerald-300';
  }
  if (['PENDING', 'UNDER_REVIEW', 'NEW', 'IN_PROGRESS', 'APPROVAL_PENDING'].includes(s)) {
    return 'bg-amber-100 text-amber-900 border-amber-300';
  }
  if (['ESCALATED', 'RESTRICTED', 'HIGH', 'CRITICAL'].includes(s)) {
    return 'bg-orange-100 text-orange-900 border-orange-300';
  }
  if (['REJECTED', 'FAILED', 'FROZEN', 'CLOSED', 'CANCELLED', 'OVERDUE'].includes(s)) {
    return 'bg-rose-100 text-rose-900 border-rose-300';
  }
  return 'bg-[#E9D9C0] text-[#3F3124] border-[#CEB896]';
};
