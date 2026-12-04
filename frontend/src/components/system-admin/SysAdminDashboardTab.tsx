import React, { useEffect, useState } from 'react';
import {
  Activity,
  AlertTriangle,
  ArrowUpRight,
  Building2,
  CheckCircle2,
  Cpu,
  Database,
  HardDrive,
  Lock,
  RefreshCw,
  Search,
  Server,
  ShieldAlert,
  Users,
  X,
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
import { systemAdminApi } from '../../services/api';
import { formatDateTime, formatUptime, getHealthBadgeClass } from './sysAdminFormatters';

const PIE_COLORS = ['#2563eb', '#059669', '#d97706', '#dc2626', '#4f46e5', '#0891b2'];

export const SysAdminDashboardTab: React.FC<{
  section?: 'overview' | 'health' | 'performance' | 'security' | 'activity' | 'alerts';
  onNavigateTab: (tab: string) => void;
}> = ({ section = 'overview', onNavigateTab }) => {
  const [data, setData] = useState<any | null>(null);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [globalSearch, setGlobalSearch] = useState('');
  const [selectedEvent, setSelectedEvent] = useState<any | null>(null);
  const [clock, setClock] = useState(() => new Date().toLocaleString());

  const load = async (silent = false) => {
    try {
      if (!silent) setLoading(true);
      else setRefreshing(true);
      const res = await systemAdminApi.getDashboard();
      setData(res);
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  };

  useEffect(() => {
    load(false);
    const tClock = window.setInterval(() => setClock(new Date().toLocaleString()), 1000);
    const tPoll = window.setInterval(() => load(true), 30000);
    return () => {
      window.clearInterval(tClock);
      window.clearInterval(tPoll);
    };
  }, []);

  const handleGlobalSearch = (e: React.FormEvent) => {
    e.preventDefault();
    const q = globalSearch.trim().toLowerCase();
    if (!q) return;
    if (q.includes('role') || q.includes('perm')) onNavigateTab('roles');
    else if (q.includes('branch')) onNavigateTab('branches');
    else if (q.includes('config') || q.includes('mfa') || q.includes('flag')) onNavigateTab('configs');
    else if (q.includes('backup') || q.includes('recover')) onNavigateTab('backups');
    else if (q.includes('audit') || q.includes('log')) onNavigateTab('audit-logs');
    else if (q.includes('health') || q.includes('cpu') || q.includes('metric')) onNavigateTab('monitoring');
    else if (q.includes('sec') || q.includes('incident') || q.includes('session')) onNavigateTab('security');
    else onNavigateTab('users');
  };

  if (loading && !data) {
    return <div className="bg-white border rounded-xl p-10 text-center text-sm text-slate-500">Loading real-time system telemetry...</div>;
  }
  if (!data) return null;

  const health = data.healthOverview || {};
  const metrics = data.infrastructureMetrics || {};
  const sec = data.securityOverview || {};
  const tasks = data.pendingTasks || {};

  const kpis = [
    { label: 'Total Registered Users', value: data.totalRegisteredUsers ?? 0, icon: Users, tab: 'users', tone: 'border-slate-200 hover:border-blue-400' },
    { label: 'Active Users', value: data.activeUsers ?? 0, icon: CheckCircle2, tab: 'users', tone: 'border-emerald-200 hover:border-emerald-400' },
    { label: 'Suspended Users', value: data.suspendedUsers ?? 0, icon: Lock, tab: 'users', tone: 'border-amber-200 hover:border-amber-400' },
    { label: 'Total Branches', value: data.totalBranches ?? 0, icon: Building2, tab: 'branches', tone: 'border-slate-200 hover:border-blue-400' },
    { label: 'Active System Sessions', value: data.activeSystemSessions ?? 0, icon: Activity, tab: 'sessions', tone: 'border-indigo-200 hover:border-indigo-400' },
    { label: 'Failed Login Attempts (24h)', value: data.failedLoginAttempts ?? 0, icon: AlertTriangle, tab: 'security', tone: 'border-orange-200 hover:border-orange-400' },
    { label: 'Pending Access Requests', value: data.pendingAccessRequests ?? 0, icon: ShieldAlert, tab: 'roles', tone: 'border-amber-200 hover:border-amber-400' },
    { label: 'Security Alerts', value: data.securityAlerts ?? 0, icon: ShieldAlert, tab: 'security', tone: 'border-red-200 hover:border-red-400' },
  ];

  const showHealth = section === 'overview' || section === 'health';
  const showInfra = section === 'overview' || section === 'health' || section === 'performance';
  const showCharts = section === 'overview' || section === 'activity' || section === 'performance';
  const showSecurity = section === 'overview' || section === 'security' || section === 'alerts';
  const showActivity = section === 'overview' || section === 'activity' || section === 'alerts';

  return (
    <div className="space-y-6">
      {/* A. Enterprise Dashboard Header */}
      <div className="bg-slate-900 text-white rounded-xl p-5 shadow-sm space-y-4">
        <div className="flex flex-col lg:flex-row lg:items-center lg:justify-between gap-4">
          <div>
            <div className="flex flex-wrap items-center gap-2.5">
              <h1 className="text-xl font-bold tracking-tight">Welcome to System Administration</h1>
              <span className={`px-2.5 py-0.5 text-[11px] font-mono font-bold rounded-full border ${
                data.environment === 'PRODUCTION' ? 'bg-red-900/60 border-red-400 text-red-200' : 'bg-blue-900/60 border-blue-400 text-blue-200'
              }`}>
                ENV: {data.environment}
              </span>
            </div>
            <p className="text-xs text-slate-300 mt-1">
              Centralized control and monitoring of banking application operations, security, users, and infrastructure.
            </p>
            <p className="text-[11px] text-slate-400 mt-1">
              System Time: {clock} • Last Data Refresh: {formatDateTime(data.generatedAt)}
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <form onSubmit={handleGlobalSearch} className="relative">
              <Search className="w-4 h-4 text-slate-400 absolute left-3 top-2.5" />
              <input
                value={globalSearch}
                onChange={(e) => setGlobalSearch(e.target.value)}
                placeholder="Jump to users, roles, audit, backups..."
                className="pl-9 pr-3 py-1.5 text-xs rounded-lg bg-slate-800 border border-slate-700 text-white placeholder-slate-400 w-64"
              />
            </form>
            <button
              onClick={() => load(true)}
              disabled={refreshing}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-semibold rounded-lg bg-blue-600 hover:bg-blue-700 disabled:opacity-50"
            >
              <RefreshCw className={`w-3.5 h-3.5 ${refreshing ? 'animate-spin' : ''}`} /> Refresh
            </button>
          </div>
        </div>
      </div>

      {/* B. 8 Summary Metric Cards */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        {kpis.map((card) => {
          const Icon = card.icon;
          return (
            <button
              key={card.label}
              onClick={() => onNavigateTab(card.tab)}
              className={`text-left bg-white border ${card.tone} rounded-xl p-4 shadow-sm transition group`}
            >
              <div className="flex items-start justify-between">
                <span className="text-xs font-semibold text-slate-500 uppercase tracking-wide">{card.label}</span>
                <Icon className="w-4 h-4 text-slate-500 group-hover:text-blue-600" />
              </div>
              <div className="mt-2 flex items-baseline justify-between">
                <span className="text-2xl font-bold text-slate-900">{Number(card.value).toLocaleString()}</span>
                <ArrowUpRight className="w-4 h-4 text-slate-400 group-hover:text-slate-800" />
              </div>
            </button>
          );
        })}
      </div>

      {/* C. System Health Overview */}
      {showHealth && (
        <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm">
          <div className="flex items-center justify-between mb-3">
            <div>
              <h2 className="text-sm font-bold text-slate-900 flex items-center gap-1.5">
                <Server className="w-4 h-4 text-emerald-700" /> System Health Overview (Actuator + JDBC + Outbox)
              </h2>
              <p className="text-xs text-slate-500">Last health check: {formatDateTime(health.lastCheckedAt)}</p>
            </div>
          </div>
          <div className="grid grid-cols-2 md:grid-cols-4 lg:grid-cols-7 gap-2.5 text-xs">
            {[
              { name: 'Backend API', status: health.backendApi },
              { name: 'Frontend SPA', status: health.frontendAvailability },
              { name: 'PostgreSQL DB', status: health.databaseConnectivity },
              { name: 'Auth / JWT', status: health.authenticationService },
              { name: 'Notifications', status: health.notificationService },
              { name: 'Background Jobs', status: health.backgroundJobs },
              { name: 'Integrations', status: health.externalIntegrations },
            ].map((item) => (
              <div key={item.name} className="border border-slate-200 rounded-lg p-2.5 bg-slate-50/70">
                <div className="font-semibold text-slate-700">{item.name}</div>
                <span className={`inline-block mt-1.5 px-2 py-0.5 text-[11px] font-semibold rounded border ${getHealthBadgeClass(item.status)}`}>
                  {item.status || 'Unknown'}
                </span>
              </div>
            ))}
          </div>
        </div>
      )}

      {/* D. Infrastructure Monitoring (Real Micrometer / Hikari Metrics Only) */}
      {showInfra && (
        <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm">
          <div className="flex flex-col md:flex-row md:items-center md:justify-between gap-2 mb-3">
            <div>
              <h2 className="text-sm font-bold text-slate-900 flex items-center gap-1.5">
                <Cpu className="w-4 h-4 text-blue-700" /> Live Infrastructure & JVM Telemetry (Micrometer / HikariCP)
              </h2>
              <p className="text-xs text-slate-500">
                Direct telemetry from Spring Boot Actuator ({metrics.prometheusEndpoint || '/actuator/prometheus'}). Missing probes display as Unavailable.
              </p>
            </div>
            <button onClick={() => onNavigateTab('monitoring')} className="text-xs font-semibold text-blue-700 hover:underline">
              Full Monitoring Console →
            </button>
          </div>
          <div className="grid grid-cols-2 md:grid-cols-4 gap-3 text-xs">
            <div className="border rounded-lg p-3 bg-slate-50">
              <div className="text-slate-500">CPU (Process / System)</div>
              <div className="text-base font-bold text-slate-900 mt-1">
                {metrics.cpuProcessPct !== null ? `${metrics.cpuProcessPct}%` : 'Unavailable'} /{' '}
                {metrics.cpuSystemPct !== null ? `${metrics.cpuSystemPct}%` : 'Unavailable'}
              </div>
            </div>
            <div className="border rounded-lg p-3 bg-slate-50">
              <div className="text-slate-500">JVM Memory Used</div>
              <div className="text-base font-bold text-slate-900 mt-1">
                {metrics.memoryUsedMb !== null
                  ? `${metrics.memoryUsedMb} MB (${metrics.memoryUsagePct ?? 0}%)`
                  : 'Unavailable'}
              </div>
            </div>
            <div className="border rounded-lg p-3 bg-slate-50">
              <div className="text-slate-500 flex items-center gap-1"><HardDrive className="w-3.5 h-3.5" /> Disk Usage</div>
              <div className="text-base font-bold text-slate-900 mt-1">
                {metrics.diskUsedPct !== null ? `${metrics.diskUsedPct}% (${metrics.diskFreeGb} GB free)` : 'Unavailable'}
              </div>
            </div>
            <div className="border rounded-lg p-3 bg-slate-50">
              <div className="text-slate-500 flex items-center gap-1"><Database className="w-3.5 h-3.5" /> Hikari DB Pool</div>
              <div className="text-base font-bold text-slate-900 mt-1">
                {metrics.dbTotalConnections !== null
                  ? `${metrics.dbActiveConnections} active / ${metrics.dbMaxPoolSize} max`
                  : 'Unavailable'}
              </div>
            </div>
            <div className="border rounded-lg p-3 bg-slate-50">
              <div className="text-slate-500">HTTP Avg Response</div>
              <div className="text-base font-bold text-slate-900 mt-1">{metrics.avgApiResponseMs ?? 0} ms</div>
            </div>
            <div className="border rounded-lg p-3 bg-slate-50">
              <div className="text-slate-500">Total HTTP Throughput</div>
              <div className="text-base font-bold text-slate-900 mt-1">{Number(metrics.httpTotalRequests ?? 0).toLocaleString()} reqs</div>
            </div>
            <div className="border rounded-lg p-3 bg-slate-50">
              <div className="text-slate-500">5xx Error Rate</div>
              <div className="text-base font-bold text-slate-900 mt-1">{metrics.errorRatePct ?? 0}% ({metrics.httpError5xxCount ?? 0} errs)</div>
            </div>
            <div className="border rounded-lg p-3 bg-slate-50">
              <div className="text-slate-500">JVM Service Uptime</div>
              <div className="text-base font-bold text-slate-900 mt-1">{formatUptime(metrics.uptimeSeconds)}</div>
            </div>
          </div>
        </div>
      )}

      {/* E. User Activity Analytics */}
      {showCharts && (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
          <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm">
            <h3 className="text-sm font-bold text-slate-800 mb-2">Authentication Activity (Success vs Failed)</h3>
            <div className="h-60">
              <ResponsiveContainer width="100%" height="100%">
                <LineChart data={data.loginActivityChart || []}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                  <XAxis dataKey="date" tick={{ fontSize: 11 }} />
                  <YAxis allowDecimals={false} tick={{ fontSize: 11 }} />
                  <Tooltip />
                  <Legend wrapperStyle={{ fontSize: 12 }} />
                  <Line type="monotone" dataKey="successLogins" name="Successful Logins" stroke="#059669" strokeWidth={2} />
                  <Line type="monotone" dataKey="failedLogins" name="Failed / Locked" stroke="#dc2626" strokeWidth={2} />
                </LineChart>
              </ResponsiveContainer>
            </div>
          </div>

          <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm">
            <h3 className="text-sm font-bold text-slate-800 mb-2">Users Distribution by Role</h3>
            <div className="h-60">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={data.userDistributionByRoleChart || []}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                  <XAxis dataKey="role" tick={{ fontSize: 10 }} />
                  <YAxis allowDecimals={false} tick={{ fontSize: 11 }} />
                  <Tooltip />
                  <Bar dataKey="count" name="Users" fill="#2563eb" radius={[6, 6, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          </div>

          <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm">
            <h3 className="text-sm font-bold text-slate-800 mb-2">Account Status Breakdown</h3>
            <div className="h-60">
              <ResponsiveContainer width="100%" height="100%">
                <PieChart>
                  <Pie data={data.activeVsInactiveChart || []} dataKey="count" nameKey="status" innerRadius={50} outerRadius={85}>
                    {(data.activeVsInactiveChart || []).map((entry: any, i: number) => (
                      <Cell key={entry.status} fill={PIE_COLORS[i % PIE_COLORS.length]} />
                    ))}
                  </Pie>
                  <Tooltip />
                  <Legend wrapperStyle={{ fontSize: 12 }} />
                </PieChart>
              </ResponsiveContainer>
            </div>
          </div>

          <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm">
            <h3 className="text-sm font-bold text-slate-800 mb-2">Staff Distribution Across Branches</h3>
            <div className="h-60">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={data.employeeDistributionByBranchChart || []}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                  <XAxis dataKey="branchCode" tick={{ fontSize: 11 }} />
                  <YAxis allowDecimals={false} tick={{ fontSize: 11 }} />
                  <Tooltip />
                  <Bar dataKey="employees" name="Assigned Staff" fill="#0f766e" radius={[6, 6, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          </div>
        </div>
      )}

      {/* F & H: Security Overview & Pending Administrative Tasks */}
      {showSecurity && (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
          <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm">
            <div className="flex items-center justify-between mb-3">
              <h3 className="text-sm font-bold text-slate-900">Security Posture Summary</h3>
              <button onClick={() => onNavigateTab('security')} className="text-xs font-semibold text-blue-700 hover:underline">
                Investigate Security →
              </button>
            </div>
            <div className="grid grid-cols-2 sm:grid-cols-3 gap-2.5 text-xs">
              <div className="border rounded-lg p-3 bg-slate-50">
                <div className="text-slate-500">Failed Auth (24h)</div>
                <div className="text-lg font-bold text-slate-900">{sec.failedAuth24h ?? 0}</div>
              </div>
              <div className="border rounded-lg p-3 bg-slate-50">
                <div className="text-slate-500">Suspicious Logins</div>
                <div className="text-lg font-bold text-orange-700">{sec.suspiciousActivities ?? 0}</div>
              </div>
              <div className="border rounded-lg p-3 bg-slate-50">
                <div className="text-slate-500">Open Incidents</div>
                <div className="text-lg font-bold text-red-700">{sec.openIncidents ?? 0}</div>
              </div>
              <div className="border rounded-lg p-3 bg-slate-50">
                <div className="text-slate-500">Locked Accounts</div>
                <div className="text-lg font-bold text-amber-700">{sec.lockedAccounts ?? 0}</div>
              </div>
              <div className="border rounded-lg p-3 bg-slate-50">
                <div className="text-slate-500">Active Sessions</div>
                <div className="text-lg font-bold text-emerald-700">{sec.activeSessions ?? 0}</div>
              </div>
            </div>
          </div>

          <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm">
            <h3 className="text-sm font-bold text-slate-900 mb-3">Pending Administrative Tasks</h3>
            <div className="space-y-2 text-xs">
              {[
                { label: 'Pending Privileged Role Requests', val: tasks.pendingAccessRequests ?? 0, tab: 'roles' },
                { label: 'Pending Config Change Approvals', val: tasks.pendingConfigApprovals ?? 0, tab: 'configs' },
                { label: 'Pending Backup Recovery Approvals', val: tasks.pendingRecoveryApprovals ?? 0, tab: 'backups' },
                { label: 'Open Security Incidents', val: tasks.openSecurityIncidents ?? 0, tab: 'security' },
                { label: 'Failed Outbox Background Jobs', val: tasks.failedBackgroundJobs ?? 0, tab: 'monitoring' },
              ].map((t) => (
                <button
                  key={t.label}
                  onClick={() => onNavigateTab(t.tab)}
                  className="w-full flex items-center justify-between px-3 py-2 border border-slate-200 rounded-lg hover:bg-slate-50"
                >
                  <span className="font-medium text-slate-700">{t.label}</span>
                  <span className={`px-2 py-0.5 rounded font-bold ${t.val > 0 ? 'bg-amber-100 text-amber-800' : 'bg-slate-100 text-slate-600'}`}>
                    {t.val}
                  </span>
                </button>
              ))}
            </div>
          </div>
        </div>
      )}

      {/* G. Recent System Activity */}
      {showActivity && (
        <div className="bg-white border border-slate-200 rounded-xl shadow-sm overflow-hidden">
          <div className="px-4 py-3 border-b border-slate-200 flex items-center justify-between">
            <h3 className="text-sm font-bold text-slate-900">Recent System Activity</h3>
            <button onClick={() => onNavigateTab('audit-logs')} className="text-xs font-semibold text-blue-700 hover:underline">
              Full Immutable Audit Logs →
            </button>
          </div>
          <div className="overflow-x-auto">
            <table className="min-w-full text-xs">
              <thead className="bg-slate-50 text-slate-600 uppercase">
                <tr>
                  <th className="px-3 py-2 text-left">Event ID</th>
                  <th className="px-3 py-2 text-left">Actor</th>
                  <th className="px-3 py-2 text-left">Type / Module</th>
                  <th className="px-3 py-2 text-left">Description</th>
                  <th className="px-3 py-2 text-left">Timestamp</th>
                  <th className="px-3 py-2 text-left">Status</th>
                  <th className="px-3 py-2 text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {(data.recentSystemActivity || []).length === 0 ? (
                  <tr><td colSpan={7} className="px-4 py-6 text-center text-slate-500">No system admin events logged yet.</td></tr>
                ) : (
                  (data.recentSystemActivity || []).map((ev: any) => (
                    <tr key={ev.eventId} className="hover:bg-slate-50">
                      <td className="px-3 py-2 font-mono font-semibold">{ev.eventId}</td>
                      <td className="px-3 py-2 font-medium">{ev.actor}</td>
                      <td className="px-3 py-2">{ev.eventType} <span className="text-slate-400">({ev.module})</span></td>
                      <td className="px-3 py-2 max-w-xs truncate text-slate-600">{ev.description}</td>
                      <td className="px-3 py-2 text-slate-500">{formatDateTime(ev.createdAt)}</td>
                      <td className="px-3 py-2">
                        <span className={`px-2 py-0.5 rounded border font-semibold ${getHealthBadgeClass(ev.status)}`}>{ev.status}</span>
                      </td>
                      <td className="px-3 py-2 text-right">
                        <button onClick={() => setSelectedEvent(ev)} className="text-blue-700 font-semibold hover:underline">Inspect</button>
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {selectedEvent && (
        <div className="fixed inset-0 z-50 bg-slate-900/50 flex items-center justify-center p-4">
          <div className="bg-white rounded-xl max-w-lg w-full p-5 shadow-xl space-y-3 text-xs">
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-bold">Audit Event Details — {selectedEvent.eventId}</h3>
              <button onClick={() => setSelectedEvent(null)}><X className="w-4 h-4" /></button>
            </div>
            <div className="grid grid-cols-2 gap-2 bg-slate-50 p-3 rounded-lg border">
              <div><span className="text-slate-500">Actor:</span> <strong>{selectedEvent.actor}</strong> ({selectedEvent.actorRole})</div>
              <div><span className="text-slate-500">Timestamp:</span> {formatDateTime(selectedEvent.createdAt)}</div>
              <div><span className="text-slate-500">Action:</span> {selectedEvent.eventType}</div>
              <div><span className="text-slate-500">Severity:</span> {selectedEvent.severity}</div>
            </div>
            <p className="text-slate-700">{selectedEvent.description}</p>
          </div>
        </div>
      )}
    </div>
  );
};
