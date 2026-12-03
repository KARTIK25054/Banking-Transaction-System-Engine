export const SEVERITY_STYLES: Record<string, { bg: string; text: string; border: string; dot: string }> = {
  CRITICAL: { bg: 'bg-red-50', text: 'text-red-800', border: 'border-red-300', dot: 'bg-red-600' },
  HIGH: { bg: 'bg-orange-50', text: 'text-orange-800', border: 'border-orange-300', dot: 'bg-orange-600' },
  MEDIUM: { bg: 'bg-amber-50', text: 'text-amber-800', border: 'border-amber-300', dot: 'bg-amber-500' },
  LOW: { bg: 'bg-emerald-50', text: 'text-emerald-800', border: 'border-emerald-300', dot: 'bg-emerald-600' },
  INFO: { bg: 'bg-blue-50', text: 'text-blue-800', border: 'border-blue-300', dot: 'bg-blue-600' },
};

export function getSeverityStyle(severity?: string) {
  const key = (severity || 'MEDIUM').toUpperCase();
  return SEVERITY_STYLES[key] || SEVERITY_STYLES.INFO;
}

export const CASE_STATUS_STYLES: Record<string, string> = {
  NEW: 'bg-slate-100 text-slate-800 border-slate-300',
  ASSIGNED: 'bg-blue-50 text-blue-800 border-blue-200',
  UNDER_INVESTIGATION: 'bg-indigo-50 text-indigo-800 border-indigo-200',
  AWAITING_INFORMATION: 'bg-amber-50 text-amber-800 border-amber-200',
  ESCALATED: 'bg-red-50 text-red-800 border-red-300',
  RESOLVED: 'bg-emerald-50 text-emerald-800 border-emerald-200',
  CLOSED: 'bg-slate-200 text-slate-700 border-slate-300',
};

export const VALID_CASE_TRANSITIONS: Record<string, string[]> = {
  NEW: ['ASSIGNED', 'UNDER_INVESTIGATION', 'ESCALATED'],
  ASSIGNED: ['UNDER_INVESTIGATION', 'AWAITING_INFORMATION', 'ESCALATED', 'RESOLVED'],
  UNDER_INVESTIGATION: ['AWAITING_INFORMATION', 'ESCALATED', 'RESOLVED'],
  AWAITING_INFORMATION: ['UNDER_INVESTIGATION', 'ESCALATED', 'RESOLVED'],
  ESCALATED: ['UNDER_INVESTIGATION', 'RESOLVED', 'CLOSED'],
  RESOLVED: ['CLOSED', 'UNDER_INVESTIGATION'],
  CLOSED: [],
};

export function formatInr(amount?: number | null): string {
  if (amount === undefined || amount === null || Number.isNaN(Number(amount))) return '₹0';
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 2,
  }).format(Number(amount));
}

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
  });
}

export function getScoreColor(score: number): string {
  if (score >= 70) return 'text-red-700 bg-red-50 border-red-200';
  if (score >= 40) return 'text-amber-700 bg-amber-50 border-amber-200';
  return 'text-emerald-700 bg-emerald-50 border-emerald-200';
}
