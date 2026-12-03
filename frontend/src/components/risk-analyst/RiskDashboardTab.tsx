import React, { useEffect, useState } from 'react';
import {
  Activity,
  AlertTriangle,
  ArrowUpRight,
  Clock,
  Eye,
  FileSearch,
  RefreshCw,
  ShieldAlert,
  Snowflake,
  TrendingUp,
  UserX,
} from 'lucide-react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Legend,
  Line,
  LineChart,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { RiskDashboardData } from '../../types';
import { riskAnalystApi } from '../../services/api';
import { CASE_STATUS_STYLES, formatDateTime, formatInr, getSeverityStyle } from './riskFormatters';

interface Props {
  branchCode?: string;
  section?: 'overview' | 'monitoring' | 'alerts' | 'queue' | 'activity';
  onNavigateTab: (tab: string) => void;
  onOpenCase: (caseId: string) => void;
}

const PIE_COLORS = ['#b91c1c', '#ea580c', '#d97706', '#059669', '#2563eb', '#6366f1'];

export const RiskDashboardTab: React.FC<Props> = ({
  branchCode,
  section = 'overview',
  onNavigateTab,
  onOpenCase,
}) => {
  const [data, setData] = useState<RiskDashboardData | null>(null);
  const [period, setPeriod] = useState<'HOUR' | 'DAY' | 'MONTH'>('DAY');
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [actionBusy, setActionBusy] = useState<number | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);

  const loadDashboard = async (silent = false) => {
    try {
      if (!silent) setLoading(true);
      else setRefreshing(true);
      const res = await riskAnalystApi.getDashboard(branchCode, period);
      setData(res);
      setError(null);
    } catch (err: any) {
      setError(err?.response?.data?.message || 'Unable to load risk intelligence dashboard');
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  };

  useEffect(() => {
    loadDashboard(false);
    const timer = window.setInterval(() => loadDashboard(true), 25000);
    return () => window.clearInterval(timer);
  }, [branchCode, period]);

  const handleQuickAlertAction = async (
    alertId: number,
    status: 'UNDER_REVIEW' | 'ESCALATED',
    reason: string
  ) => {
    try {
      setActionBusy(alertId);
      await riskAnalystApi.actionAlert(alertId, { status, reason });
      setFeedback(`Alert #${alertId} moved to ${status}`);
      await loadDashboard(true);
    } catch (err: any) {
      setError(err?.response?.data?.message || 'Alert update failed');
    } finally {
      setActionBusy(null);
    }
  };

  const handleCreateCaseFromAlert = async (alert: any) => {
    try {
      setActionBusy(alert.id);
      const created = await riskAnalystApi.createCase({
        title: `Investigation: ${alert.alertCategory || 'Risk Alert'} (#${alert.id})`,
        linkedAlertId: alert.id,
        transactionId: alert.transactionId,
        accountNumber: alert.accountNumber,
        riskCategory: alert.alertCategory || 'FRAUD_ALERT',
        severity: alert.riskLevel || 'HIGH',
        initialFindings: alert.reason || 'Initiated from dashboard surveillance queue.',
      });
      setFeedback(`Investigation ${created.caseId} opened for Alert #${alert.id}`);
      onOpenCase(created.caseId);
    } catch (err: any) {
      setError(err?.response?.data?.message || 'Failed to create investigation case');
    } finally {
      setActionBusy(null);
    }
  };

  if (loading && !data) {
    return (
      <div className="bg-white rounded-xl border border-slate-200 p-10 text-center text-slate-500">
        Loading real-time risk surveillance telemetry...
      </div>
    );
  }

  if (error && !data) {
    return (
      <div className="bg-red-50 border border-red-200 text-red-800 rounded-xl p-6">
        {error}
      </div>
    );
  }

  if (!data) return null;

  const kpis = [
    {
      label: 'Total Txns Monitored',
      value: (data.totalTransactionsMonitored ?? 0).toLocaleString(),
      sub: 'Scoped branch transaction surveillance',
      icon: Activity,
      tone: 'border-slate-200 hover:border-blue-400',
      badge: 'text-blue-700 bg-blue-50',
      targetTab: 'transactions',
    },
    {
      label: 'Suspicious Transactions',
      value: (data.suspiciousTransactions ?? 0).toLocaleString(),
      sub: `${data.suspiciousDelta >= 0 ? '+' : ''}${data.suspiciousDelta ?? 0} vs previous 30d`,
      icon: AlertTriangle,
      tone: 'border-amber-200 hover:border-amber-400',
      badge: 'text-amber-800 bg-amber-50',
      targetTab: 'transactions',
    },
    {
      label: 'Critical Risk Alerts',
      value: (data.criticalRiskAlerts ?? 0).toLocaleString(),
      sub: 'Immediate SLA escalation priority',
      icon: ShieldAlert,
      tone: 'border-red-300 bg-red-50/40 hover:border-red-500',
      badge: 'text-red-800 bg-red-100',
      targetTab: 'fraud-alerts',
    },
    {
      label: 'High-Risk Customers',
      value: (data.highRiskCustomers ?? 0).toLocaleString(),
      sub: 'Explainable score >= 70 or KYC exceptions',
      icon: UserX,
      tone: 'border-orange-200 hover:border-orange-400',
      badge: 'text-orange-800 bg-orange-50',
      targetTab: 'customers',
    },
    {
      label: 'Open Investigations',
      value: (data.openInvestigations ?? 0).toLocaleString(),
      sub: 'Formal investigation cases in progress',
      icon: FileSearch,
      tone: 'border-indigo-200 hover:border-indigo-400',
      badge: 'text-indigo-800 bg-indigo-50',
      targetTab: 'investigations',
    },
    {
      label: 'Pending Risk Reviews',
      value: (data.pendingRiskReviews ?? 0).toLocaleString(),
      sub: 'Unverified open/under-review system alerts',
      icon: ShieldAlert,
      tone: 'border-amber-200 hover:border-amber-400',
      badge: 'text-amber-700 bg-amber-50',
      targetTab: 'fraud-alerts',
    },
    {
      label: 'Escalated Cases',
      value: (data.escalatedCases ?? 0).toLocaleString(),
      sub: 'Escalated to compliance / underwriting',
      icon: Snowflake,
      tone: 'border-cyan-200 hover:border-cyan-400',
      badge: 'text-cyan-800 bg-cyan-50',
      targetTab: 'escalated-cases',
    },
    {
      label: 'Resolved Cases',
      value: (data.resolvedCases ?? 0).toLocaleString(),
      sub: `${data.resolvedDelta >= 0 ? '+' : ''}${data.resolvedDelta ?? 0} verified resolved/closed`,
      icon: TrendingUp,
      tone: 'border-emerald-200 hover:border-emerald-400',
      badge: 'text-emerald-700 bg-emerald-50',
      targetTab: 'resolved-cases',
    },
  ];

  const showCharts = section === 'overview' || section === 'monitoring';
  const showAlertsTable = section === 'overview' || section === 'alerts' || section === 'monitoring';
  const showQueue = section === 'overview' || section === 'queue';
  const showFeed = section === 'overview' || section === 'monitoring' || section === 'activity';

  return (
    <div className="space-y-6">
      {/* Header Control Bar */}
      <div className="flex flex-col md:flex-row md:items-center md:justify-between gap-3 bg-white border border-slate-200 rounded-xl p-4 shadow-sm">
        <div>
          <div className="flex items-center gap-2">
            <span className="inline-flex h-2.5 w-2.5 rounded-full bg-emerald-500 animate-pulse" />
            <h2 className="text-lg font-bold text-slate-900">
              Risk Surveillance Command — {data.branchCode} ({data.branchName})
            </h2>
          </div>
          <p className="text-xs text-slate-500 mt-0.5">
            Last telemetry sync: {formatDateTime(data.lastRefreshedAt)} • Auto-polling every 25s • Unverified Alerts vs Confirmed Cases tracked separately
          </p>
        </div>
        <div className="flex items-center gap-2">
          <div className="inline-flex rounded-lg border border-slate-200 bg-slate-50 p-0.5">
            {(['HOUR', 'DAY', 'MONTH'] as const).map((p) => (
              <button
                key={p}
                onClick={() => setPeriod(p)}
                className={`px-3 py-1.5 text-xs font-semibold rounded-md transition ${
                  period === p ? 'bg-slate-900 text-white shadow-sm' : 'text-slate-600 hover:text-slate-900'
                }`}
              >
                {p}
              </button>
            ))}
          </div>
          <button
            onClick={() => loadDashboard(true)}
            disabled={refreshing}
            className="inline-flex items-center gap-1.5 px-3 py-2 text-xs font-semibold rounded-lg border border-slate-300 bg-white text-slate-700 hover:bg-slate-50 disabled:opacity-50"
          >
            <RefreshCw className={`w-3.5 h-3.5 ${refreshing ? 'animate-spin' : ''}`} />
            Refresh
          </button>
        </div>
      </div>

      {feedback && (
        <div className="bg-emerald-50 border border-emerald-200 text-emerald-800 px-4 py-2.5 rounded-lg text-sm flex items-center justify-between">
          <span>{feedback}</span>
          <button onClick={() => setFeedback(null)} className="text-xs font-semibold underline">
            Dismiss
          </button>
        </div>
      )}

      {/* 8 Actionable KPI Cards */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        {kpis.map((card) => {
          const Icon = card.icon;
          return (
            <button
              key={card.label}
              onClick={() => onNavigateTab(card.targetTab)}
              className={`text-left bg-white border ${card.tone} rounded-xl p-4 shadow-sm transition group`}
            >
              <div className="flex items-start justify-between">
                <span className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                  {card.label}
                </span>
                <span className={`p-1.5 rounded-lg ${card.badge}`}>
                  <Icon className="w-4 h-4" />
                </span>
              </div>
              <div className="mt-2 flex items-baseline justify-between">
                <span className="text-2xl font-bold text-slate-900">{card.value}</span>
                <ArrowUpRight className="w-4 h-4 text-slate-400 group-hover:text-slate-800 transition" />
              </div>
              <p className="mt-1 text-xs text-slate-500">{card.sub}</p>
            </button>
          );
        })}
      </div>

      {/* 6 Interactive Charts */}
      {showCharts && (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
          {/* Chart 1 */}
          <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm">
            <h3 className="text-sm font-bold text-slate-800 mb-1">
              Suspicious Alerts Over Time ({period})
            </h3>
            <p className="text-xs text-slate-500 mb-3">
              Incoming system & analyst alerts grouped by selected time interval
            </p>
            <div className="h-64">
              <ResponsiveContainer width="100%" height="100%">
                <LineChart data={data.suspiciousTransactionsOverTime || []}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                  <XAxis dataKey="period" tick={{ fontSize: 11 }} />
                  <YAxis tick={{ fontSize: 11 }} allowDecimals={false} />
                  <Tooltip />
                  <Legend wrapperStyle={{ fontSize: 12 }} />
                  <Line type="monotone" dataKey="alerts" name="Alerts Triggered" stroke="#d97706" strokeWidth={2} />
                </LineChart>
              </ResponsiveContainer>
            </div>
          </div>

          {/* Chart 2 */}
          <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm">
            <h3 className="text-sm font-bold text-slate-800 mb-1">Risk Severity Distribution</h3>
            <p className="text-xs text-slate-500 mb-3">Transaction & alert assessments grouped by severity tier</p>
            <div className="h-64">
              <ResponsiveContainer width="100%" height="100%">
                <PieChart>
                  <Pie
                    data={data.riskLevelDistribution || []}
                    dataKey="count"
                    nameKey="level"
                    innerRadius={52}
                    outerRadius={88}
                    paddingAngle={3}
                  >
                    {(data.riskLevelDistribution || []).map((entry, idx) => (
                      <Cell key={entry.level} fill={PIE_COLORS[idx % PIE_COLORS.length]} />
                    ))}
                  </Pie>
                  <Tooltip />
                  <Legend wrapperStyle={{ fontSize: 12 }} />
                </PieChart>
              </ResponsiveContainer>
            </div>
          </div>

          {/* Chart 3 */}
          <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm">
            <h3 className="text-sm font-bold text-slate-800 mb-1">Triggered Risk Categories</h3>
            <p className="text-xs text-slate-500 mb-3">Count of anomaly triggers across rule categories</p>
            <div className="h-64">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={data.transactionRiskCategories || []}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                  <XAxis dataKey="category" tick={{ fontSize: 10 }} />
                  <YAxis tick={{ fontSize: 11 }} allowDecimals={false} />
                  <Tooltip />
                  <Bar dataKey="count" name="Triggered Count" fill="#ea580c" radius={[6, 6, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          </div>

          {/* Chart 4 */}
          <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm">
            <h3 className="text-sm font-bold text-slate-800 mb-1">Monthly Risk Trend (Alerts vs Confirmed)</h3>
            <p className="text-xs text-slate-500 mb-3">Distinctly tracks generated alerts vs confirmed suspicious, false positives & resolved cases</p>
            <div className="h-64">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={data.monthlyRiskTrend || []}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                  <XAxis dataKey="month" tick={{ fontSize: 11 }} />
                  <YAxis tick={{ fontSize: 11 }} allowDecimals={false} />
                  <Tooltip />
                  <Legend wrapperStyle={{ fontSize: 12 }} />
                  <Bar dataKey="alertsGenerated" name="Alerts Generated" fill="#d97706" />
                  <Bar dataKey="confirmedSuspicious" name="Confirmed Suspicious" fill="#dc2626" />
                  <Bar dataKey="resolvedCases" name="Resolved Cases" fill="#2563eb" />
                </BarChart>
              </ResponsiveContainer>
            </div>
          </div>

          {/* Chart 5 */}
          <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm">
            <h3 className="text-sm font-bold text-slate-800 mb-1">Customer Risk Tier Distribution</h3>
            <p className="text-xs text-slate-500 mb-3">Explainable KYC + behavioral risk tier counts</p>
            <div className="h-64">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={data.customerRiskDistribution || []}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                  <XAxis dataKey="level" tick={{ fontSize: 11 }} />
                  <YAxis tick={{ fontSize: 11 }} allowDecimals={false} />
                  <Tooltip />
                  <Bar dataKey="count" name="Customers" fill="#2563eb" radius={[6, 6, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          </div>

          {/* Chart 6 */}
          <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm">
            <h3 className="text-sm font-bold text-slate-800 mb-1">Investigation Pipeline & Resolution</h3>
            <p className="text-xs text-slate-500 mb-3">State-machine distribution of formal cases</p>
            <div className="h-64">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={data.investigationStatusBreakdown || []}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                  <XAxis dataKey="status" tick={{ fontSize: 10 }} />
                  <YAxis tick={{ fontSize: 11 }} allowDecimals={false} />
                  <Tooltip />
                  <Bar dataKey="count" name="Cases" fill="#4f46e5" radius={[6, 6, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          </div>
        </div>
      )}

      {/* Alerts + Investigation Queue */}
      <div className="grid grid-cols-1 xl:grid-cols-3 gap-5">
        {showAlertsTable && (
          <div className="xl:col-span-2 bg-white border border-slate-200 rounded-xl shadow-sm overflow-hidden">
            <div className="px-4 py-3 border-b border-slate-200 flex items-center justify-between">
              <div>
                <h3 className="text-sm font-bold text-slate-900">Recent High-Priority Risk Alerts</h3>
                <p className="text-xs text-slate-500">Review, open investigation cases, or escalate directly</p>
              </div>
              <button
                onClick={() => onNavigateTab('fraud-alerts')}
                className="text-xs font-semibold text-blue-700 hover:underline"
              >
                Full Alerts Console →
              </button>
            </div>
            <div className="overflow-x-auto">
              <table className="min-w-full text-xs">
                <thead className="bg-slate-50 text-slate-600 uppercase">
                  <tr>
                    <th className="px-3 py-2 text-left">Severity</th>
                    <th className="px-3 py-2 text-left">Alert / Account</th>
                    <th className="px-3 py-2 text-right">Amount</th>
                    <th className="px-3 py-2 text-left">Status</th>
                    <th className="px-3 py-2 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {data.recentRiskAlerts.length === 0 ? (
                    <tr>
                      <td colSpan={5} className="px-4 py-6 text-center text-slate-500">
                        No open risk alerts found for {data.branchCode}.
                      </td>
                    </tr>
                  ) : (
                    data.recentRiskAlerts.map((a) => {
                      const sev = getSeverityStyle(a.riskLevel);
                      return (
                        <tr key={a.id} className="hover:bg-slate-50">
                          <td className="px-3 py-2.5">
                            <span className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-full border font-semibold ${sev.bg} ${sev.text} ${sev.border}`}>
                              <span className={`w-1.5 h-1.5 rounded-full ${sev.dot}`} />
                              {a.riskLevel}
                            </span>
                          </td>
                          <td className="px-3 py-2.5">
                            <div className="font-semibold text-slate-800">{a.alertCategory || 'FRAUD_ALERT'}</div>
                            <div className="text-slate-500 truncate max-w-xs" title={a.reason}>
                              {a.maskedAccount} • {a.reason}
                            </div>
                          </td>
                          <td className="px-3 py-2.5 text-right font-semibold text-slate-800">
                            {formatInr(a.amount)}
                          </td>
                          <td className="px-3 py-2.5">
                            <span className="px-2 py-0.5 rounded bg-slate-100 text-slate-700 font-medium">
                              {a.status}
                            </span>
                          </td>
                          <td className="px-3 py-2.5 text-right space-x-1 whitespace-nowrap">
                            <button
                              disabled={actionBusy === a.id}
                              onClick={() => handleCreateCaseFromAlert(a)}
                              className="px-2 py-1 rounded bg-indigo-600 text-white font-semibold hover:bg-indigo-700 disabled:opacity-50"
                            >
                              Investigate
                            </button>
                            <button
                              disabled={actionBusy === a.id}
                              onClick={() =>
                                handleQuickAlertAction(a.id, 'UNDER_REVIEW', 'Picked up for analyst inspection')
                              }
                              className="px-2 py-1 rounded border border-slate-300 text-slate-700 hover:bg-slate-100"
                            >
                              Review
                            </button>
                            <button
                              disabled={actionBusy === a.id}
                              onClick={() =>
                                handleQuickAlertAction(a.id, 'ESCALATED', 'Escalated for supervisor review')
                              }
                              className="px-2 py-1 rounded bg-red-600 text-white font-semibold hover:bg-red-700"
                            >
                              Escalate
                            </button>
                          </td>
                        </tr>
                      );
                    })
                  )}
                </tbody>
              </table>
            </div>
          </div>
        )}

        {/* Investigation Queue */}
        {showQueue && (
          <div className="bg-white border border-slate-200 rounded-xl shadow-sm overflow-hidden">
            <div className="px-4 py-3 border-b border-slate-200 flex items-center justify-between">
              <div className="flex items-center gap-1.5">
                <Clock className="w-4 h-4 text-indigo-600" />
                <h3 className="text-sm font-bold text-slate-900">Investigation Queue</h3>
              </div>
              <button
                onClick={() => onNavigateTab('investigations')}
                className="text-xs font-semibold text-indigo-700 hover:underline"
              >
                All Cases →
              </button>
            </div>
            <div className="divide-y divide-slate-100">
              {data.investigationQueue.length === 0 ? (
                <div className="p-6 text-center text-xs text-slate-500">Queue is clear.</div>
              ) : (
                data.investigationQueue.map((c) => {
                  const sev = getSeverityStyle(c.severity);
                  const isCrit = c.severity === 'CRITICAL' || c.status === 'ESCALATED';
                  return (
                    <div
                      key={c.caseId}
                      className={`p-3.5 hover:bg-slate-50 transition ${isCrit ? 'border-l-4 border-l-red-500' : ''}`}
                    >
                      <div className="flex items-center justify-between gap-2">
                        <span className="text-xs font-mono font-bold text-slate-800">{c.caseId}</span>
                        <span className={`px-2 py-0.5 text-[11px] rounded-full border font-semibold ${sev.bg} ${sev.text} ${sev.border}`}>
                          {c.severity}
                        </span>
                      </div>
                      <p className="text-xs font-semibold text-slate-900 mt-1 line-clamp-1">{c.title}</p>
                      <div className="mt-1.5 flex items-center justify-between text-[11px] text-slate-500">
                        <span className={`px-1.5 py-0.5 rounded border ${CASE_STATUS_STYLES[c.status] || 'bg-slate-100'}`}>
                          {c.status}
                        </span>
                        <button
                          onClick={() => onOpenCase(c.caseId)}
                          className="inline-flex items-center gap-1 font-semibold text-indigo-700 hover:underline"
                        >
                          <Eye className="w-3.5 h-3.5" /> Open
                        </button>
                      </div>
                    </div>
                  );
                })
              )}
            </div>
          </div>
        )}
      </div>

      {/* Live Telemetry & Recent Audit Activities */}
      {showFeed && (
        <div className="bg-white border border-slate-200 rounded-xl shadow-sm p-4">
          <div className="flex items-center justify-between mb-3">
            <h3 className="text-sm font-bold text-slate-900">Live Risk Telemetry & Analyst Activity Stream</h3>
            <button onClick={() => onNavigateTab('audit-logs')} className="text-xs font-semibold text-blue-700 hover:underline">
              Full Audit Trail →
            </button>
          </div>
          <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-3">
            {(!data.liveMonitoredTransactions || data.liveMonitoredTransactions.length === 0) ? (
              <div className="text-xs text-slate-500">No recent transaction telemetry recorded yet.</div>
            ) : (
              data.liveMonitoredTransactions.map((tx, idx) => (
                <div key={idx} className="border border-slate-200 rounded-lg p-3 bg-slate-50/70 text-xs">
                  <div className="flex items-center justify-between font-semibold text-slate-800">
                    <span>{tx.transactionId}</span>
                    <span className="text-[11px] font-bold text-indigo-700">{tx.riskLevel || 'LOW'}</span>
                  </div>
                  <p className="text-slate-600 mt-1">{tx.transactionType} • {formatInr(tx.amount)} ({tx.status})</p>
                  <p className="text-[11px] text-slate-400 mt-1">{formatDateTime(tx.createdAt)}</p>
                </div>
              ))
            )}
          </div>
        </div>
      )}
    </div>
  );
};
