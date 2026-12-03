import React, { useEffect, useState } from 'react';
import { Landmark, CheckSquare, AlertCircle, CheckCircle2 } from 'lucide-react';
import { branchManagerApi } from '../../services/api';
import { BranchApprovalItem } from '../../types';
import { formatInr, formatDateTime, statusBadge } from './branchFormatters';
import { useAuth } from '../../context/AuthContext';
import { hasPermission } from '../../utils/rbac';

export const BranchLoansTab: React.FC = () => {
  const { user } = useAuth();
  const canDecide = hasPermission(user, 'BRANCH_LOAN_REVIEW');

  const [statusFilter, setStatusFilter] = useState('ALL');
  const [q, setQ] = useState('');
  const [loans, setLoans] = useState<any[]>([]);
  const [modal, setModal] = useState<{ loanId: string; exceedsLimit: boolean } | null>(null);
  const [decision, setDecision] = useState('APPROVED');
  const [reason, setReason] = useState('');
  const [msg, setMsg] = useState<{ type: 'ok' | 'err'; text: string } | null>(null);

  const load = async () => {
    try {
      const res = await branchManagerApi.searchLoans({ status: statusFilter, q: q || undefined });
      setLoans(res.content || []);
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Unable to load branch loans.' });
    }
  };

  useEffect(() => {
    load();
  }, [statusFilter]);

  const handleDecision = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!modal) return;
    try {
      await branchManagerApi.decideLoan(modal.loanId, decision, reason);
      setMsg({ type: 'ok', text: `Loan ${modal.loanId} marked ${decision}.` });
      setModal(null);
      setReason('');
      load();
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Loan decision failed.' });
    }
  };

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-bold text-[#1B130D] flex items-center gap-2">
            <Landmark className="w-5 h-5 text-[#70411A]" /> Branch Loan Oversight &amp; Delegated Approval
          </h2>
          <p className="text-xs text-[#3F3124]">Review branch loan officer assessments, delegated approval limits, overdue &amp; repayments</p>
        </div>
        <div className="flex gap-2 text-xs">
          <input value={q} onChange={(e) => setQ(e.target.value)} placeholder="Loan ID or customer..." className="px-3 py-1.5 rounded-xl border border-[#9A7C59] bg-white" />
          <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="rounded-xl border border-[#9A7C59] bg-white px-2.5 py-1.5">
            <option value="ALL">All Status</option>
            <option value="UNDER_REVIEW">UNDER_REVIEW</option>
            <option value="APPROVAL_PENDING">APPROVAL_PENDING</option>
            <option value="APPROVED">APPROVED</option>
            <option value="DISBURSED">DISBURSED</option>
            <option value="REJECTED">REJECTED</option>
          </select>
          <button type="button" onClick={load} className="px-3 py-1.5 rounded-xl bg-[#261D15] text-white font-semibold">Search</button>
        </div>
      </div>

      {msg && (
        <div className={`p-3 rounded-xl text-xs border ${msg.type === 'ok' ? 'bg-emerald-50 border-emerald-200 text-emerald-800' : 'bg-rose-50 border-rose-200 text-rose-800'}`}>
          {msg.text}
        </div>
      )}

      <div className="overflow-x-auto rounded-2xl bg-[#EFE2CE] border border-[#CEB896] p-4">
        <table className="w-full text-xs text-left">
          <thead className="text-[10px] uppercase text-[#3F3124] border-b border-[#D9C7AB]">
            <tr>
              <th className="py-2 pr-3">Loan ID &amp; Category</th>
              <th className="py-2 pr-3">Customer</th>
              <th className="py-2 pr-3">Amount &amp; Rate</th>
              <th className="py-2 pr-3">Credit / DTI</th>
              <th className="py-2 pr-3">Officer</th>
              <th className="py-2 pr-3">Status</th>
              <th className="py-2">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-[#D9C7AB]/60">
            {loans.map((l) => (
              <tr key={l.loanId}>
                <td className="py-2.5 pr-3 font-mono">
                  <div className="font-bold text-[#70411A]">{l.loanId}</div>
                  <div className="text-[10px] text-[#3F3124]">{l.loanCategory} {l.exceedsDelegatedLimit && '• ABOVE LIMIT'}</div>
                </td>
                <td className="py-2.5 pr-3">{l.customerName} ({l.customerNumber})</td>
                <td className="py-2.5 pr-3">
                  <div className="font-semibold">{formatInr(l.amount)}</div>
                  <div className="text-[10px] text-[#3F3124]">{l.interestRate}% • {l.termMonths}m • EMI {formatInr(l.emiAmount)}</div>
                </td>
                <td className="py-2.5 pr-3">
                  CIBIL: {l.creditScore || 'N/A'} &bull; DTI: {l.dtiRatio || 'N/A'}%
                  {l.overdueInstallments > 0 && <div className="text-rose-700 font-bold text-[10px]">{l.overdueInstallments} overdue EMI</div>}
                </td>
                <td className="py-2.5 pr-3">{l.assignedOfficer || 'Unassigned'}</td>
                <td className="py-2.5 pr-3"><span className={`px-2 py-0.5 rounded-full text-[10px] border ${statusBadge(l.status)}`}>{l.status}</span></td>
                <td className="py-2.5">
                  {canDecide && !['DISBURSED', 'PAID', 'REJECTED'].includes(l.status) && (
                    <button
                      type="button"
                      onClick={() => {
                        setDecision(l.exceedsDelegatedLimit ? 'ESCALATED' : 'APPROVED');
                        setModal({ loanId: l.loanId, exceedsLimit: l.exceedsDelegatedLimit });
                      }}
                      className="px-2.5 py-1 rounded-lg bg-[#70411A] text-white text-[11px] font-semibold"
                    >
                      Decide / Escalate
                    </button>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {modal && (
        <div className="fixed inset-0 z-50 bg-black/40 flex items-center justify-center p-4">
          <form onSubmit={handleDecision} className="bg-[#F3E7D4] border border-[#CEB896] rounded-2xl p-5 max-w-md w-full space-y-3 shadow-2xl">
            <h3 className="text-base font-bold">Branch Manager Decision: {modal.loanId}</h3>
            {modal.exceedsLimit && (
              <div className="p-2.5 rounded-xl bg-amber-100 border border-amber-300 text-xs text-amber-900">
                Loan exceeds your delegated approval limit. Select <b>ESCALATED</b> to route to HQ Credit Committee.
              </div>
            )}
            <select value={decision} onChange={(e) => setDecision(e.target.value)} className="w-full rounded-xl border border-[#9A7C59] bg-white px-3 py-2 text-xs">
              {!modal.exceedsLimit && <option value="APPROVED">APPROVED</option>}
              <option value="ESCALATED">ESCALATED (HQ Committee)</option>
              <option value="REJECTED">REJECTED</option>
            </select>
            <textarea value={reason} onChange={(e) => setReason(e.target.value)} placeholder="Underwriting decision rationale..." className="w-full rounded-xl border border-[#9A7C59] bg-white p-2.5 text-xs" rows={3} required />
            <div className="flex justify-end gap-2 text-xs">
              <button type="button" onClick={() => setModal(null)} className="px-3 py-1.5 rounded-xl border border-[#CEB896]">Cancel</button>
              <button type="submit" className="px-3.5 py-1.5 rounded-xl bg-[#70411A] text-white font-semibold">Record Decision</button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
};

export const BranchApprovalsTab: React.FC = () => {
  const { user } = useAuth();
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [typeFilter, setTypeFilter] = useState('ALL');
  const [items, setItems] = useState<BranchApprovalItem[]>([]);
  const [modal, setModal] = useState<BranchApprovalItem | null>(null);
  const [decision, setDecision] = useState('APPROVED');
  const [reason, setReason] = useState('');
  const [msg, setMsg] = useState<{ type: 'ok' | 'err'; text: string } | null>(null);

  const load = async () => {
    try {
      const res = await branchManagerApi.listApprovals({ status: statusFilter, type: typeFilter });
      setItems(res || []);
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Unable to load centralized approvals.' });
    }
  };

  useEffect(() => {
    load();
  }, [statusFilter, typeFilter]);

  const handleDecide = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!modal) return;
    try {
      await branchManagerApi.decideApproval(modal.sourceQueue, modal.approvalRef, decision, reason);
      setMsg({ type: 'ok', text: `Request ${modal.approvalRef} updated to ${decision}.` });
      setModal(null);
      setReason('');
      load();
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Approval decision failed.' });
    }
  };

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-bold text-[#1B130D] flex items-center gap-2">
            <CheckSquare className="w-5 h-5 text-[#70411A]" /> Centralized Maker-Checker Approval Queue
          </h2>
          <p className="text-xs text-[#3F3124]">Account, Transaction Reversal, Cash Transfer, Loan &amp; Employee approvals (self-approval disabled)</p>
        </div>
        <div className="flex gap-2 text-xs">
          <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="rounded-xl border border-[#9A7C59] bg-white px-2.5 py-1.5">
            <option value="ALL">All Statuses</option>
            <option value="PENDING">PENDING</option>
            <option value="UNDER_REVIEW">UNDER_REVIEW</option>
            <option value="APPROVED">APPROVED</option>
            <option value="REJECTED">REJECTED</option>
            <option value="ESCALATED">ESCALATED</option>
            <option value="CANCELLED">CANCELLED</option>
          </select>
          <select value={typeFilter} onChange={(e) => setTypeFilter(e.target.value)} className="rounded-xl border border-[#9A7C59] bg-white px-2.5 py-1.5">
            <option value="ALL">All Queues</option>
            <option value="BRANCH">Branch Controls</option>
            <option value="LOAN">Loans</option>
            <option value="REVERSAL">Reversals</option>
            <option value="TELLER">Teller Approvals</option>
            <option value="SERVICE_REQUEST">Service Requests</option>
          </select>
        </div>
      </div>

      {msg && (
        <div className={`p-3 rounded-xl text-xs flex items-center gap-2 border ${msg.type === 'ok' ? 'bg-emerald-50 border-emerald-200 text-emerald-800' : 'bg-rose-50 border-rose-200 text-rose-800'}`}>
          {msg.type === 'ok' ? <CheckCircle2 className="w-4 h-4" /> : <AlertCircle className="w-4 h-4" />}
          <span>{msg.text}</span>
        </div>
      )}

      <div className="overflow-x-auto rounded-2xl bg-[#EFE2CE] border border-[#CEB896] p-4">
        <table className="w-full text-xs text-left">
          <thead className="text-[10px] uppercase text-[#3F3124] border-b border-[#D9C7AB]">
            <tr>
              <th className="py-2 pr-3">Reference</th>
              <th className="py-2 pr-3">Type / Queue</th>
              <th className="py-2 pr-3">Initiated By</th>
              <th className="py-2 pr-3">Amount &amp; Risk</th>
              <th className="py-2 pr-3">Status</th>
              <th className="py-2 pr-3">Notes / Reason</th>
              <th className="py-2">Decision</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-[#D9C7AB]/60">
            {items.map((item) => (
              <tr key={`${item.sourceQueue}-${item.approvalRef}`}>
                <td className="py-2.5 pr-3 font-mono font-bold text-[#70411A]">
                  <div>{item.approvalRef}</div>
                  <div className="text-[10px] text-[#3F3124]">{formatDateTime(item.createdAt)}</div>
                </td>
                <td className="py-2.5 pr-3">
                  <div className="font-semibold">{item.requestType}</div>
                  <div className="text-[10px] text-[#3F3124]">{item.sourceQueue} &bull; {item.accountNumber || item.customerNumber || '-'}</div>
                </td>
                <td className="py-2.5 pr-3">
                  {item.initiatedBy}
                  {item.selfSubmitted && <div className="text-[10px] text-rose-700 font-semibold">Maker (Self)</div>}
                </td>
                <td className="py-2.5 pr-3">
                  <div>{item.amount ? formatInr(item.amount) : '-'}</div>
                  <span className={`px-1.5 py-0.5 rounded text-[9px] border ${statusBadge(item.riskLevel)}`}>{item.riskLevel}</span>
                </td>
                <td className="py-2.5 pr-3">
                  <span className={`px-2 py-0.5 rounded-full text-[10px] border ${statusBadge(item.status)}`}>{item.status}</span>
                </td>
                <td className="py-2.5 pr-3 max-w-xs truncate">{item.decisionReason || item.submittedNotes || '-'}</td>
                <td className="py-2.5">
                  {['PENDING', 'UNDER_REVIEW'].includes(item.status) && !item.selfSubmitted && (
                    <button
                      type="button"
                      onClick={() => {
                        setDecision(item.exceedsDelegatedLimit ? 'ESCALATED' : 'APPROVED');
                        setModal(item);
                      }}
                      className="px-2.5 py-1 rounded-lg bg-[#70411A] text-white text-[11px] font-semibold"
                    >
                      Review
                    </button>
                  )}
                  {item.selfSubmitted && ['PENDING', 'UNDER_REVIEW'].includes(item.status) && (
                    <span className="text-[10px] text-[#3F3124] font-mono">Maker blocked ({user?.username})</span>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {modal && (
        <div className="fixed inset-0 z-50 bg-black/40 flex items-center justify-center p-4">
          <form onSubmit={handleDecide} className="bg-[#F3E7D4] border border-[#CEB896] rounded-2xl p-5 max-w-md w-full space-y-3 shadow-2xl">
            <h3 className="text-base font-bold">Maker-Checker Decision: {modal.approvalRef}</h3>
            <p className="text-xs text-[#3F3124]">{modal.requestType} &bull; Initiated by {modal.initiatedBy}</p>
            <select value={decision} onChange={(e) => setDecision(e.target.value)} className="w-full rounded-xl border border-[#9A7C59] bg-white px-3 py-2 text-xs">
              {!modal.exceedsDelegatedLimit && <option value="APPROVED">APPROVED</option>}
              <option value="UNDER_REVIEW">UNDER_REVIEW</option>
              <option value="ESCALATED">ESCALATED (HQ Authority)</option>
              <option value="REJECTED">REJECTED</option>
              <option value="CANCELLED">CANCELLED</option>
            </select>
            <textarea value={reason} onChange={(e) => setReason(e.target.value)} placeholder="Mandatory audit decision rationale..." className="w-full rounded-xl border border-[#9A7C59] bg-white p-2.5 text-xs" rows={3} required />
            <div className="flex justify-end gap-2 text-xs">
              <button type="button" onClick={() => setModal(null)} className="px-3 py-1.5 rounded-xl border border-[#CEB896]">Cancel</button>
              <button type="submit" className="px-3.5 py-1.5 rounded-xl bg-[#70411A] text-white font-semibold">Record Decision</button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
};
