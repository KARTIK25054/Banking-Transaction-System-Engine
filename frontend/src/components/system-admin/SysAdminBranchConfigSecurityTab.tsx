import React, { useEffect, useState } from 'react';
import { Building2, Check, Lock, Plus, RefreshCw, RotateCcw, ShieldAlert, Sliders, X } from 'lucide-react';
import { systemAdminApi } from '../../services/api';
import { formatDateTime, getHealthBadgeClass } from './sysAdminFormatters';

export const SysAdminBranchesTab: React.FC = () => {
  const [branches, setBranches] = useState<any[]>([]);
  const [showCreate, setShowCreate] = useState(false);
  const [editBranch, setEditBranch] = useState<any | null>(null);
  const [form, setForm] = useState({ branchCode: '', branchName: '', city: '', ifscCode: '', operatingHours: 'Mon-Fri 09:30 - 16:30', operationalStatus: 'OPEN', reason: '' });
  const [msg, setMsg] = useState<{ type: 'ok' | 'err'; text: string } | null>(null);

  const load = async () => {
    const res = await systemAdminApi.listBranches();
    setBranches(res || []);
  };

  useEffect(() => {
    load();
  }, []);

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      if (editBranch) {
        await systemAdminApi.updateBranch(editBranch.branchCode, form);
        setMsg({ type: 'ok', text: `Branch ${editBranch.branchCode} technical settings updated` });
      } else {
        await systemAdminApi.createBranch(form);
        setMsg({ type: 'ok', text: `Branch ${form.branchName} provisioned` });
      }
      setShowCreate(false);
      setEditBranch(null);
      await load();
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Branch update failed' });
    }
  };

  const toggleStatus = async (branch: any) => {
    const nextActive = branch.status !== 'ACTIVE';
    const reason = window.prompt(`Reason to ${nextActive ? 'ACTIVATE' : 'DEACTIVATE'} branch ${branch.branchCode}:`);
    if (!reason) return;
    await systemAdminApi.toggleBranchStatus(branch.branchCode, nextActive, reason);
    setMsg({ type: 'ok', text: `Branch ${branch.branchCode} access updated` });
    await load();
  };

  return (
    <div className="space-y-4">
      <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm flex flex-col md:flex-row md:items-center md:justify-between gap-3">
        <div>
          <h2 className="text-base font-bold text-slate-900 flex items-center gap-2"><Building2 className="w-4 h-4 text-blue-700" /> Branch Technical Administration</h2>
          <p className="text-xs text-slate-500">Provision branch records, operating schedules, and technical access status. Financial cash vaults & transaction approvals stay isolated.</p>
        </div>
        <button
          onClick={() => {
            setEditBranch(null);
            setForm({ branchCode: '', branchName: '', city: '', ifscCode: '', operatingHours: 'Mon-Fri 09:30 - 16:30', operationalStatus: 'OPEN', reason: '' });
            setShowCreate(true);
          }}
          className="inline-flex items-center gap-1.5 px-3 py-2 text-xs font-semibold bg-blue-600 text-white rounded-lg"
        >
          <Plus className="w-3.5 h-3.5" /> Add Branch
        </button>
      </div>

      {msg && (
        <div className={`px-4 py-2 rounded-lg text-xs border ${msg.type === 'ok' ? 'bg-emerald-50 border-emerald-200 text-emerald-800' : 'bg-red-50 border-red-200 text-red-800'}`}>
          {msg.text}
        </div>
      )}

      <div className="bg-white border border-slate-200 rounded-xl shadow-sm overflow-x-auto">
        <table className="min-w-full text-xs">
          <thead className="bg-slate-50 text-slate-600 uppercase">
            <tr>
              <th className="px-3 py-2.5 text-left">Code / IFSC</th>
              <th className="px-3 py-2.5 text-left">Branch Name & City</th>
              <th className="px-3 py-2.5 text-left">Operating Hours</th>
              <th className="px-3 py-2.5 text-left">Status</th>
              <th className="px-3 py-2.5 text-center">Assigned Staff</th>
              <th className="px-3 py-2.5 text-right">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {branches.map((b) => (
              <tr key={b.branchCode} className="hover:bg-slate-50">
                <td className="px-3 py-2.5 font-mono font-bold text-slate-900">
                  <div>{b.branchCode}</div>
                  <div className="text-[11px] font-normal text-slate-500">{b.ifscCode}</div>
                </td>
                <td className="px-3 py-2.5">
                  <div className="font-semibold">{b.branchName}</div>
                  <div className="text-slate-500">{b.city}</div>
                </td>
                <td className="px-3 py-2.5 text-slate-600">{b.operatingHours}</td>
                <td className="px-3 py-2.5">
                  <span className={`px-2 py-0.5 rounded border font-semibold ${getHealthBadgeClass(b.status)}`}>
                    {b.status} ({b.operationalStatus})
                  </span>
                </td>
                <td className="px-3 py-2.5 text-center">
                  <div className="font-bold">{b.assignedEmployees} total</div>
                  <div className="text-[10px] text-slate-400">
                    T:{b.tellers} • LO:{b.loanOfficers} • M:{b.managers} • RA:{b.riskAnalysts}
                  </div>
                </td>
                <td className="px-3 py-2.5 text-right space-x-1 whitespace-nowrap">
                  <button
                    onClick={() => {
                      setEditBranch(b);
                      setForm({ branchCode: b.branchCode, branchName: b.branchName, city: b.city, ifscCode: b.ifscCode, operatingHours: b.operatingHours, operationalStatus: b.operationalStatus, reason: '' });
                      setShowCreate(true);
                    }}
                    className="px-2 py-1 border rounded text-slate-700 hover:bg-slate-100"
                  >
                    Configure
                  </button>
                  <button
                    onClick={() => toggleStatus(b)}
                    className={`px-2 py-1 rounded text-white font-semibold ${b.status === 'ACTIVE' ? 'bg-red-600' : 'bg-emerald-600'}`}
                  >
                    {b.status === 'ACTIVE' ? 'Deactivate' : 'Activate'}
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {showCreate && (
        <div className="fixed inset-0 z-50 bg-slate-900/50 flex items-center justify-center p-4">
          <form onSubmit={handleSave} className="bg-white rounded-xl max-w-md w-full p-5 shadow-xl space-y-3 text-xs">
            <div className="flex justify-between items-center"><h3 className="text-sm font-bold">{editBranch ? `Configure ${editBranch.branchCode}` : 'Provision New Branch'}</h3><button type="button" onClick={() => setShowCreate(false)}><X className="w-4 h-4" /></button></div>
            {!editBranch && <input value={form.branchCode} onChange={(e) => setForm({ ...form, branchCode: e.target.value })} placeholder="Branch code (e.g. BR003)..." className="w-full border rounded-lg px-2.5 py-1.5" />}
            <input required value={form.branchName} onChange={(e) => setForm({ ...form, branchName: e.target.value })} placeholder="Branch name..." className="w-full border rounded-lg px-2.5 py-1.5" />
            <div className="grid grid-cols-2 gap-2">
              <input required value={form.city} onChange={(e) => setForm({ ...form, city: e.target.value })} placeholder="City..." className="border rounded-lg px-2.5 py-1.5" />
              <input required value={form.ifscCode} onChange={(e) => setForm({ ...form, ifscCode: e.target.value })} placeholder="IFSC code..." className="border rounded-lg px-2.5 py-1.5" />
            </div>
            <input required value={form.operatingHours} onChange={(e) => setForm({ ...form, operatingHours: e.target.value })} placeholder="Operating hours..." className="w-full border rounded-lg px-2.5 py-1.5" />
            <input required minLength={5} value={form.reason} onChange={(e) => setForm({ ...form, reason: e.target.value })} placeholder="Audit reason..." className="w-full border rounded-lg px-2.5 py-1.5" />
            <div className="flex justify-end gap-2"><button type="button" onClick={() => setShowCreate(false)} className="px-3 py-1.5 border rounded-lg">Cancel</button><button type="submit" className="px-4 py-1.5 bg-blue-600 text-white font-semibold rounded-lg">Save Branch</button></div>
          </form>
        </div>
      )}
    </div>
  );
};

export const SysAdminConfigTab: React.FC<{ presetCategory?: string }> = ({ presetCategory }) => {
  const [configs, setConfigs] = useState<any[]>([]);
  const [requests, setRequests] = useState<any[]>([]);
  const [category, setCategory] = useState(presetCategory || 'ALL');
  const [editCfg, setEditCfg] = useState<any | null>(null);
  const [proposedValue, setProposedValue] = useState('');
  const [reason, setReason] = useState('');
  const [reauthPw, setReauthPw] = useState('');
  const [msg, setMsg] = useState<{ type: 'ok' | 'err'; text: string } | null>(null);

  useEffect(() => {
    if (presetCategory) setCategory(presetCategory);
  }, [presetCategory]);

  const load = async () => {
    const res = await systemAdminApi.listConfigs(category);
    setConfigs(res.configurations || []);
    setRequests(res.changeRequests || []);
  };

  useEffect(() => {
    load();
  }, [category]);

  const handleUpdate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!editCfg) return;
    try {
      const res = await systemAdminApi.updateConfig(editCfg.configKey, {
        proposedValue,
        reason,
        reauthPassword: reauthPw || undefined,
      });
      setEditCfg(null);
      setReason('');
      setReauthPw('');
      setMsg({
        type: 'ok',
        text: res.status === 'PENDING_APPROVAL'
          ? `Sensitive change ${res.requestRef} queued for Primary Admin approval`
          : `Configuration ${editCfg.configKey} updated cleanly`,
      });
      await load();
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Configuration update rejected' });
    }
  };

  const handleRollback = async (cfg: any) => {
    const pw = cfg.sensitive || cfg.requiresApproval ? window.prompt('Enter Primary System Admin password to rollback:') || '' : '';
    try {
      await systemAdminApi.rollbackConfig(cfg.configKey, { reason: 'Administrator rollback to previous value', reauthPassword: pw });
      setMsg({ type: 'ok', text: `Rolled back ${cfg.configKey}` });
      await load();
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Rollback failed' });
    }
  };

  const decideChange = async (requestRef: string, decision: 'APPROVED' | 'REJECTED') => {
    const pw = window.prompt(`Enter Primary System Admin password to ${decision} ${requestRef}:`) || '';
    try {
      await systemAdminApi.decideConfigChange(requestRef, { decision, reviewNotes: `${decision} via Config Governance`, reauthPassword: pw });
      setMsg({ type: 'ok', text: `Config request ${requestRef} -> ${decision}` });
      await load();
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Decision failed' });
    }
  };

  return (
    <div className="space-y-5">
      <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm flex flex-col md:flex-row md:items-center md:justify-between gap-3">
        <div>
          <h2 className="text-base font-bold text-slate-900 flex items-center gap-2"><Sliders className="w-4 h-4 text-blue-700" /> System Configuration & Policy Engine</h2>
          <p className="text-xs text-slate-500">All updates are validated, before/after audited, and support rollback. Sensitive/weakening changes enforce step-up reauth & Maker-Checker.</p>
        </div>
        <select value={category} onChange={(e) => setCategory(e.target.value)} className="border rounded-lg px-3 py-1.5 text-xs">
          <option value="ALL">All Categories</option>
          <option value="GENERAL">General</option>
          <option value="SECURITY">Security</option>
          <option value="SESSION">Session</option>
          <option value="MFA">MFA</option>
          <option value="NOTIFICATION">Notification</option>
          <option value="API">API</option>
          <option value="REGIONAL">Regional</option>
          <option value="FEATURE_FLAG">Feature Flags</option>
          <option value="MAINTENANCE">Maintenance</option>
        </select>
      </div>

      {msg && <div className={`px-4 py-2 rounded-lg text-xs border ${msg.type === 'ok' ? 'bg-emerald-50 border-emerald-200 text-emerald-800' : 'bg-red-50 border-red-200 text-red-800'}`}>{msg.text}</div>}

      <div className="bg-white border border-slate-200 rounded-xl shadow-sm overflow-x-auto">
        <table className="min-w-full text-xs">
          <thead className="bg-slate-50 text-slate-600 uppercase">
            <tr>
              <th className="px-3 py-2.5 text-left">Key / Category</th>
              <th className="px-3 py-2.5 text-left">Current Value</th>
              <th className="px-3 py-2.5 text-left">Previous Value</th>
              <th className="px-3 py-2.5 text-left">Controls</th>
              <th className="px-3 py-2.5 text-right">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {configs.map((c) => (
              <tr key={c.configKey} className="hover:bg-slate-50">
                <td className="px-3 py-2.5">
                  <div className="font-mono font-bold text-slate-900">{c.configKey}</div>
                  <div className="text-[11px] text-slate-500">{c.category} • {c.displayName}</div>
                </td>
                <td className="px-3 py-2.5 font-mono font-semibold text-blue-800">{c.currentValue}</td>
                <td className="px-3 py-2.5 font-mono text-slate-400">{c.previousValue || '—'}</td>
                <td className="px-3 py-2.5 space-x-1">
                  {c.sensitive && <span className="px-1.5 py-0.5 text-[10px] rounded bg-amber-50 border border-amber-200 text-amber-800">SENSITIVE</span>}
                  {c.requiresApproval && <span className="px-1.5 py-0.5 text-[10px] rounded bg-red-50 border border-red-200 text-red-800">REAUTH</span>}
                </td>
                <td className="px-3 py-2.5 text-right space-x-1 whitespace-nowrap">
                  {c.editable && (
                    <button
                      onClick={() => {
                        setEditCfg(c);
                        setProposedValue(c.currentValue);
                      }}
                      className="px-2.5 py-1 rounded bg-slate-900 text-white font-semibold"
                    >
                      Edit
                    </button>
                  )}
                  {c.editable && c.previousValue && c.previousValue !== c.currentValue && (
                    <button onClick={() => handleRollback(c)} className="px-2 py-1 rounded border text-slate-700 hover:bg-slate-100">
                      <RotateCcw className="w-3 h-3 inline" /> Rollback
                    </button>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {requests.length > 0 && (
        <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm space-y-2 text-xs">
          <h3 className="font-bold text-slate-900">Configuration Change Requests</h3>
          {requests.map((r) => (
            <div key={r.requestRef} className="flex flex-wrap items-center justify-between border rounded-lg p-2.5">
              <div>
                <strong>{r.requestRef}</strong> • <span className="font-mono">{r.configKey}</span>: <span className="line-through text-slate-400">{r.previousValue}</span> → <strong className="text-blue-700">{r.proposedValue}</strong> (by {r.requestedBy}) • {r.status}
              </div>
              {r.status === 'PENDING_APPROVAL' && (
                <div className="space-x-1">
                  <button onClick={() => decideChange(r.requestRef, 'APPROVED')} className="px-2 py-1 bg-emerald-600 text-white rounded font-semibold"><Check className="w-3 h-3 inline" /> Approve</button>
                  <button onClick={() => decideChange(r.requestRef, 'REJECTED')} className="px-2 py-1 bg-red-600 text-white rounded font-semibold">Reject</button>
                </div>
              )}
            </div>
          ))}
        </div>
      )}

      {editCfg && (
        <div className="fixed inset-0 z-50 bg-slate-900/50 flex items-center justify-center p-4">
          <form onSubmit={handleUpdate} className="bg-white rounded-xl max-w-md w-full p-5 shadow-xl space-y-3 text-xs">
            <div className="flex justify-between items-center"><h3 className="text-sm font-bold">Modify {editCfg.configKey}</h3><button type="button" onClick={() => setEditCfg(null)}><X className="w-4 h-4" /></button></div>
            <div className="bg-slate-50 border rounded p-2">Current Value: <strong className="font-mono">{editCfg.currentValue}</strong></div>
            <input required value={proposedValue} onChange={(e) => setProposedValue(e.target.value)} placeholder="Proposed value..." className="w-full border rounded-lg px-2.5 py-1.5 font-mono" />
            <textarea required minLength={5} value={reason} onChange={(e) => setReason(e.target.value)} rows={2} placeholder="Audit justification..." className="w-full border rounded-lg px-2.5 py-2" />
            {(editCfg.sensitive || editCfg.requiresApproval) && (
              <input required type="password" value={reauthPw} onChange={(e) => setReauthPw(e.target.value)} placeholder="Step-up password required for sensitive policy..." className="w-full border border-red-300 rounded-lg px-2.5 py-1.5" />
            )}
            <div className="flex justify-end gap-2"><button type="button" onClick={() => setEditCfg(null)} className="px-3 py-1.5 border rounded-lg">Cancel</button><button type="submit" className="px-4 py-1.5 bg-blue-600 text-white font-semibold rounded-lg">Apply / Propose</button></div>
          </form>
        </div>
      )}
    </div>
  );
};

export const SysAdminSecurityTab: React.FC<{ focus?: 'security' | 'sessions' | 'incidents' }> = ({ focus = 'security' }) => {
  const [sec, setSec] = useState<any | null>(null);
  const [sessions, setSessions] = useState<any[]>([]);
  const [showIncidentModal, setShowIncidentModal] = useState(false);
  const [incForm, setIncForm] = useState({ title: '', category: 'UNAUTHORIZED_ACCESS', severity: 'HIGH', affectedUsername: '', description: '' });
  const [msg, setMsg] = useState<string | null>(null);

  const load = async () => {
    const [secData, sessData] = await Promise.all([systemAdminApi.getSecurityOverview(), systemAdminApi.listSessions(0, 30)]);
    setSec(secData);
    setSessions(sessData.content || []);
  };

  useEffect(() => {
    load();
  }, []);

  const revoke = async (sessionId: string) => {
    const reason = window.prompt('Audit reason for revoking session:') || 'Forced administrative termination';
    await systemAdminApi.revokeSession(sessionId, reason);
    setMsg(`Session ${sessionId} terminated immediately`);
    await load();
  };

  const handleCreateIncident = async (e: React.FormEvent) => {
    e.preventDefault();
    await systemAdminApi.createIncident(incForm);
    setShowIncidentModal(false);
    setIncForm({ title: '', category: 'UNAUTHORIZED_ACCESS', severity: 'HIGH', affectedUsername: '', description: '' });
    setMsg('Security incident logged');
    await load();
  };

  const transitionIncident = async (incidentId: string, nextStatus: string) => {
    await systemAdminApi.updateIncident(incidentId, { status: nextStatus, resolutionNotes: `Transitioned to ${nextStatus} via SOC Console` });
    setMsg(`Incident ${incidentId} -> ${nextStatus}`);
    await load();
  };

  if (!sec) return <div className="bg-white border rounded-xl p-8 text-center text-xs text-slate-500">Loading security controls...</div>;

  return (
    <div className="space-y-5">
      <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm flex items-center justify-between">
        <div>
          <h2 className="text-base font-bold text-slate-900 flex items-center gap-2"><ShieldAlert className="w-4 h-4 text-red-700" /> Security, Sessions & Incident Operations</h2>
          <p className="text-xs text-slate-500">Inspect failed authentication telemetry, active JWT sessions, locked accounts, and security incidents.</p>
        </div>
        <div className="flex gap-2">
          <button onClick={() => setShowIncidentModal(true)} className="px-3 py-1.5 text-xs font-semibold bg-red-600 text-white rounded-lg">Log Security Incident</button>
          <button onClick={load} className="px-3 py-1.5 text-xs border rounded-lg"><RefreshCw className="w-3.5 h-3.5 inline" /></button>
        </div>
      </div>

      {msg && <div className="bg-emerald-50 border border-emerald-200 text-emerald-800 px-4 py-2 rounded-lg text-xs">{msg}</div>}

      {/* Sessions */}
      {(focus === 'sessions' || focus === 'security') && (
        <div className="bg-white border border-slate-200 rounded-xl shadow-sm overflow-x-auto">
          <div className="px-4 py-3 border-b font-bold text-sm text-slate-900">Active & Recent JWT Sessions</div>
          <table className="min-w-full text-xs">
            <thead className="bg-slate-50 text-slate-600 uppercase">
              <tr><th className="px-3 py-2 text-left">Session ID</th><th className="px-3 py-2 text-left">Username</th><th className="px-3 py-2 text-left">IP Address</th><th className="px-3 py-2 text-left">Issued</th><th className="px-3 py-2 text-left">Status</th><th className="px-3 py-2 text-right">Action</th></tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {sessions.map((s) => (
                <tr key={s.sessionId}>
                  <td className="px-3 py-2 font-mono">{s.sessionId.slice(0, 14)}...</td>
                  <td className="px-3 py-2 font-semibold">{s.username}</td>
                  <td className="px-3 py-2">{s.ipAddress}</td>
                  <td className="px-3 py-2 text-slate-500">{formatDateTime(s.issuedAt)}</td>
                  <td className="px-3 py-2"><span className={`px-2 py-0.5 rounded border font-semibold ${getHealthBadgeClass(s.status)}`}>{s.status}</span></td>
                  <td className="px-3 py-2 text-right">
                    {s.status === 'ACTIVE' && (
                      <button onClick={() => revoke(s.sessionId)} className="px-2 py-1 rounded bg-red-600 text-white font-semibold">
                        <Lock className="w-3 h-3 inline" /> Revoke JWT
                      </button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {/* Security Incidents */}
      <div className="bg-white border border-slate-200 rounded-xl shadow-sm overflow-x-auto">
        <div className="px-4 py-3 border-b font-bold text-sm text-slate-900">Security Incidents ({sec.incidents?.length || 0})</div>
        <table className="min-w-full text-xs">
          <thead className="bg-slate-50 text-slate-600 uppercase">
            <tr><th className="px-3 py-2 text-left">Incident ID</th><th className="px-3 py-2 text-left">Title / Category</th><th className="px-3 py-2 text-left">Severity</th><th className="px-3 py-2 text-left">Status</th><th className="px-3 py-2 text-right">Workflow</th></tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {(sec.incidents || []).length === 0 ? (
              <tr><td colSpan={5} className="px-4 py-6 text-center text-slate-500">No logged security incidents.</td></tr>
            ) : (
              sec.incidents.map((inc: any) => (
                <tr key={inc.incidentId}>
                  <td className="px-3 py-2 font-mono font-bold">{inc.incidentId}</td>
                  <td className="px-3 py-2"><strong>{inc.title}</strong><div className="text-slate-500">{inc.category} • {inc.affectedUsername || 'System-wide'}</div></td>
                  <td className="px-3 py-2"><span className={`px-2 py-0.5 rounded border font-semibold ${getHealthBadgeClass(inc.severity)}`}>{inc.severity}</span></td>
                  <td className="px-3 py-2">{inc.status}</td>
                  <td className="px-3 py-2 text-right space-x-1">
                    {inc.status === 'OPEN' && <button onClick={() => transitionIncident(inc.incidentId, 'INVESTIGATING')} className="px-2 py-1 border rounded">Investigate</button>}
                    {inc.status === 'INVESTIGATING' && <button onClick={() => transitionIncident(inc.incidentId, 'CONTAINED')} className="px-2 py-1 bg-amber-600 text-white rounded">Contain</button>}
                    {inc.status !== 'CLOSED' && <button onClick={() => transitionIncident(inc.incidentId, 'RESOLVED')} className="px-2 py-1 bg-emerald-600 text-white rounded">Resolve</button>}
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>

      {/* Authentication History */}
      <div className="bg-white border border-slate-200 rounded-xl shadow-sm overflow-x-auto">
        <div className="px-4 py-3 border-b font-bold text-sm text-slate-900">Authentication & Failed Login Events</div>
        <table className="min-w-full text-xs">
          <thead className="bg-slate-50 text-slate-600 uppercase">
            <tr><th className="px-3 py-2 text-left">Event</th><th className="px-3 py-2 text-left">User</th><th className="px-3 py-2 text-left">Outcome</th><th className="px-3 py-2 text-left">Details</th><th className="px-3 py-2 text-left">Timestamp</th></tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {(sec.recentAuthHistory || []).slice(0, 15).map((e: any) => (
              <tr key={e.eventId}>
                <td className="px-3 py-2 font-semibold">{e.eventType}</td>
                <td className="px-3 py-2">{e.username || '—'}</td>
                <td className="px-3 py-2"><span className={`px-2 py-0.5 rounded border ${getHealthBadgeClass(e.outcome)}`}>{e.outcome}</span></td>
                <td className="px-3 py-2 text-slate-600 max-w-xs truncate">{e.details}</td>
                <td className="px-3 py-2 text-slate-500">{formatDateTime(e.createdAt)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {showIncidentModal && (
        <div className="fixed inset-0 z-50 bg-slate-900/50 flex items-center justify-center p-4">
          <form onSubmit={handleCreateIncident} className="bg-white rounded-xl max-w-md w-full p-5 shadow-xl space-y-3 text-xs">
            <div className="flex justify-between items-center"><h3 className="text-sm font-bold">Open Technical Security Incident</h3><button type="button" onClick={() => setShowIncidentModal(false)}><X className="w-4 h-4" /></button></div>
            <input required value={incForm.title} onChange={(e) => setIncForm({ ...incForm, title: e.target.value })} placeholder="Incident title..." className="w-full border rounded-lg px-2.5 py-1.5" />
            <div className="grid grid-cols-2 gap-2">
              <select value={incForm.severity} onChange={(e) => setIncForm({ ...incForm, severity: e.target.value })} className="border rounded-lg px-2 py-1.5">
                <option value="CRITICAL">CRITICAL</option><option value="HIGH">HIGH</option><option value="MEDIUM">MEDIUM</option>
              </select>
              <input value={incForm.affectedUsername} onChange={(e) => setIncForm({ ...incForm, affectedUsername: e.target.value })} placeholder="Affected user (optional)..." className="border rounded-lg px-2 py-1.5" />
            </div>
            <textarea required value={incForm.description} onChange={(e) => setIncForm({ ...incForm, description: e.target.value })} rows={3} placeholder="Technical description..." className="w-full border rounded-lg px-2.5 py-2" />
            <div className="flex justify-end gap-2"><button type="button" onClick={() => setShowIncidentModal(false)} className="px-3 py-1.5 border rounded-lg">Cancel</button><button type="submit" className="px-4 py-1.5 bg-red-600 text-white font-semibold rounded-lg">Open Incident</button></div>
          </form>
        </div>
      )}
    </div>
  );
};
