import React, { useEffect, useState } from 'react';
import { Check, Eye, Lock, Plus, Search, Shield, Unlock, UserPlus, X } from 'lucide-react';
import { systemAdminApi } from '../../services/api';
import { formatDateTime, getHealthBadgeClass } from './sysAdminFormatters';

export const SysAdminUsersTab: React.FC<{ presetStatus?: string }> = ({ presetStatus }) => {
  const [users, setUsers] = useState<any[]>([]);
  const [q, setQ] = useState('');
  const [role, setRole] = useState('');
  const [status, setStatus] = useState(presetStatus || '');
  const [detail, setDetail] = useState<any | null>(null);
  const [showCreate, setShowCreate] = useState(false);
  const [statusModal, setStatusModal] = useState<{ username: string; action: string } | null>(null);
  const [statusReason, setStatusReason] = useState('');
  const [reauthPw, setReauthPw] = useState('');
  const [createForm, setCreateForm] = useState({
    username: '',
    email: '',
    temporaryPassword: '',
    roleName: 'TELLER',
    adminTier: 'DELEGATED_SYSTEM_ADMIN',
    reauthPassword: '',
  });
  const [msg, setMsg] = useState<{ type: 'ok' | 'err'; text: string } | null>(null);

  useEffect(() => {
    if (presetStatus !== undefined) setStatus(presetStatus);
  }, [presetStatus]);

  const load = async () => {
    const res = await systemAdminApi.searchUsers({
      q: q || undefined,
      role: role || undefined,
      status: status || undefined,
      page: 0,
      size: 40,
    });
    setUsers(res.content || []);
  };

  useEffect(() => {
    load();
  }, [role, status]);

  const openDetail = async (username: string) => {
    const res = await systemAdminApi.getUserDetail(username);
    setDetail(res);
  };

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await systemAdminApi.createUser(createForm);
      setShowCreate(false);
      setCreateForm({ username: '', email: '', temporaryPassword: '', roleName: 'TELLER', adminTier: 'DELEGATED_SYSTEM_ADMIN', reauthPassword: '' });
      setMsg({ type: 'ok', text: 'User account provisioned successfully' });
      await load();
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Failed to create user' });
    }
  };

  const handleStatusChange = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!statusModal) return;
    try {
      await systemAdminApi.changeUserStatus(statusModal.username, {
        action: statusModal.action,
        reason: statusReason,
        reauthPassword: reauthPw || undefined,
      });
      setStatusModal(null);
      setStatusReason('');
      setReauthPw('');
      setMsg({ type: 'ok', text: `User ${statusModal.username} -> ${statusModal.action}` });
      await load();
      if (detail?.username === statusModal.username) openDetail(statusModal.username);
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Status update rejected' });
    }
  };

  const revokeSession = async (sessionId: string) => {
    try {
      await systemAdminApi.revokeSession(sessionId, 'Admin-forced session revocation via User Inspector');
      setMsg({ type: 'ok', text: `Session ${sessionId} revoked immediately` });
      if (detail?.username) await openDetail(detail.username);
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Failed to revoke session' });
    }
  };

  return (
    <div className="space-y-4">
      <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm flex flex-col md:flex-row md:items-center md:justify-between gap-3">
        <div>
          <h2 className="text-base font-bold text-slate-900">Enterprise Identity & User Administration</h2>
          <p className="text-xs text-slate-500">
            Manage employee/admin access, lifecycle statuses, and live sessions. Passwords, OTPs, and MFA secrets are never exposed; customer emails are masked.
          </p>
        </div>
        <button
          onClick={() => setShowCreate(true)}
          className="inline-flex items-center gap-1.5 px-3 py-2 text-xs font-semibold bg-blue-600 text-white rounded-lg hover:bg-blue-700"
        >
          <UserPlus className="w-3.5 h-3.5" /> Create User
        </button>
      </div>

      {msg && (
        <div className={`px-4 py-2 rounded-lg text-xs border ${msg.type === 'ok' ? 'bg-emerald-50 border-emerald-200 text-emerald-800' : 'bg-red-50 border-red-200 text-red-800'}`}>
          {msg.text}
        </div>
      )}

      <div className="bg-white border border-slate-200 rounded-xl p-3 flex flex-wrap gap-2">
        <div className="relative flex-1 min-w-[200px]">
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-2" />
          <input
            value={q}
            onChange={(e) => setQ(e.target.value)}
            onKeyDown={(e) => e.key === 'Enter' && load()}
            placeholder="Search username, email, employee ID, or customer #..."
            className="w-full pl-9 pr-3 py-1.5 text-xs border rounded-lg"
          />
        </div>
        <select value={role} onChange={(e) => setRole(e.target.value)} className="px-2.5 py-1.5 text-xs border rounded-lg">
          <option value="">All Roles</option>
          <option value="SYSTEM_ADMIN">SYSTEM_ADMIN</option>
          <option value="BRANCH_MANAGER">BRANCH_MANAGER</option>
          <option value="RISK_ANALYST">RISK_ANALYST</option>
          <option value="LOAN_OFFICER">LOAN_OFFICER</option>
          <option value="TELLER">TELLER</option>
          <option value="AUDITOR">AUDITOR</option>
          <option value="CUSTOMER">CUSTOMER</option>
        </select>
        <select value={status} onChange={(e) => setStatus(e.target.value)} className="px-2.5 py-1.5 text-xs border rounded-lg">
          <option value="">All Statuses</option>
          <option value="ACTIVE">ACTIVE</option>
          <option value="INACTIVE">INACTIVE</option>
          <option value="SUSPENDED">SUSPENDED</option>
          <option value="LOCKED">LOCKED</option>
        </select>
        <button onClick={load} className="px-3 py-1.5 text-xs font-semibold bg-slate-900 text-white rounded-lg">Search</button>
      </div>

      <div className="bg-white border border-slate-200 rounded-xl shadow-sm overflow-x-auto">
        <table className="min-w-full text-xs">
          <thead className="bg-slate-50 text-slate-600 uppercase">
            <tr>
              <th className="px-3 py-2.5 text-left">User / ID</th>
              <th className="px-3 py-2.5 text-left">Email (Masked PII)</th>
              <th className="px-3 py-2.5 text-left">Roles</th>
              <th className="px-3 py-2.5 text-left">Branch / Emp</th>
              <th className="px-3 py-2.5 text-left">Status & MFA</th>
              <th className="px-3 py-2.5 text-left">Last Login</th>
              <th className="px-3 py-2.5 text-right">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {users.map((u) => (
              <tr key={u.username} className="hover:bg-slate-50">
                <td className="px-3 py-2.5">
                  <div className="font-semibold text-slate-900">{u.username}</div>
                  <div className="text-[11px] font-mono text-slate-400">#{u.userId}</div>
                </td>
                <td className="px-3 py-2.5 text-slate-600">{u.email}</td>
                <td className="px-3 py-2.5">
                  <div className="flex flex-wrap gap-1">
                    {(u.roles || []).map((r: string) => (
                      <span key={r} className="px-1.5 py-0.5 text-[10px] rounded bg-slate-100 border font-semibold">{r}</span>
                    ))}
                  </div>
                </td>
                <td className="px-3 py-2.5 text-slate-600">{u.branchCode || 'HQ'} • {u.employeeId || u.customerNumber || '—'}</td>
                <td className="px-3 py-2.5 space-x-1">
                  <span className={`px-2 py-0.5 rounded border font-semibold ${getHealthBadgeClass(u.status)}`}>{u.status}</span>
                  <span className={`px-1.5 py-0.5 rounded text-[10px] ${u.mfaEnabled ? 'bg-blue-50 text-blue-700' : 'bg-slate-100 text-slate-500'}`}>
                    MFA {u.mfaEnabled ? 'ON' : 'OFF'}
                  </span>
                </td>
                <td className="px-3 py-2.5 text-slate-500">{formatDateTime(u.lastLoginAt)}</td>
                <td className="px-3 py-2.5 text-right space-x-1 whitespace-nowrap">
                  <button onClick={() => openDetail(u.username)} className="px-2 py-1 rounded border text-slate-700 hover:bg-slate-100">
                    <Eye className="w-3 h-3 inline" /> Details
                  </button>
                  {u.status === 'ACTIVE' ? (
                    <button
                      onClick={() => setStatusModal({ username: u.username, action: 'SUSPEND' })}
                      className="px-2 py-1 rounded bg-red-600 text-white font-semibold hover:bg-red-700"
                    >
                      <Lock className="w-3 h-3 inline" /> Suspend
                    </button>
                  ) : (
                    <button
                      onClick={() => setStatusModal({ username: u.username, action: 'UNLOCK' })}
                      className="px-2 py-1 rounded bg-emerald-600 text-white font-semibold hover:bg-emerald-700"
                    >
                      <Unlock className="w-3 h-3 inline" /> Activate/Unlock
                    </button>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {/* User Details Drawer */}
      {detail && (
        <div className="bg-slate-900 text-white rounded-xl p-5 space-y-4">
          <div className="flex items-center justify-between">
            <div>
              <h3 className="text-sm font-bold">{detail.username} — Security & Session Profile</h3>
              <p className="text-xs text-slate-400">
                Verification: {detail.verificationStatus} • Failed Attempts: {detail.failedLoginAttempts} • MFA: {detail.mfaEnabled ? 'Enabled' : 'Disabled'}
              </p>
            </div>
            <button onClick={() => setDetail(null)}><X className="w-4 h-4 text-slate-400" /></button>
          </div>
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4 text-xs">
            <div className="bg-slate-800 rounded-lg p-3 space-y-2">
              <div className="font-bold text-slate-200">Active Sessions ({detail.activeSessions?.length || 0})</div>
              {(detail.activeSessions || []).map((s: any) => (
                <div key={s.sessionId} className="flex items-center justify-between border-b border-slate-700 pb-1.5">
                  <div>
                    <div className="font-mono text-[11px]">{s.sessionId.slice(0, 14)}...</div>
                    <div className="text-slate-400">{s.ipAddress} • {formatDateTime(s.issuedAt)}</div>
                  </div>
                  <button onClick={() => revokeSession(s.sessionId)} className="px-2 py-1 rounded bg-red-600 text-white font-semibold">
                    Revoke
                  </button>
                </div>
              ))}
            </div>
            <div className="bg-slate-800 rounded-lg p-3 space-y-1.5">
              <div className="font-bold text-slate-200">Recent Authentication Events</div>
              {(detail.recentLoginHistory || []).slice(0, 6).map((e: any) => (
                <div key={e.eventId} className="flex justify-between text-[11px] border-b border-slate-700 pb-1">
                  <span>{e.eventType} ({e.outcome})</span>
                  <span className="text-slate-400">{formatDateTime(e.createdAt)}</span>
                </div>
              ))}
            </div>
          </div>
        </div>
      )}

      {showCreate && (
        <div className="fixed inset-0 z-50 bg-slate-900/50 flex items-center justify-center p-4">
          <form onSubmit={handleCreate} className="bg-white rounded-xl max-w-md w-full p-5 shadow-xl space-y-3 text-xs">
            <div className="flex justify-between items-center"><h3 className="text-sm font-bold">Provision New User</h3><button type="button" onClick={() => setShowCreate(false)}><X className="w-4 h-4" /></button></div>
            <input required value={createForm.username} onChange={(e) => setCreateForm({ ...createForm, username: e.target.value })} placeholder="Username..." className="w-full border rounded-lg px-2.5 py-1.5" />
            <input required type="email" value={createForm.email} onChange={(e) => setCreateForm({ ...createForm, email: e.target.value })} placeholder="Email..." className="w-full border rounded-lg px-2.5 py-1.5" />
            <input required type="password" minLength={8} value={createForm.temporaryPassword} onChange={(e) => setCreateForm({ ...createForm, temporaryPassword: e.target.value })} placeholder="Temporary password (min 8 chars)..." className="w-full border rounded-lg px-2.5 py-1.5" />
            <select value={createForm.roleName} onChange={(e) => setCreateForm({ ...createForm, roleName: e.target.value })} className="w-full border rounded-lg px-2.5 py-1.5">
              <option value="TELLER">TELLER</option>
              <option value="LOAN_OFFICER">LOAN_OFFICER</option>
              <option value="RISK_ANALYST">RISK_ANALYST</option>
              <option value="AUDITOR">AUDITOR</option>
              <option value="BRANCH_MANAGER">BRANCH_MANAGER</option>
              <option value="SYSTEM_ADMIN">SYSTEM_ADMIN (Primary Admin + Reauth Required)</option>
            </select>
            {createForm.roleName === 'SYSTEM_ADMIN' && (
              <input type="password" required value={createForm.reauthPassword} onChange={(e) => setCreateForm({ ...createForm, reauthPassword: e.target.value })} placeholder="Your password to authorize Admin creation..." className="w-full border border-red-300 rounded-lg px-2.5 py-1.5" />
            )}
            <div className="flex justify-end gap-2"><button type="button" onClick={() => setShowCreate(false)} className="px-3 py-1.5 border rounded-lg">Cancel</button><button type="submit" className="px-4 py-1.5 bg-blue-600 text-white font-semibold rounded-lg">Create</button></div>
          </form>
        </div>
      )}

      {statusModal && (
        <div className="fixed inset-0 z-50 bg-slate-900/50 flex items-center justify-center p-4">
          <form onSubmit={handleStatusChange} className="bg-white rounded-xl max-w-md w-full p-5 shadow-xl space-y-3 text-xs">
            <div className="flex justify-between items-center"><h3 className="text-sm font-bold">{statusModal.action} User — {statusModal.username}</h3><button type="button" onClick={() => setStatusModal(null)}><X className="w-4 h-4" /></button></div>
            <textarea required minLength={5} value={statusReason} onChange={(e) => setStatusReason(e.target.value)} rows={3} placeholder="Document policy reason..." className="w-full border rounded-lg px-2.5 py-2" />
            <input type="password" value={reauthPw} onChange={(e) => setReauthPw(e.target.value)} placeholder="Reauth password (required if target is System Admin)..." className="w-full border rounded-lg px-2.5 py-1.5" />
            <div className="flex justify-end gap-2"><button type="button" onClick={() => setStatusModal(null)} className="px-3 py-1.5 border rounded-lg">Cancel</button><button type="submit" className="px-4 py-1.5 bg-slate-900 text-white font-semibold rounded-lg">Confirm</button></div>
          </form>
        </div>
      )}
    </div>
  );
};

export const SysAdminRolesMatrixTab: React.FC<{ viewMode?: 'roles' | 'matrix' | 'assign' }> = ({ viewMode = 'roles' }) => {
  const [roles, setRoles] = useState<any[]>([]);
  const [perms, setPerms] = useState<any[]>([]);
  const [privReqs, setPrivReqs] = useState<any[]>([]);
  const [moduleFilter, setModuleFilter] = useState('SYSTEM_ADMIN');
  const [showCreateRole, setShowCreateRole] = useState(false);
  const [roleForm, setRoleForm] = useState({ name: '', description: '', hierarchyLevel: 30, permissionNames: [] as string[], reauthPassword: '' });
  const [assignForm, setAssignForm] = useState({ username: '', action: 'ASSIGN', roleName: 'AUDITOR', reason: '', reauthPassword: '' });
  const [msg, setMsg] = useState<{ type: 'ok' | 'err'; text: string } | null>(null);

  const load = async () => {
    const res = await systemAdminApi.getRolesMatrix();
    setRoles(res.roles || []);
    setPerms(res.permissions || []);
    setPrivReqs(res.privilegedRequests || []);
  };

  useEffect(() => {
    load();
  }, []);

  const handleCreateRole = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await systemAdminApi.createCustomRole(roleForm);
      setShowCreateRole(false);
      setRoleForm({ name: '', description: '', hierarchyLevel: 30, permissionNames: [], reauthPassword: '' });
      setMsg({ type: 'ok', text: 'Custom role created cleanly with non-financial verification' });
      await load();
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Role creation blocked' });
    }
  };

  const handleAssignRevoke = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      const res = await systemAdminApi.assignOrRevokeRole(assignForm.username, assignForm);
      setMsg({ type: 'ok', text: res.requestRef ? `Privileged request ${res.requestRef} queued for Maker-Checker` : `Role ${assignForm.action} applied` });
      setAssignForm({ username: '', action: 'ASSIGN', roleName: 'AUDITOR', reason: '', reauthPassword: '' });
      await load();
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Role assignment failed' });
    }
  };

  const handleDecidePriv = async (requestRef: string, decision: 'APPROVED' | 'REJECTED') => {
    const pw = window.prompt(`Enter Primary System Admin password to ${decision} ${requestRef}:`) || '';
    try {
      await systemAdminApi.decidePrivilegedRequest(requestRef, { decision, reviewNotes: `${decision} via Role Console`, reauthPassword: pw });
      setMsg({ type: 'ok', text: `Request ${requestRef} -> ${decision}` });
      await load();
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Decision failed' });
    }
  };

  const filteredPerms = perms.filter((p) => moduleFilter === 'ALL' || p.module === moduleFilter);

  return (
    <div className="space-y-5">
      <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm flex flex-col md:flex-row md:items-center md:justify-between gap-3">
        <div>
          <h2 className="text-base font-bold text-slate-900 flex items-center gap-2"><Shield className="w-4 h-4 text-blue-700" /> Role Hierarchy & Granular Permission Matrix</h2>
          <p className="text-xs text-slate-500">Custom role creation & assignment enforces separation of duties (financial approvals blocked from technical roles).</p>
        </div>
        <button onClick={() => setShowCreateRole(true)} className="inline-flex items-center gap-1.5 px-3 py-2 text-xs font-semibold bg-blue-600 text-white rounded-lg">
          <Plus className="w-3.5 h-3.5" /> Create Custom Role
        </button>
      </div>

      {msg && (
        <div className={`px-4 py-2 rounded-lg text-xs border ${msg.type === 'ok' ? 'bg-emerald-50 border-emerald-200 text-emerald-800' : 'bg-red-50 border-red-200 text-red-800'}`}>
          {msg.text}
        </div>
      )}

      {/* Roles Table */}
      <div className="bg-white border border-slate-200 rounded-xl shadow-sm overflow-x-auto">
        <table className="min-w-full text-xs">
          <thead className="bg-slate-50 text-slate-600 uppercase">
            <tr>
              <th className="px-3 py-2.5 text-left">Role Code</th>
              <th className="px-3 py-2.5 text-left">Description</th>
              <th className="px-3 py-2.5 text-center">Type</th>
              <th className="px-3 py-2.5 text-center">Hierarchy Level</th>
              <th className="px-3 py-2.5 text-center">Users</th>
              <th className="px-3 py-2.5 text-center">Permissions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {roles.map((r) => (
              <tr key={r.name} className="hover:bg-slate-50">
                <td className="px-3 py-2.5 font-mono font-bold text-slate-900">{r.name}</td>
                <td className="px-3 py-2.5 text-slate-600">{r.description}</td>
                <td className="px-3 py-2.5 text-center">
                  <span className={`px-2 py-0.5 rounded font-semibold ${r.systemRole ? 'bg-slate-200 text-slate-800' : 'bg-blue-50 text-blue-700'}`}>
                    {r.systemRole ? 'BUILT-IN' : 'CUSTOM'}
                  </span>
                </td>
                <td className="px-3 py-2.5 text-center font-bold">{r.hierarchyLevel}</td>
                <td className="px-3 py-2.5 text-center">{r.userCount}</td>
                <td className="px-3 py-2.5 text-center font-semibold">{r.permissions?.length || 0}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {/* Role Assignment Form */}
      {(viewMode === 'assign' || viewMode === 'roles') && (
        <form onSubmit={handleAssignRevoke} className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm grid grid-cols-1 md:grid-cols-6 gap-2.5 items-end text-xs">
          <div className="md:col-span-6 font-bold text-slate-800">Assign / Revoke Role Membership</div>
          <input required value={assignForm.username} onChange={(e) => setAssignForm({ ...assignForm, username: e.target.value })} placeholder="Target username..." className="border rounded-lg px-2.5 py-1.5" />
          <select value={assignForm.action} onChange={(e) => setAssignForm({ ...assignForm, action: e.target.value })} className="border rounded-lg px-2.5 py-1.5">
            <option value="ASSIGN">ASSIGN</option>
            <option value="REVOKE">REVOKE</option>
          </select>
          <select value={assignForm.roleName} onChange={(e) => setAssignForm({ ...assignForm, roleName: e.target.value })} className="border rounded-lg px-2.5 py-1.5">
            {roles.map((r) => <option key={r.name} value={r.name}>{r.name}</option>)}
          </select>
          <input required minLength={5} value={assignForm.reason} onChange={(e) => setAssignForm({ ...assignForm, reason: e.target.value })} placeholder="Audit justification..." className="border rounded-lg px-2.5 py-1.5" />
          <input type="password" value={assignForm.reauthPassword} onChange={(e) => setAssignForm({ ...assignForm, reauthPassword: e.target.value })} placeholder="Reauth pw (privileged)..." className="border rounded-lg px-2.5 py-1.5" />
          <button type="submit" className="px-3 py-1.5 bg-slate-900 text-white font-semibold rounded-lg">Apply Change</button>
        </form>
      )}

      {/* Privileged Requests Queue */}
      {privReqs.length > 0 && (
        <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm space-y-2 text-xs">
          <h3 className="font-bold text-slate-900">Privileged Access Maker-Checker Queue</h3>
          {privReqs.map((pr) => (
            <div key={pr.requestRef} className="flex items-center justify-between border rounded-lg p-2.5">
              <div><strong>{pr.requestRef}</strong> — {pr.targetUsername} → {pr.targetRoleName} (by {pr.requestedBy}) • {pr.status}</div>
              {pr.status === 'PENDING_APPROVAL' && (
                <div className="space-x-1">
                  <button onClick={() => handleDecidePriv(pr.requestRef, 'APPROVED')} className="px-2 py-1 bg-emerald-600 text-white rounded font-semibold">Approve</button>
                  <button onClick={() => handleDecidePriv(pr.requestRef, 'REJECTED')} className="px-2 py-1 bg-red-600 text-white rounded font-semibold">Reject</button>
                </div>
              )}
            </div>
          ))}
        </div>
      )}

      {/* Permission Matrix */}
      <div className="bg-white border border-slate-200 rounded-xl shadow-sm overflow-hidden">
        <div className="px-4 py-3 border-b flex items-center justify-between">
          <h3 className="text-sm font-bold text-slate-900">Permission Matrix ({filteredPerms.length} shown)</h3>
          <select value={moduleFilter} onChange={(e) => setModuleFilter(e.target.value)} className="border rounded-lg px-2.5 py-1 text-xs">
            <option value="SYSTEM_ADMIN">SYSTEM_ADMIN Module</option>
            <option value="BRANCH_MANAGER">BRANCH_MANAGER Module</option>
            <option value="RISK_ANALYST">RISK_ANALYST Module</option>
            <option value="LOAN_OFFICER">LOAN_OFFICER Module</option>
            <option value="TELLER_AND_CORE">TELLER_AND_CORE</option>
            <option value="ALL">All Modules</option>
          </select>
        </div>
        <div className="overflow-x-auto max-h-96">
          <table className="min-w-full text-[11px]">
            <thead className="bg-slate-50 sticky top-0 text-slate-600 uppercase">
              <tr>
                <th className="px-3 py-2 text-left">Permission</th>
                {roles.map((r) => <th key={r.name} className="px-2 py-2 text-center font-mono">{r.name}</th>)}
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {filteredPerms.map((p) => (
                <tr key={p.name} className="hover:bg-slate-50">
                  <td className="px-3 py-1.5">
                    <div className="font-mono font-semibold text-slate-800">{p.name}</div>
                    <div className="text-slate-400 truncate max-w-xs">{p.description}</div>
                  </td>
                  {roles.map((r) => {
                    const has = (r.permissions || []).includes(p.name);
                    return (
                      <td key={r.name} className="px-2 py-1.5 text-center">
                        {has ? <Check className="w-3.5 h-3.5 text-emerald-600 inline" /> : <span className="text-slate-300">—</span>}
                      </td>
                    );
                  })}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {showCreateRole && (
        <div className="fixed inset-0 z-50 bg-slate-900/50 flex items-center justify-center p-4">
          <form onSubmit={handleCreateRole} className="bg-white rounded-xl max-w-lg w-full p-5 shadow-xl space-y-3 text-xs">
            <div className="flex justify-between items-center"><h3 className="text-sm font-bold">Create Custom Non-Financial Role</h3><button type="button" onClick={() => setShowCreateRole(false)}><X className="w-4 h-4" /></button></div>
            <input required value={roleForm.name} onChange={(e) => setRoleForm({ ...roleForm, name: e.target.value })} placeholder="Role code (e.g. IT_OPS_VIEWER)..." className="w-full border rounded-lg px-2.5 py-1.5" />
            <input required value={roleForm.description} onChange={(e) => setRoleForm({ ...roleForm, description: e.target.value })} placeholder="Role description..." className="w-full border rounded-lg px-2.5 py-1.5" />
            <div className="max-h-36 overflow-y-auto border rounded-lg p-2 space-y-1">
              {perms.filter((p) => !p.financialControl).map((p) => (
                <label key={p.name} className="flex items-center gap-2">
                  <input
                    type="checkbox"
                    checked={roleForm.permissionNames.includes(p.name)}
                    onChange={(e) =>
                      setRoleForm({
                        ...roleForm,
                        permissionNames: e.target.checked
                          ? [...roleForm.permissionNames, p.name]
                          : roleForm.permissionNames.filter((x) => x !== p.name),
                      })
                    }
                  />
                  <span className="font-mono">{p.name}</span>
                </label>
              ))}
            </div>
            <input required type="password" value={roleForm.reauthPassword} onChange={(e) => setRoleForm({ ...roleForm, reauthPassword: e.target.value })} placeholder="Primary System Admin password (reauth)..." className="w-full border border-red-300 rounded-lg px-2.5 py-1.5" />
            <div className="flex justify-end gap-2"><button type="button" onClick={() => setShowCreateRole(false)} className="px-3 py-1.5 border rounded-lg">Cancel</button><button type="submit" className="px-4 py-1.5 bg-blue-600 text-white font-semibold rounded-lg">Create Role</button></div>
          </form>
        </div>
      )}
    </div>
  );
};
