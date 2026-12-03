import React, { useEffect, useState } from 'react';
import { Search, ShieldCheck, CreditCard, Eye, CheckCircle2, AlertCircle } from 'lucide-react';
import { branchManagerApi } from '../../services/api';
import { formatInr, statusBadge } from './branchFormatters';
import { useAuth } from '../../context/AuthContext';
import { hasPermission } from '../../utils/rbac';

export const BranchCustomersTab: React.FC = () => {
  const { user } = useAuth();
  const canKyc = hasPermission(user, 'BRANCH_KYC_REVIEW');

  const [q, setQ] = useState('');
  const [kycFilter, setKycFilter] = useState('ALL');
  const [customers, setCustomers] = useState<any[]>([]);
  const [loading, setLoading] = useState(true);
  const [msg, setMsg] = useState<{ type: 'ok' | 'err'; text: string } | null>(null);
  const [kycModal, setKycModal] = useState<{ customerNumber: string; fullName: string } | null>(null);
  const [kycStatus, setKycStatus] = useState('VERIFIED');
  const [kycReason, setKycReason] = useState('');

  const load = async () => {
    setLoading(true);
    try {
      const res = await branchManagerApi.searchCustomers({ q: q || undefined, kycStatus: kycFilter });
      setCustomers(res.content || []);
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Unable to load branch customers.' });
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, [kycFilter]);

  const handleKycSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!kycModal) return;
    try {
      await branchManagerApi.reviewCustomerKyc(kycModal.customerNumber, kycStatus, kycReason);
      setMsg({ type: 'ok', text: `KYC marked ${kycStatus} for ${kycModal.customerNumber}.` });
      setKycModal(null);
      setKycReason('');
      load();
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Failed to update KYC status.' });
    }
  };

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-bold text-[#1B130D]">Branch Customer Oversight</h2>
          <p className="text-xs text-[#3F3124]">Field-masked customer directory, KYC compliance, accounts &amp; risk flags</p>
        </div>
        <div className="flex gap-2 text-xs">
          <div className="relative">
            <Search className="w-3.5 h-3.5 absolute left-2.5 top-2.5 text-[#3F3124]" />
            <input
              value={q}
              onChange={(e) => setQ(e.target.value)}
              onKeyDown={(e) => e.key === 'Enter' && load()}
              placeholder="Name, ID or account..."
              className="pl-8 pr-3 py-1.5 rounded-xl border border-[#9A7C59] bg-white"
            />
          </div>
          <select value={kycFilter} onChange={(e) => setKycFilter(e.target.value)} className="rounded-xl border border-[#9A7C59] bg-white px-2.5 py-1.5">
            <option value="ALL">All KYC</option>
            <option value="VERIFIED">VERIFIED</option>
            <option value="PENDING">PENDING</option>
            <option value="REJECTED">REJECTED</option>
          </select>
          <button type="button" onClick={load} className="px-3 py-1.5 rounded-xl bg-[#261D15] text-white font-semibold">Search</button>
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
              <th className="py-2 pr-3">Customer</th>
              <th className="py-2 pr-3">Masked Contact</th>
              <th className="py-2 pr-3">KYC Status</th>
              <th className="py-2 pr-3">Accounts</th>
              <th className="py-2 pr-3">Total Balance</th>
              <th className="py-2 pr-3">Risk Flag</th>
              <th className="py-2">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-[#D9C7AB]/60">
            {loading ? (
              <tr><td colSpan={7} className="py-4 text-center">Loading customers...</td></tr>
            ) : customers.map((c) => (
              <tr key={c.customerNumber}>
                <td className="py-2.5 pr-3">
                  <div className="font-bold text-[#1B130D]">{c.fullName}</div>
                  <div className="font-mono text-[10px] text-[#70411A]">{c.customerNumber}</div>
                </td>
                <td className="py-2.5 pr-3">
                  <div>{c.maskedEmail}</div>
                  <div className="text-[10px] text-[#3F3124]">{c.maskedPhone}</div>
                </td>
                <td className="py-2.5 pr-3">
                  <span className={`px-2 py-0.5 rounded-full text-[10px] border ${statusBadge(c.kycStatus)}`}>{c.kycStatus}</span>
                </td>
                <td className="py-2.5 pr-3 font-mono">{(c.accountNumbers || []).join(', ') || 'None'}</td>
                <td className="py-2.5 pr-3 font-semibold">{formatInr(c.totalBalance)}</td>
                <td className="py-2.5 pr-3">
                  <span className={`px-2 py-0.5 rounded-full text-[10px] border ${statusBadge(c.riskFlag)}`}>{c.riskFlag}</span>
                </td>
                <td className="py-2.5">
                  {canKyc && (
                    <button
                      type="button"
                      onClick={() => setKycModal({ customerNumber: c.customerNumber, fullName: c.fullName })}
                      className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-[#70411A] text-white text-[11px] font-semibold"
                    >
                      <ShieldCheck className="w-3 h-3" /> Review KYC
                    </button>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {kycModal && (
        <div className="fixed inset-0 z-50 bg-black/40 flex items-center justify-center p-4">
          <form onSubmit={handleKycSubmit} className="bg-[#F3E7D4] border border-[#CEB896] rounded-2xl p-5 max-w-md w-full space-y-3 shadow-2xl">
            <h3 className="text-base font-bold text-[#1B130D]">KYC Verification: {kycModal.fullName} ({kycModal.customerNumber})</h3>
            <select value={kycStatus} onChange={(e) => setKycStatus(e.target.value)} className="w-full rounded-xl border border-[#9A7C59] bg-white px-3 py-2 text-xs">
              <option value="VERIFIED">VERIFIED</option>
              <option value="PENDING">PENDING</option>
              <option value="REJECTED">REJECTED</option>
            </select>
            <textarea
              value={kycReason}
              onChange={(e) => setKycReason(e.target.value)}
              placeholder="Audit remarks (document references inspected)..."
              className="w-full rounded-xl border border-[#9A7C59] bg-white p-2.5 text-xs"
              rows={3}
              required
            />
            <div className="flex justify-end gap-2 text-xs">
              <button type="button" onClick={() => setKycModal(null)} className="px-3 py-1.5 rounded-xl border border-[#CEB896]">Cancel</button>
              <button type="submit" className="px-3.5 py-1.5 rounded-xl bg-[#70411A] text-white font-semibold">Record KYC Decision</button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
};

export const BranchAccountsTab: React.FC = () => {
  const { user } = useAuth();
  const canControl = hasPermission(user, 'BRANCH_OPERATIONS_MANAGE');

  const [statusFilter, setStatusFilter] = useState('ALL');
  const [q, setQ] = useState('');
  const [accounts, setAccounts] = useState<any[]>([]);
  const [detail, setDetail] = useState<any | null>(null);
  const [controlModal, setControlModal] = useState<{ accountNumber: string; action: string } | null>(null);
  const [reason, setReason] = useState('');
  const [msg, setMsg] = useState<{ type: 'ok' | 'err'; text: string } | null>(null);

  const load = async () => {
    try {
      const res = await branchManagerApi.searchAccounts({ status: statusFilter, q: q || undefined });
      setAccounts(res.content || []);
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Unable to load accounts.' });
    }
  };

  useEffect(() => {
    load();
  }, [statusFilter]);

  const inspectAccount = async (accountNumber: string) => {
    try {
      const d = await branchManagerApi.getAccountDetail(accountNumber);
      setDetail(d);
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Failed to fetch account detail.' });
    }
  };

  const submitControlRequest = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!controlModal) return;
    try {
      const created = await branchManagerApi.submitAccountControlRequest(controlModal.accountNumber, controlModal.action, reason);
      setControlModal(null);
      setReason('');
      setMsg({ type: 'ok', text: `Control request ${created.approvalRef} submitted to Maker-Checker Approval Queue.` });
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Failed to submit control request.' });
    }
  };

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-bold text-[#1B130D] flex items-center gap-2">
            <CreditCard className="w-5 h-5 text-[#70411A]" /> Branch Account Governance
          </h2>
          <p className="text-xs text-[#3F3124]">Read-only balances (never directly modified); freeze, unfreeze &amp; closure via Maker-Checker</p>
        </div>
        <div className="flex gap-2 text-xs">
          <input value={q} onChange={(e) => setQ(e.target.value)} placeholder="Account or customer..." className="px-3 py-1.5 rounded-xl border border-[#9A7C59] bg-white" />
          <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="rounded-xl border border-[#9A7C59] bg-white px-2.5 py-1.5">
            <option value="ALL">All Status</option>
            <option value="ACTIVE">ACTIVE</option>
            <option value="FROZEN">FROZEN</option>
            <option value="CLOSED">CLOSED</option>
          </select>
          <button type="button" onClick={load} className="px-3 py-1.5 rounded-xl bg-[#261D15] text-white font-semibold">Filter</button>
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
              <th className="py-2 pr-3">Account</th>
              <th className="py-2 pr-3">Customer</th>
              <th className="py-2 pr-3">Balance</th>
              <th className="py-2 pr-3">Status</th>
              <th className="py-2">Controls</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-[#D9C7AB]/60">
            {accounts.map((a) => (
              <tr key={a.accountNumber}>
                <td className="py-2.5 pr-3 font-mono font-bold text-[#70411A]">{a.accountNumber}</td>
                <td className="py-2.5 pr-3">{a.customerName} ({a.customerNumber})</td>
                <td className="py-2.5 pr-3 font-semibold">{formatInr(a.balance)}</td>
                <td className="py-2.5 pr-3">
                  <span className={`px-2 py-0.5 rounded-full text-[10px] border ${statusBadge(a.status)}`}>{a.status}</span>
                </td>
                <td className="py-2.5 flex flex-wrap gap-1.5">
                  <button type="button" onClick={() => inspectAccount(a.accountNumber)} className="inline-flex items-center gap-1 px-2 py-1 rounded-lg bg-white border border-[#CEB896] text-[11px]">
                    <Eye className="w-3 h-3" /> History &amp; Limits
                  </button>
                  {canControl && a.status === 'ACTIVE' && (
                    <button type="button" onClick={() => setControlModal({ accountNumber: a.accountNumber, action: 'FREEZE' })} className="px-2 py-1 rounded-lg bg-amber-100 text-amber-900 border border-amber-300 text-[11px] font-semibold">
                      Request Freeze
                    </button>
                  )}
                  {canControl && a.status === 'FROZEN' && (
                    <button type="button" onClick={() => setControlModal({ accountNumber: a.accountNumber, action: 'UNFREEZE' })} className="px-2 py-1 rounded-lg bg-emerald-100 text-emerald-900 border border-emerald-300 text-[11px] font-semibold">
                      Request Unfreeze
                    </button>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {detail && (
        <div className="p-4 rounded-2xl bg-[#EFE2CE] border border-[#CEB896] space-y-3 text-xs">
          <div className="flex justify-between items-center border-b border-[#D9C7AB] pb-2">
            <span className="font-bold text-sm">Account Oversight: {detail.accountNumber} ({detail.status})</span>
            <button type="button" onClick={() => setDetail(null)} className="text-[#70411A] font-semibold">Close</button>
          </div>
          <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
            <div>
              <div className="font-bold mb-1">Configured Transaction Limits</div>
              <div>Daily Limit: {formatInr(detail.limits?.dailyLimit)} &bull; Per-Txn Limit: {formatInr(detail.limits?.perTransactionLimit)}</div>
            </div>
            <div>
              <div className="font-bold mb-1">Status Transition History</div>
              {(detail.statusHistory || []).slice(0, 4).map((h: any, idx: number) => (
                <div key={idx} className="text-[11px] text-[#3F3124]">
                  {h.previousStatus} &rarr; <b>{h.newStatus}</b> by {h.changedBy}: {h.reason}
                </div>
              ))}
            </div>
          </div>
        </div>
      )}

      {controlModal && (
        <div className="fixed inset-0 z-50 bg-black/40 flex items-center justify-center p-4">
          <form onSubmit={submitControlRequest} className="bg-[#F3E7D4] border border-[#CEB896] rounded-2xl p-5 max-w-md w-full space-y-3 shadow-2xl">
            <h3 className="text-base font-bold">Request {controlModal.action}: {controlModal.accountNumber}</h3>
            <textarea
              value={reason}
              onChange={(e) => setReason(e.target.value)}
              placeholder="Mandatory compliance reason for account freeze/unfreeze/closure request..."
              className="w-full rounded-xl border border-[#9A7C59] bg-white p-2.5 text-xs"
              rows={3}
              required
            />
            <div className="flex justify-end gap-2 text-xs">
              <button type="button" onClick={() => setControlModal(null)} className="px-3 py-1.5 rounded-xl border border-[#CEB896]">Cancel</button>
              <button type="submit" className="px-3.5 py-1.5 rounded-xl bg-[#70411A] text-white font-semibold">Submit Approval Request</button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
};
