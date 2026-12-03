import React, { useEffect, useState } from 'react';
import { ArrowRightLeft, Vault, Eye, ShieldAlert, CheckCircle2, AlertCircle } from 'lucide-react';
import { branchManagerApi } from '../../services/api';
import { formatInr, formatDateTime, statusBadge } from './branchFormatters';
import { useAuth } from '../../context/AuthContext';
import { hasPermission } from '../../utils/rbac';

export const BranchTransactionsTab: React.FC = () => {
  const { user } = useAuth();
  const canEscalate = hasPermission(user, 'BRANCH_FRAUD_ALERT_ESCALATE');

  const [typeFilter, setTypeFilter] = useState('ALL');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [q, setQ] = useState('');
  const [txns, setTxns] = useState<any[]>([]);
  const [detail, setDetail] = useState<any | null>(null);
  const [escModal, setEscModal] = useState<string | null>(null);
  const [escNotes, setEscNotes] = useState('');
  const [msg, setMsg] = useState<{ type: 'ok' | 'err'; text: string } | null>(null);

  const load = async () => {
    try {
      const res = await branchManagerApi.searchTransactions({ type: typeFilter, status: statusFilter, q: q || undefined });
      setTxns(res.content || []);
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Unable to load branch transactions.' });
    }
  };

  useEffect(() => {
    load();
  }, [typeFilter, statusFilter]);

  const inspectTxn = async (transactionId: string) => {
    try {
      const d = await branchManagerApi.getTransactionDetail(transactionId);
      setDetail(d);
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Unable to load receipt and audit trail.' });
    }
  };

  const handleEscalate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!escModal) return;
    try {
      const res = await branchManagerApi.escalateTransaction(escModal, escNotes);
      setEscModal(null);
      setEscNotes('');
      setMsg({ type: 'ok', text: `Transaction escalated (${res.escalationRef}) to Fraud Investigation HQ.` });
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Escalation failed.' });
    }
  };

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-bold text-[#1B130D] flex items-center gap-2">
            <ArrowRightLeft className="w-5 h-5 text-[#70411A]" /> Branch Transaction Monitoring
          </h2>
          <p className="text-xs text-[#3F3124]">Immutable ledger, high-value flags, audit trails &amp; suspicious escalations</p>
        </div>
        <div className="flex flex-wrap gap-2 text-xs">
          <input value={q} onChange={(e) => setQ(e.target.value)} placeholder="Txn ID, account, staff..." className="px-3 py-1.5 rounded-xl border border-[#9A7C59] bg-white" />
          <select value={typeFilter} onChange={(e) => setTypeFilter(e.target.value)} className="rounded-xl border border-[#9A7C59] bg-white px-2.5 py-1.5">
            <option value="ALL">All Types</option>
            <option value="DEPOSIT">Deposits</option>
            <option value="WITHDRAWAL">Withdrawals</option>
            <option value="TRANSFER">Transfers</option>
          </select>
          <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="rounded-xl border border-[#9A7C59] bg-white px-2.5 py-1.5">
            <option value="ALL">All Status</option>
            <option value="SUCCESS">SUCCESS</option>
            <option value="FAILED">FAILED</option>
            <option value="PENDING">PENDING</option>
            <option value="REVERSED">REVERSED</option>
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
              <th className="py-2 pr-3">Txn ID</th>
              <th className="py-2 pr-3">Type</th>
              <th className="py-2 pr-3">Accounts</th>
              <th className="py-2 pr-3">Amount</th>
              <th className="py-2 pr-3">Status</th>
              <th className="py-2 pr-3">Time</th>
              <th className="py-2">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-[#D9C7AB]/60">
            {txns.map((t) => (
              <tr key={t.transactionId}>
                <td className="py-2.5 pr-3 font-mono font-bold text-[#70411A]">
                  {t.transactionId}
                  {t.highValue && <span className="ml-1.5 px-1.5 py-0.5 rounded bg-orange-100 text-orange-900 text-[9px] font-bold">HIGH VALUE</span>}
                </td>
                <td className="py-2.5 pr-3">{t.type}</td>
                <td className="py-2.5 pr-3 font-mono">{t.sourceAccount || '-'} &rarr; {t.destinationAccount || '-'}</td>
                <td className="py-2.5 pr-3 font-semibold">{formatInr(t.amount)}</td>
                <td className="py-2.5 pr-3"><span className={`px-2 py-0.5 rounded-full text-[10px] border ${statusBadge(t.status)}`}>{t.status}</span></td>
                <td className="py-2.5 pr-3 text-[#3F3124]">{formatDateTime(t.createdAt)}</td>
                <td className="py-2.5 flex gap-1.5">
                  <button type="button" onClick={() => inspectTxn(t.transactionId)} className="inline-flex items-center gap-1 px-2 py-1 rounded-lg bg-white border border-[#CEB896] text-[11px]">
                    <Eye className="w-3 h-3" /> Receipt &amp; Audit
                  </button>
                  {canEscalate && (
                    <button type="button" onClick={() => setEscModal(t.transactionId)} className="inline-flex items-center gap-1 px-2 py-1 rounded-lg bg-orange-100 text-orange-900 border border-orange-300 text-[11px] font-semibold">
                      <ShieldAlert className="w-3 h-3" /> Escalate
                    </button>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {detail && (
        <div className="p-4 rounded-2xl bg-[#EFE2CE] border border-[#CEB896] text-xs space-y-2">
          <div className="flex justify-between items-center border-b border-[#D9C7AB] pb-2">
            <span className="font-bold text-sm">Receipt &amp; Audit Trail: {detail.transactionId}</span>
            <button type="button" onClick={() => setDetail(null)} className="font-semibold text-[#70411A]">Close</button>
          </div>
          <div>Type: <b>{detail.type}</b> &bull; Amount: <b>{formatInr(detail.amount)}</b> &bull; Status: <b>{detail.status}</b> &bull; Initiated By: <b>{detail.initiatedBy}</b></div>
          {(detail.auditTrail || []).map((a: any, i: number) => (
            <div key={i} className="text-[11px] text-[#3F3124]">
              Thread <code>{a.threadName}</code> &bull; {a.operationType} &bull; <b>{a.result}</b> ({a.durationMs}ms)
            </div>
          ))}
        </div>
      )}

      {escModal && (
        <div className="fixed inset-0 z-50 bg-black/40 flex items-center justify-center p-4">
          <form onSubmit={handleEscalate} className="bg-[#F3E7D4] border border-[#CEB896] rounded-2xl p-5 max-w-md w-full space-y-3 shadow-2xl">
            <h3 className="text-base font-bold">Escalate Suspicious Transaction: {escModal}</h3>
            <textarea value={escNotes} onChange={(e) => setEscNotes(e.target.value)} placeholder="Describe suspicious pattern for Fraud HQ..." className="w-full rounded-xl border border-[#9A7C59] bg-white p-2.5 text-xs" rows={3} required />
            <div className="flex justify-end gap-2 text-xs">
              <button type="button" onClick={() => setEscModal(null)} className="px-3 py-1.5 rounded-xl border border-[#CEB896]">Cancel</button>
              <button type="submit" className="px-3.5 py-1.5 rounded-xl bg-orange-700 text-white font-semibold">Escalate Alert</button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
};

export const BranchCashTab: React.FC = () => {
  const { user } = useAuth();
  const canReviewRecon = hasPermission(user, 'BRANCH_CASH_RECONCILIATION_REVIEW');

  const [data, setData] = useState<{ vaultCashBalance: number; dailyCashLimit: number; drawers: any[]; reconciliations: any[] } | null>(null);
  const [reconModal, setReconModal] = useState<string | null>(null);
  const [decision, setDecision] = useState('VERIFIED');
  const [reason, setReason] = useState('');
  const [msg, setMsg] = useState<{ type: 'ok' | 'err'; text: string } | null>(null);

  const load = async () => {
    try {
      const res = await branchManagerApi.getCashOperations();
      setData(res);
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Unable to load cash operations.' });
    }
  };

  useEffect(() => {
    load();
  }, []);

  const handleReconSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!reconModal) return;
    try {
      await branchManagerApi.reviewReconciliation(reconModal, decision, reason);
      setReconModal(null);
      setReason('');
      setMsg({ type: 'ok', text: `Reconciliation ${reconModal} marked ${decision}.` });
      load();
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Unable to review reconciliation.' });
    }
  };

  return (
    <div className="space-y-5">
      <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
        <div className="p-4 rounded-2xl bg-[#E9D9C0] border border-[#CEB896] flex items-center justify-between">
          <div>
            <div className="text-xs font-semibold uppercase text-[#3F3124]">Branch Vault Cash Position</div>
            <div className="text-2xl font-bold text-[#1B130D] mt-1">{formatInr(data?.vaultCashBalance)}</div>
          </div>
          <Vault className="w-8 h-8 text-[#70411A]" />
        </div>
        <div className="p-4 rounded-2xl bg-[#E9D9C0] border border-[#CEB896]">
          <div className="text-xs font-semibold uppercase text-[#3F3124]">Branch Daily Cash Ceiling</div>
          <div className="text-2xl font-bold text-[#70411A] mt-1">{formatInr(data?.dailyCashLimit)}</div>
        </div>
      </div>

      {msg && (
        <div className={`p-3 rounded-xl text-xs flex items-center gap-2 border ${msg.type === 'ok' ? 'bg-emerald-50 border-emerald-200 text-emerald-800' : 'bg-rose-50 border-rose-200 text-rose-800'}`}>
          {msg.type === 'ok' ? <CheckCircle2 className="w-4 h-4" /> : <AlertCircle className="w-4 h-4" />}
          <span>{msg.text}</span>
        </div>
      )}

      <div className="rounded-2xl bg-[#EFE2CE] border border-[#CEB896] p-4 space-y-3">
        <h3 className="text-sm font-bold text-[#1B130D]">Teller Cash Drawers (Opening / Paid Out / Current Balance)</h3>
        <div className="overflow-x-auto">
          <table className="w-full text-xs text-left">
            <thead className="text-[10px] uppercase text-[#3F3124] border-b border-[#D9C7AB]">
              <tr>
                <th className="py-2 pr-3">Drawer</th>
                <th className="py-2 pr-3">Teller</th>
                <th className="py-2 pr-3">Date</th>
                <th className="py-2 pr-3">Opening</th>
                <th className="py-2 pr-3">Received</th>
                <th className="py-2 pr-3">Paid Out</th>
                <th className="py-2 pr-3">Balance</th>
                <th className="py-2">Status</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[#D9C7AB]/60">
              {(data?.drawers || []).map((d, i) => (
                <tr key={i}>
                  <td className="py-2 pr-3 font-mono font-bold text-[#70411A]">{d.drawerCode}</td>
                  <td className="py-2 pr-3">{d.tellerUsername}</td>
                  <td className="py-2 pr-3">{d.businessDate}</td>
                  <td className="py-2 pr-3">{formatInr(d.openingBalance)}</td>
                  <td className="py-2 pr-3 text-emerald-800">{formatInr(d.cashReceived)}</td>
                  <td className="py-2 pr-3 text-rose-800">{formatInr(d.cashPaidOut)}</td>
                  <td className="py-2 pr-3 font-bold">{formatInr(d.currentBalance)}</td>
                  <td className="py-2"><span className={`px-2 py-0.5 rounded-full text-[10px] border ${statusBadge(d.status)}`}>{d.status}</span></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      <div className="rounded-2xl bg-[#EFE2CE] border border-[#CEB896] p-4 space-y-3">
        <h3 className="text-sm font-bold text-[#1B130D]">End-of-Day Cash Reconciliations &amp; Variance Review</h3>
        {(data?.reconciliations || []).length === 0 ? (
          <p className="text-xs text-[#3F3124]">No teller reconciliations submitted yet.</p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-xs text-left">
              <thead className="text-[10px] uppercase text-[#3F3124] border-b border-[#D9C7AB]">
                <tr>
                  <th className="py-2 pr-3">Reconciliation ID</th>
                  <th className="py-2 pr-3">Drawer</th>
                  <th className="py-2 pr-3">Expected</th>
                  <th className="py-2 pr-3">Declared</th>
                  <th className="py-2 pr-3">Variance</th>
                  <th className="py-2 pr-3">Status</th>
                  <th className="py-2">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[#D9C7AB]/60">
                {(data?.reconciliations || []).map((r) => (
                  <tr key={r.reconciliationId}>
                    <td className="py-2 pr-3 font-mono font-bold text-[#70411A]">{r.reconciliationId}</td>
                    <td className="py-2 pr-3">{r.drawerCode} ({r.submittedBy})</td>
                    <td className="py-2 pr-3">{formatInr(r.systemExpectedBalance)}</td>
                    <td className="py-2 pr-3">{formatInr(r.declaredPhysicalCash)}</td>
                    <td className="py-2 pr-3 font-semibold">{formatInr(r.varianceAmount)} ({r.varianceType})</td>
                    <td className="py-2 pr-3"><span className={`px-2 py-0.5 rounded-full text-[10px] border ${statusBadge(r.status)}`}>{r.status}</span></td>
                    <td className="py-2">
                      {canReviewRecon && r.status === 'SUBMITTED' && r.submittedBy !== user?.username && (
                        <button type="button" onClick={() => setReconModal(r.reconciliationId)} className="px-2.5 py-1 rounded-lg bg-[#70411A] text-white text-[11px] font-semibold">
                          Verify EOD
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {reconModal && (
        <div className="fixed inset-0 z-50 bg-black/40 flex items-center justify-center p-4">
          <form onSubmit={handleReconSubmit} className="bg-[#F3E7D4] border border-[#CEB896] rounded-2xl p-5 max-w-md w-full space-y-3 shadow-2xl">
            <h3 className="text-base font-bold">Verify Reconciliation: {reconModal}</h3>
            <select value={decision} onChange={(e) => setDecision(e.target.value)} className="w-full rounded-xl border border-[#9A7C59] bg-white px-3 py-2 text-xs">
              <option value="VERIFIED">VERIFIED</option>
              <option value="REJECTED">REJECTED</option>
            </select>
            <textarea value={reason} onChange={(e) => setReason(e.target.value)} placeholder="Verification remarks / physical vault sign-off note..." className="w-full rounded-xl border border-[#9A7C59] bg-white p-2.5 text-xs" rows={3} required />
            <div className="flex justify-end gap-2 text-xs">
              <button type="button" onClick={() => setReconModal(null)} className="px-3 py-1.5 rounded-xl border border-[#CEB896]">Cancel</button>
              <button type="submit" className="px-3.5 py-1.5 rounded-xl bg-[#70411A] text-white font-semibold">Confirm</button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
};
