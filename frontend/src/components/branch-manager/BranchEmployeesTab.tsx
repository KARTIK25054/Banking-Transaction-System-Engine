import React, { useEffect, useState } from 'react';
import { Users, ClipboardList, ShieldAlert, CheckCircle2, AlertCircle } from 'lucide-react';
import { branchManagerApi } from '../../services/api';
import { BranchEmployeeItem } from '../../types';
import { formatInr, statusBadge } from './branchFormatters';
import { useAuth } from '../../context/AuthContext';
import { hasPermission } from '../../utils/rbac';

export const BranchEmployeesTab: React.FC = () => {
  const { user } = useAuth();
  const canAssign = hasPermission(user, 'BRANCH_EMPLOYEE_ASSIGN');
  const canSuspend = hasPermission(user, 'BRANCH_EMPLOYEE_SUSPEND_REQUEST');

  const [roleFilter, setRoleFilter] = useState('ALL');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [employees, setEmployees] = useState<BranchEmployeeItem[]>([]);
  const [assignments, setAssignments] = useState<any[]>([]);
  const [loading, setLoading] = useState(true);
  const [feedback, setFeedback] = useState<{ type: 'ok' | 'err'; text: string } | null>(null);

  // Assign Form
  const [empUser, setEmpUser] = useState('');
  const [targetType, setTargetType] = useState('CUSTOMER');
  const [targetRef, setTargetRef] = useState('');
  const [assignNotes, setAssignNotes] = useState('');

  // Suspension Modal
  const [suspendTarget, setSuspendTarget] = useState<string | null>(null);
  const [suspendReason, setSuspendReason] = useState('');

  const load = async () => {
    setLoading(true);
    try {
      const res = await branchManagerApi.getEmployees({ role: roleFilter, status: statusFilter });
      setEmployees(res.employees || []);
      setAssignments(res.assignments || []);
      if (!empUser && res.employees?.length) {
        const assignable = res.employees.find((e) => e.role === 'TELLER' || e.role === 'LOAN_OFFICER');
        if (assignable) setEmpUser(assignable.username);
      }
    } catch (err: any) {
      setFeedback({ type: 'err', text: err?.response?.data?.message || 'Unable to load branch employees.' });
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, [roleFilter, statusFilter]);

  const handleAssign = async (e: React.FormEvent) => {
    e.preventDefault();
    setFeedback(null);
    try {
      await branchManagerApi.assignEmployeeTask({
        employeeUsername: empUser,
        targetType,
        targetRef,
        notes: assignNotes,
      });
      setTargetRef('');
      setAssignNotes('');
      setFeedback({ type: 'ok', text: `Assigned ${targetType} (${targetRef}) to ${empUser}.` });
      load();
    } catch (err: any) {
      setFeedback({ type: 'err', text: err?.response?.data?.message || 'Failed to assign task.' });
    }
  };

  const handleSuspendSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!suspendTarget) return;
    setFeedback(null);
    try {
      const res = await branchManagerApi.requestSuspension(suspendTarget, suspendReason);
      setSuspendTarget(null);
      setSuspendReason('');
      setFeedback({ type: 'ok', text: `HQ Suspension Request ${res.approvalRef} created for ${suspendTarget}.` });
    } catch (err: any) {
      setFeedback({ type: 'err', text: err?.response?.data?.message || 'Unable to create suspension request.' });
    }
  };

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-bold text-[#1B130D] flex items-center gap-2">
            <Users className="w-5 h-5 text-[#70411A]" /> Branch Staff &amp; Performance
          </h2>
          <p className="text-xs text-[#3F3124]">Tellers, Loan Officers, workload metrics, and assignment governance</p>
        </div>
        <div className="flex gap-2 text-xs">
          <select value={roleFilter} onChange={(e) => setRoleFilter(e.target.value)} className="rounded-xl border border-[#9A7C59] bg-white px-3 py-1.5">
            <option value="ALL">All Roles</option>
            <option value="TELLER">Tellers</option>
            <option value="LOAN_OFFICER">Loan Officers</option>
            <option value="BRANCH_MANAGER">Managers</option>
          </select>
          <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="rounded-xl border border-[#9A7C59] bg-white px-3 py-1.5">
            <option value="ALL">All Status</option>
            <option value="ACTIVE">ACTIVE</option>
            <option value="SUSPENDED">SUSPENDED</option>
          </select>
        </div>
      </div>

      {feedback && (
        <div className={`p-3 rounded-xl text-xs flex items-center gap-2 border ${
          feedback.type === 'ok' ? 'bg-emerald-50 border-emerald-200 text-emerald-800' : 'bg-rose-50 border-rose-200 text-rose-800'
        }`}>
          {feedback.type === 'ok' ? <CheckCircle2 className="w-4 h-4" /> : <AlertCircle className="w-4 h-4" />}
          <span>{feedback.text}</span>
        </div>
      )}

      <div className="overflow-x-auto rounded-2xl bg-[#EFE2CE] border border-[#CEB896] p-4">
        <table className="w-full text-xs text-left">
          <thead className="text-[10px] uppercase text-[#3F3124] border-b border-[#D9C7AB]">
            <tr>
              <th className="py-2 pr-3">Employee</th>
              <th className="py-2 pr-3">Role / ID</th>
              <th className="py-2 pr-3">Status &amp; Shift</th>
              <th className="py-2 pr-3">Drawer / Loans</th>
              <th className="py-2 pr-3">Volume Handled</th>
              <th className="py-2 pr-3">Active Tasks</th>
              <th className="py-2">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-[#D9C7AB]/60">
            {loading ? (
              <tr><td colSpan={7} className="py-4 text-center">Loading staff...</td></tr>
            ) : employees.map((emp) => (
              <tr key={emp.username}>
                <td className="py-2.5 pr-3">
                  <div className="font-bold text-[#1B130D]">{emp.username}</div>
                  <div className="text-[10px] text-[#3F3124]">{emp.email}</div>
                </td>
                <td className="py-2.5 pr-3 font-mono">
                  <div>{emp.role}</div>
                  <div className="text-[10px] text-[#70411A]">{emp.employeeId} &bull; {emp.staffCode}</div>
                </td>
                <td className="py-2.5 pr-3">
                  <span className={`px-2 py-0.5 rounded-full text-[10px] border ${statusBadge(emp.employmentStatus)}`}>{emp.employmentStatus}</span>
                  <div className="text-[10px] text-[#3F3124] mt-0.5">{emp.shiftStatus}</div>
                </td>
                <td className="py-2.5 pr-3">
                  {emp.drawerCode ? `${emp.drawerCode} (${formatInr(emp.currentDrawerBalance)})` : `${emp.loansManaged} loans (${emp.transactionsProcessed} txns)`}
                </td>
                <td className="py-2.5 pr-3 font-semibold">{formatInr(emp.volumeHandled)}</td>
                <td className="py-2.5 pr-3 font-mono">{emp.activeWorkloadCount}</td>
                <td className="py-2.5">
                  {canSuspend && emp.role !== 'BRANCH_MANAGER' && emp.username !== user?.username && (
                    <button
                      type="button"
                      onClick={() => setSuspendTarget(emp.username)}
                      className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-rose-50 hover:bg-rose-100 text-rose-800 border border-rose-200 text-[11px] font-semibold"
                    >
                      <ShieldAlert className="w-3 h-3" /> Request Suspension
                    </button>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {canAssign && (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
          <form onSubmit={handleAssign} className="p-4 rounded-2xl bg-[#EFE2CE] border border-[#CEB896] space-y-3 text-xs">
            <h3 className="text-sm font-bold text-[#1B130D]">Assign Customer / Loan / Follow-Up</h3>
            <div className="grid grid-cols-2 gap-2.5">
              <div>
                <label className="block font-semibold text-[#3F3124] mb-1">Branch Employee</label>
                <select value={empUser} onChange={(e) => setEmpUser(e.target.value)} className="w-full rounded-xl border border-[#9A7C59] bg-white px-3 py-1.5">
                  {employees.filter((e) => e.role === 'TELLER' || e.role === 'LOAN_OFFICER').map((e) => (
                    <option key={e.username} value={e.username}>{e.username} ({e.role})</option>
                  ))}
                </select>
              </div>
              <div>
                <label className="block font-semibold text-[#3F3124] mb-1">Target Type</label>
                <select value={targetType} onChange={(e) => setTargetType(e.target.value)} className="w-full rounded-xl border border-[#9A7C59] bg-white px-3 py-1.5">
                  <option value="CUSTOMER">CUSTOMER</option>
                  <option value="LOAN">LOAN</option>
                  <option value="COMPLAINT">COMPLAINT</option>
                </select>
              </div>
            </div>
            <input
              value={targetRef}
              onChange={(e) => setTargetRef(e.target.value)}
              placeholder="Reference ID (e.g. CUST1001 or LN_SEED_BR1_01)"
              className="w-full rounded-xl border border-[#9A7C59] bg-white px-3 py-1.5"
              required
            />
            <input
              value={assignNotes}
              onChange={(e) => setAssignNotes(e.target.value)}
              placeholder="Assignment instructions..."
              className="w-full rounded-xl border border-[#9A7C59] bg-white px-3 py-1.5"
              required
            />
            <button type="submit" className="px-4 py-2 rounded-xl bg-[#70411A] text-white font-semibold hover:bg-[#542F11]">
              Assign Task
            </button>
          </form>

          <div className="p-4 rounded-2xl bg-[#EFE2CE] border border-[#CEB896] space-y-2.5">
            <h3 className="text-sm font-bold text-[#1B130D] flex items-center gap-1.5">
              <ClipboardList className="w-4 h-4 text-[#70411A]" /> Recent Staff Assignments
            </h3>
            <div className="max-h-48 overflow-y-auto space-y-1.5 text-xs">
              {assignments.length === 0 ? (
                <p className="text-[#3F3124]">No staff assignments recorded yet.</p>
              ) : assignments.map((a) => (
                <div key={a.assignmentRef} className="p-2 rounded-xl bg-[#F3E7D4] border border-[#D9C7AB]">
                  <div className="flex justify-between font-bold">
                    <span>{a.employeeUsername} &rarr; {a.targetType} ({a.targetRef})</span>
                    <span className="font-mono text-[#70411A]">{a.assignmentRef}</span>
                  </div>
                  <div className="text-[11px] text-[#3F3124]">{a.notes}</div>
                </div>
              ))}
            </div>
          </div>
        </div>
      )}

      {suspendTarget && (
        <div className="fixed inset-0 z-50 bg-black/40 flex items-center justify-center p-4">
          <form onSubmit={handleSuspendSubmit} className="bg-[#F3E7D4] border border-[#CEB896] rounded-2xl p-5 max-w-md w-full space-y-3 shadow-2xl">
            <h3 className="text-base font-bold text-[#1B130D]">Initiate Suspension Request: {suspendTarget}</h3>
            <p className="text-xs text-[#3F3124]">
              Policy requires HQ authorization for employee suspension/access revocation. This submits an audited approval ticket without altering global roles.
            </p>
            <textarea
              value={suspendReason}
              onChange={(e) => setSuspendReason(e.target.value)}
              placeholder="Document detailed compliance/policy reason..."
              className="w-full rounded-xl border border-[#9A7C59] bg-white p-2.5 text-xs"
              rows={3}
              required
            />
            <div className="flex justify-end gap-2 text-xs">
              <button type="button" onClick={() => setSuspendTarget(null)} className="px-3 py-1.5 rounded-xl border border-[#CEB896]">Cancel</button>
              <button type="submit" className="px-3.5 py-1.5 rounded-xl bg-rose-700 text-white font-semibold">Submit HQ Request</button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
};
