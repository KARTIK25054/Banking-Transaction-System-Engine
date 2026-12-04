import React, { useEffect, useState } from 'react';
import { Bell, Database, Download, FileSpreadsheet, Globe, HardDrive, Lock, Mail, RefreshCw, ShieldCheck, Wrench } from 'lucide-react';
import { Link } from 'react-router-dom';
import { systemAdminApi } from '../../services/api';
import { formatDateTime, formatUptime, getHealthBadgeClass } from './sysAdminFormatters';

export const SysAdminMonitoringTab: React.FC = () => {
  const [snap, setSnap] = useState<any | null>(null);
  const load = async () => setSnap(await systemAdminApi.getMonitoring());
  useEffect(() => { load(); }, []);
  if (!snap) return <div className="bg-white border rounded-xl p-8 text-center text-xs text-slate-500">Reading Actuator telemetry...</div>;
  const h = snap.health || {};
  const m = snap.metrics || {};

  return (
    <div className="space-y-5">
      <div className="bg-white border rounded-xl p-4 shadow-sm flex items-center justify-between">
        <div>
          <h2 className="text-base font-bold text-slate-900">Real-Time System Monitoring & Background Jobs</h2>
          <p className="text-xs text-slate-500">Environment: {snap.environment} • Source: Spring Boot Actuator / Micrometer / PostgreSQL / NotificationOutbox</p>
        </div>
        <button onClick={load} className="px-3 py-1.5 text-xs font-semibold bg-slate-900 text-white rounded-lg"><RefreshCw className="w-3.5 h-3.5 inline mr-1" /> Refresh</button>
      </div>

      <div className="grid grid-cols-2 md:grid-cols-4 gap-4 text-xs">
        <div className="bg-white border rounded-xl p-4"><div className="text-slate-500">JVM CPU Usage</div><div className="text-lg font-bold mt-1">{m.cpuProcessPct ?? 'Unavailable'}%</div></div>
        <div className="bg-white border rounded-xl p-4"><div className="text-slate-500">JVM Heap Used / Max</div><div className="text-lg font-bold mt-1">{m.memoryUsedMb ?? '—'} / {m.memoryMaxMb ?? '—'} MB</div></div>
        <div className="bg-white border rounded-xl p-4"><div className="text-slate-500">PostgreSQL Version</div><div className="text-sm font-bold mt-1">{h.databaseVersion}</div></div>
        <div className="bg-white border rounded-xl p-4"><div className="text-slate-500">Uptime</div><div className="text-lg font-bold mt-1">{formatUptime(m.uptimeSeconds)}</div></div>
      </div>

      <div className="bg-white border rounded-xl shadow-sm overflow-x-auto">
        <div className="px-4 py-3 border-b font-bold text-sm text-slate-900">Background Outbox Worker Jobs (Pending: {h.backgroundJobsPending} • Failed: {h.backgroundJobsFailed})</div>
        <table className="min-w-full text-xs">
          <thead className="bg-slate-50 text-slate-600 uppercase"><tr><th className="px-3 py-2 text-left">ID</th><th className="px-3 py-2 text-left">Event Type</th><th className="px-3 py-2 text-left">Status</th><th className="px-3 py-2 text-center">Retries</th><th className="px-3 py-2 text-left">Created</th></tr></thead>
          <tbody className="divide-y divide-slate-100">
            {(snap.outboxRecent || []).map((o: any) => (
              <tr key={o.id}>
                <td className="px-3 py-2 font-mono">{o.id}</td><td className="px-3 py-2 font-semibold">{o.eventType}</td>
                <td className="px-3 py-2"><span className={`px-2 py-0.5 rounded border ${getHealthBadgeClass(o.status)}`}>{o.status}</span></td>
                <td className="px-3 py-2 text-center">{o.retryCount}</td><td className="px-3 py-2 text-slate-500">{formatDateTime(o.createdAt)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
};

export const SysAdminAuditTab: React.FC = () => {
  const [logs, setLogs] = useState<any[]>([]);
  const [module, setModule] = useState('ALL');
  const [severity, setSeverity] = useState('ALL');
  const [q, setQ] = useState('');

  const load = async () => {
    const res = await systemAdminApi.searchAuditLogs({ module, severity, q: q || undefined, page: 0, size: 40 });
    setLogs(res.content || []);
  };
  useEffect(() => { load(); }, [module, severity]);

  const exportCsv = async () => {
    const csv = await systemAdminApi.exportAuditCsv(module);
    const url = window.URL.createObjectURL(new Blob([csv], { type: 'text/csv;charset=utf-8;' }));
    const a = document.createElement('a');
    a.href = url;
    a.download = 'system-audit-report.csv';
    a.click();
    window.URL.revokeObjectURL(url);
  };

  return (
    <div className="space-y-4">
      <div className="bg-white border rounded-xl p-4 shadow-sm flex flex-wrap items-center justify-between gap-2">
        <div>
          <h2 className="text-base font-bold text-slate-900">Immutable System Audit Trail</h2>
          <p className="text-xs text-slate-500">Append-only audit records protected from editing or deletion across all technical administration modules.</p>
        </div>
        <div className="flex flex-wrap gap-2 text-xs">
          <input value={q} onChange={(e) => setQ(e.target.value)} onKeyDown={(e) => e.key === 'Enter' && load()} placeholder="Search action, target, reason..." className="border rounded-lg px-2.5 py-1.5" />
          <select value={module} onChange={(e) => setModule(e.target.value)} className="border rounded-lg px-2 py-1.5">
            <option value="ALL">All Modules</option><option value="USER_MANAGEMENT">USER_MANAGEMENT</option><option value="ROLE_MANAGEMENT">ROLE_MANAGEMENT</option><option value="CONFIGURATION">CONFIGURATION</option><option value="SECURITY">SECURITY</option><option value="BRANCH_ADMIN">BRANCH_ADMIN</option><option value="BACKUP">BACKUP</option>
          </select>
          <select value={severity} onChange={(e) => setSeverity(e.target.value)} className="border rounded-lg px-2 py-1.5">
            <option value="ALL">All Severities</option><option value="INFO">INFO</option><option value="HIGH">HIGH</option><option value="CRITICAL">CRITICAL</option>
          </select>
          <button onClick={load} className="px-3 py-1.5 bg-slate-900 text-white rounded-lg font-semibold">Filter</button>
          <button onClick={exportCsv} className="px-3 py-1.5 bg-emerald-700 text-white rounded-lg font-semibold"><Download className="w-3.5 h-3.5 inline mr-1" /> Export CSV</button>
        </div>
      </div>

      <div className="bg-white border rounded-xl shadow-sm overflow-x-auto">
        <table className="min-w-full text-xs">
          <thead className="bg-slate-50 text-slate-600 uppercase"><tr><th className="px-3 py-2 text-left">Audit ID</th><th className="px-3 py-2 text-left">Actor</th><th className="px-3 py-2 text-left">Action</th><th className="px-3 py-2 text-left">Resource</th><th className="px-3 py-2 text-left">Before → After</th><th className="px-3 py-2 text-left">Timestamp</th></tr></thead>
          <tbody className="divide-y divide-slate-100">
            {logs.map((l) => (
              <tr key={l.auditId}>
                <td className="px-3 py-2 font-mono">{l.auditId}</td>
                <td className="px-3 py-2 font-semibold">{l.actorUsername}</td>
                <td className="px-3 py-2 font-semibold text-blue-800">{l.actionType}</td>
                <td className="px-3 py-2 font-mono">{l.resourceType}:{l.resourceId || '—'}</td>
                <td className="px-3 py-2 text-slate-600 max-w-xs truncate">{l.previousValue ? `${l.previousValue} → ` : ''}{l.newValue || l.reason}</td>
                <td className="px-3 py-2 text-slate-500">{formatDateTime(l.createdAt)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
};

export const SysAdminIntegrationsTab: React.FC = () => {
  const [list, setList] = useState<any[]>([]);
  const [msg, setMsg] = useState<string | null>(null);
  const load = async () => setList((await systemAdminApi.listIntegrations()) || []);
  useEffect(() => { load(); }, []);

  const probe = async (code: string) => {
    const updated = await systemAdminApi.probeIntegration(code);
    setMsg(`Probed ${code}: status=${updated.healthStatus} (${updated.latencyMs}ms)`);
    await load();
  };

  return (
    <div className="space-y-4">
      <div className="bg-white border rounded-xl p-4 shadow-sm">
        <h2 className="text-base font-bold text-slate-900 flex items-center gap-2"><Globe className="w-4 h-4 text-blue-700" /> Integrations & API Gateway Registry</h2>
        <p className="text-xs text-slate-500">All credentials & API secrets are stored exclusively in host environment variables and masked in this view.</p>
      </div>
      {msg && <div className="bg-emerald-50 border border-emerald-200 text-emerald-800 px-4 py-2 rounded-lg text-xs">{msg}</div>}
      <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
        {list.map((i) => (
          <div key={i.integrationCode} className="bg-white border rounded-xl p-4 shadow-sm text-xs space-y-2">
            <div className="flex justify-between items-start">
              <div><div className="font-bold text-sm text-slate-900">{i.serviceName}</div><div className="font-mono text-slate-500">{i.integrationCode} ({i.integrationType})</div></div>
              <span className={`px-2 py-0.5 rounded border font-semibold ${getHealthBadgeClass(i.healthStatus)}`}>{i.healthStatus}</span>
            </div>
            <div className="bg-slate-50 rounded p-2 font-mono text-[11px] space-y-0.5">
              <div>Endpoint: {i.endpointUrl}</div>
              <div>Secret Ref: <span className="text-amber-800">{i.secretMaskedRef}</span></div>
            </div>
            <div className="flex justify-between items-center pt-1">
              <span className="text-slate-500">Last Check: {formatDateTime(i.lastCheckedAt)} ({i.latencyMs ?? 0}ms)</span>
              <button onClick={() => probe(i.integrationCode)} className="px-3 py-1 bg-slate-900 text-white rounded font-semibold">Probe Health</button>
            </div>
          </div>
        ))}
      </div>
    </div>
  );
};

export const SysAdminNotificationsMaintenanceTab: React.FC<{ mode?: 'notifications' | 'maintenance' }> = ({ mode = 'notifications' }) => {
  const [ws, setWs] = useState<any | null>(null);
  const [ann, setAnn] = useState({ title: '', message: '', severity: 'INFO', targetAudience: 'ALL_USERS' });
  const [msg, setMsg] = useState<string | null>(null);
  const load = async () => setWs(await systemAdminApi.getNotificationsWorkspace());
  useEffect(() => { load(); }, []);

  const publish = async (e: React.FormEvent) => {
    e.preventDefault();
    const res = await systemAdminApi.publishAnnouncement(ann);
    setMsg(`Published announcement ${res.announcementId} to ${res.recipientCount} active users`);
    setAnn({ title: '', message: '', severity: 'INFO', targetAudience: 'ALL_USERS' });
    await load();
  };

  return (
    <div className="space-y-5">
      <div className="bg-white border rounded-xl p-4 shadow-sm">
        <h2 className="text-base font-bold text-slate-900 flex items-center gap-2">
          {mode === 'maintenance' ? <Wrench className="w-4 h-4 text-amber-700" /> : <Bell className="w-4 h-4 text-blue-700" />}
          {mode === 'maintenance' ? 'Maintenance Windows, Versions & Announcements' : 'Notification Templates & System Announcements'}
        </h2>
        <p className="text-xs text-slate-500">Version: Core Engine 1.0.0-SNAPSHOT • Broadcast operational notices cleanly without unrestricted shell access.</p>
      </div>
      {msg && <div className="bg-emerald-50 border border-emerald-200 text-emerald-800 px-4 py-2 rounded-lg text-xs">{msg}</div>}
      <form onSubmit={publish} className="bg-white border rounded-xl p-4 shadow-sm space-y-3 text-xs">
        <h3 className="font-bold text-slate-900 flex items-center gap-1.5"><Mail className="w-4 h-4 text-blue-600" /> Publish System Announcement</h3>
        <div className="grid grid-cols-1 md:grid-cols-3 gap-2">
          <input required value={ann.title} onChange={(e) => setAnn({ ...ann, title: e.target.value })} placeholder="Announcement title..." className="border rounded-lg px-2.5 py-1.5 md:col-span-2" />
          <select value={ann.targetAudience} onChange={(e) => setAnn({ ...ann, targetAudience: e.target.value })} className="border rounded-lg px-2.5 py-1.5">
            <option value="ALL_USERS">All Active Users</option><option value="TELLER">Tellers</option><option value="BRANCH_MANAGER">Branch Managers</option><option value="RISK_ANALYST">Risk Analysts</option>
          </select>
        </div>
        <textarea required value={ann.message} onChange={(e) => setAnn({ ...ann, message: e.target.value })} rows={2} placeholder="Broadcast message..." className="w-full border rounded-lg px-2.5 py-2" />
        <button type="submit" className="px-4 py-1.5 bg-blue-600 text-white font-semibold rounded-lg">Broadcast Notification</button>
      </form>
      <div className="bg-white border rounded-xl p-4 shadow-sm space-y-2 text-xs">
        <h3 className="font-bold text-slate-900">Notification Templates ({ws?.templates?.length || 0})</h3>
        {(ws?.templates || []).map((t: any) => (
          <div key={t.templateCode} className="border rounded-lg p-3 bg-slate-50">
            <div className="flex justify-between font-semibold"><span>{t.templateCode} ({t.channel})</span><span>{t.enabled ? 'ENABLED' : 'DISABLED'}</span></div>
            <div className="text-slate-600 mt-1">Subject: {t.subject}</div>
          </div>
        ))}
      </div>
    </div>
  );
};

export const SysAdminBackupsTab: React.FC = () => {
  const [ws, setWs] = useState<any | null>(null);
  const [msg, setMsg] = useState<{ type: 'ok' | 'err'; text: string } | null>(null);
  const load = async () => setWs(await systemAdminApi.getBackupsWorkspace());
  useEffect(() => { load(); }, []);

  const trigger = async () => {
    const bkp = await systemAdminApi.initiateBackup('POSTGRES_LOGICAL_DUMP');
    setMsg({
      type: bkp.status === 'COMPLETED' ? 'ok' : 'err',
      text: `Backup ${bkp.backupId}: status=${bkp.status}${bkp.errorMessage ? ` — ${bkp.errorMessage}` : ''}`,
    });
    await load();
  };

  const decideRec = async (ref: string, decision: 'APPROVED' | 'REJECTED') => {
    const pw = window.prompt(`Primary System Admin password to ${decision} recovery ${ref}:`) || '';
    try {
      await systemAdminApi.decideRecoveryRequest(ref, { decision, reviewNotes: `${decision} via DR Console`, reauthPassword: pw });
      setMsg({ type: 'ok', text: `Recovery ${ref} -> ${decision}` });
      await load();
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Recovery decision failed' });
    }
  };

  return (
    <div className="space-y-4">
      <div className="bg-white border rounded-xl p-4 shadow-sm flex flex-col md:flex-row md:items-center md:justify-between gap-3">
        <div>
          <h2 className="text-base font-bold text-slate-900 flex items-center gap-2"><HardDrive className="w-4 h-4 text-slate-800" /> Database Backup & Disaster Recovery</h2>
          <p className="text-xs text-slate-500">Executes backups only through configured host `pg_dump` runner (`BANKING_BACKUP_ENABLED`). Unconfigured nodes explicitly report `NOT_CONFIGURED`.</p>
        </div>
        <button onClick={trigger} className="px-3 py-2 text-xs font-semibold bg-slate-900 text-white rounded-lg"><Database className="w-3.5 h-3.5 inline mr-1" /> Trigger Authorized Backup</button>
      </div>
      {msg && <div className={`px-4 py-2 rounded-lg text-xs border ${msg.type === 'ok' ? 'bg-emerald-50 border-emerald-200 text-emerald-800' : 'bg-amber-50 border-amber-200 text-amber-800'}`}>{msg.text}</div>}
      <div className="bg-white border rounded-xl shadow-sm overflow-x-auto">
        <table className="min-w-full text-xs">
          <thead className="bg-slate-50 text-slate-600 uppercase"><tr><th className="px-3 py-2 text-left">Backup ID</th><th className="px-3 py-2 text-left">Status</th><th className="px-3 py-2 text-left">SHA-256</th><th className="px-3 py-2 text-left">Diagnostics</th><th className="px-3 py-2 text-left">Started</th></tr></thead>
          <tbody className="divide-y divide-slate-100">
            {(ws?.backups || []).length === 0 ? (
              <tr><td colSpan={5} className="px-4 py-6 text-center text-slate-500">No backup runs recorded yet.</td></tr>
            ) : (
              ws.backups.map((b: any) => (
                <tr key={b.backupId}>
                  <td className="px-3 py-2 font-mono font-bold">{b.backupId}</td>
                  <td className="px-3 py-2"><span className={`px-2 py-0.5 rounded border font-semibold ${getHealthBadgeClass(b.status)}`}>{b.status}</span></td>
                  <td className="px-3 py-2 font-mono text-[10px]">{b.checksumSha256 || '—'}</td>
                  <td className="px-3 py-2 text-slate-600 max-w-md">{b.errorMessage || b.storageLocation}</td>
                  <td className="px-3 py-2 text-slate-500">{formatDateTime(b.startedAt)}</td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>
      {(ws?.recoveryRequests || []).length > 0 && (
        <div className="bg-white border rounded-xl p-4 shadow-sm space-y-2 text-xs">
          <h3 className="font-bold">Recovery Requests</h3>
          {ws.recoveryRequests.map((rr: any) => (
            <div key={rr.requestRef} className="flex justify-between items-center border rounded p-2">
              <div><strong>{rr.requestRef}</strong> • Backup {rr.backupId} → {rr.targetEnvironment} • {rr.status}</div>
              {rr.status === 'PENDING_APPROVAL' && (
                <div className="space-x-1">
                  <button onClick={() => decideRec(rr.requestRef, 'APPROVED')} className="px-2 py-1 bg-emerald-600 text-white rounded">Approve</button>
                  <button onClick={() => decideRec(rr.requestRef, 'REJECTED')} className="px-2 py-1 bg-red-600 text-white rounded">Reject</button>
                </div>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  );
};

export const SysAdminReportsTab: React.FC = () => {
  const [type, setType] = useState('SYSTEM_USAGE');
  const [report, setReport] = useState<any | null>(null);
  const load = async () => setReport(await systemAdminApi.getReport(type));
  useEffect(() => { load(); }, [type]);
  return (
    <div className="space-y-4">
      <div className="bg-white border rounded-xl p-4 shadow-sm flex items-center justify-between">
        <h2 className="text-base font-bold flex items-center gap-2"><FileSpreadsheet className="w-4 h-4 text-emerald-700" /> System & Operational Reports</h2>
        <select value={type} onChange={(e) => setType(e.target.value)} className="border rounded-lg px-2.5 py-1.5 text-xs">
          <option value="SYSTEM_USAGE">System Usage Report</option><option value="USER_ACTIVITY">User Activity Report</option><option value="SECURITY">Security Report</option><option value="API_PERFORMANCE">API Performance Report</option><option value="SYSTEM_HEALTH">System Health Report</option>
        </select>
      </div>
      {report && (
        <div className="grid grid-cols-2 md:grid-cols-4 gap-4">
          {Object.entries(report.summary || {}).map(([k, v]) => (
            <div key={k} className="bg-white border rounded-xl p-4 shadow-sm"><div className="text-[11px] text-slate-500 uppercase">{k}</div><div className="text-xl font-bold mt-1">{String(v)}</div></div>
          ))}
        </div>
      )}
    </div>
  );
};

export const SysAdminProfileTab: React.FC<{ profile: any | null }> = ({ profile }) => {
  if (!profile) return null;
  return (
    <div className="bg-white border rounded-xl p-6 shadow-sm space-y-4 text-xs">
      <div className="flex flex-wrap justify-between items-center gap-3 border-b pb-4">
        <div className="flex items-center gap-3">
          <div className="w-11 h-11 rounded-xl bg-slate-900 text-white flex items-center justify-center"><ShieldCheck className="w-5 h-5" /></div>
          <div>
            <h2 className="text-base font-bold text-slate-900">{profile.username} — System Administrator Profile</h2>
            <p className="text-slate-500">Admin ID: {profile.adminId} • Employee ID: {profile.employeeId} • Tier: {profile.adminTier}</p>
          </div>
        </div>
        <Link to="/security" className="px-4 py-2 bg-slate-900 text-white font-semibold rounded-lg">Manage MFA, Password & Devices →</Link>
      </div>
      <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
        <div className="bg-slate-50 border rounded-lg p-3"><div className="text-slate-500">Financial Transactions</div><div className="font-bold text-red-700 mt-1"><Lock className="w-3.5 h-3.5 inline mr-1" />Strictly Prohibited</div></div>
        <div className="bg-slate-50 border rounded-lg p-3"><div className="text-slate-500">Privileged Authority</div><div className="font-bold mt-1">{profile.primaryAdmin ? 'Primary System Admin' : 'Delegated System Admin'}</div></div>
        <div className="bg-slate-50 border rounded-lg p-3"><div className="text-slate-500">Step-Up MFA Enforcement</div><div className="font-bold text-emerald-700 mt-1">{profile.mfaEnforced ? 'ACTIVE' : 'OPTIONAL'}</div></div>
      </div>
    </div>
  );
};
