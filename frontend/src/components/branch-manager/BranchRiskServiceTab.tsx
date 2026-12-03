import React, { useEffect, useState } from 'react';
import { ShieldAlert, Headphones, AlertCircle, CheckCircle2 } from 'lucide-react';
import { branchManagerApi } from '../../services/api';
import { formatInr, formatDateTime, statusBadge } from './branchFormatters';
import { useAuth } from '../../context/AuthContext';
import { hasPermission } from '../../utils/rbac';

export const BranchRiskTab: React.FC = () => {
  const { user } = useAuth();
  const canEscalate = hasPermission(user, 'BRANCH_FRAUD_ALERT_ESCALATE');

  const [data, setData] = useState<{ alerts: any[]; frozenAccounts: any[]; escalations: any[] } | null>(null);
  const [modal, setModal] = useState<{ alertId: number; action: 'ACKNOWLEDGE' | 'ESCALATE' } | null>(null);
  const [notes, setNotes] = useState('');
  const [msg, setMsg] = useState<{ type: 'ok' | 'err'; text: string } | null>(null);

  const load = async () => {
    try {
      const res = await branchManagerApi.getRiskOverview();
      setData(res);
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Unable to load risk overview.' });
    }
  };

  useEffect(() => {
    load();
  }, []);

  const handleAction = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!modal) return;
    try {
      const res = await branchManagerApi.escalateFraudAlert(modal.alertId, modal.action, notes);
      setMsg({ type: 'ok', text: `Alert #${modal.alertId} updated (${res.escalationRef}); original evidence preserved.` });
      setModal(null);
      setNotes('');
      load();
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Fraud alert update failed.' });
    }
  };

  return (
    <div className="space-y-5">
      <div>
        <h2 className="text-lg font-bold text-[#1B130D] flex items-center gap-2">
          <ShieldAlert className="w-5 h-5 text-[#8E4322]" /> Branch Risk &amp; Fraud Escalation
        </h2>
        <p className="text-xs text-[#3F3124]">
          Review &amp; escalate suspicious alerts to Fraud Investigation HQ. Fraud rules &amp; forensic evidence cannot be altered or disabled.
        </p>
      </div>

      {msg && (
        <div className={`p-3 rounded-xl text-xs flex items-center gap-2 border ${msg.type === 'ok' ? 'bg-emerald-50 border-emerald-200 text-emerald-800' : 'bg-rose-50 border-rose-200 text-rose-800'}`}>
          {msg.type === 'ok' ? <CheckCircle2 className="w-4 h-4" /> : <AlertCircle className="w-4 h-4" />}
          <span>{msg.text}</span>
        </div>
      )}

      <div className="rounded-2xl bg-[#EFE2CE] border border-[#CEB896] p-4 space-y-3">
        <h3 className="text-sm font-bold text-[#1B130D]">Branch Fraud Alerts ({(data?.alerts || []).length})</h3>
        {(data?.alerts || []).length === 0 ? (
          <p className="text-xs text-[#3F3124]">No fraud alerts on branch accounts.</p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-xs text-left">
              <thead className="text-[10px] uppercase text-[#3F3124] border-b border-[#D9C7AB]">
                <tr>
                  <th className="py-2 pr-3">Alert / Txn</th>
                  <th className="py-2 pr-3">Account &amp; Customer</th>
                  <th className="py-2 pr-3">Rule &amp; Risk</th>
                  <th className="py-2 pr-3">Status</th>
                  <th className="py-2">Manager Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[#D9C7AB]/60">
                {(data?.alerts || []).map((a) => (
                  <tr key={a.id}>
                    <td className="py-2 pr-3 font-mono font-bold text-[#8E4322]">#{a.id} &bull; {a.transactionId}</td>
                    <td className="py-2 pr-3">{a.accountNumber} ({a.customerName})</td>
                    <td className="py-2 pr-3">
                      <div className="font-semibold">{a.triggeredRule || 'Manual Escalation'}</div>
                      <div className="text-[10px] text-[#3F3124]">Score {a.riskScore} ({a.riskLevel})</div>
                    </td>
                    <td className="py-2 pr-3"><span className={`px-2 py-0.5 rounded-full text-[10px] border ${statusBadge(a.status)}`}>{a.status}</span></td>
                    <td className="py-2 flex gap-1.5">
                      {canEscalate && (
                        <>
                          <button type="button" onClick={() => setModal({ alertId: a.id, action: 'ACKNOWLEDGE' })} className="px-2 py-1 rounded-lg bg-amber-100 text-amber-900 border border-amber-300 text-[11px] font-semibold">
                            Acknowledge
                          </button>
                          <button type="button" onClick={() => setModal({ alertId: a.id, action: 'ESCALATE' })} className="px-2 py-1 rounded-lg bg-orange-700 text-white text-[11px] font-semibold">
                            Escalate HQ
                          </button>
                        </>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
        <div className="rounded-2xl bg-[#EFE2CE] border border-[#CEB896] p-4 space-y-2 text-xs">
          <h3 className="text-sm font-bold text-[#1B130D]">Frozen Branch Accounts</h3>
          {(data?.frozenAccounts || []).length === 0 ? (
            <p className="text-[#3F3124]">No frozen accounts in this branch.</p>
          ) : (data?.frozenAccounts || []).map((acc) => (
            <div key={acc.accountNumber} className="p-2.5 rounded-xl bg-[#F3E7D4] border border-[#D9C7AB] flex justify-between">
              <span><b>{acc.accountNumber}</b> &bull; {acc.customerName}</span>
              <span className="font-semibold">{formatInr(acc.balance)}</span>
            </div>
          ))}
        </div>

        <div className="rounded-2xl bg-[#EFE2CE] border border-[#CEB896] p-4 space-y-2 text-xs">
          <h3 className="text-sm font-bold text-[#1B130D]">Fraud Escalation Referrals</h3>
          {(data?.escalations || []).length === 0 ? (
            <p className="text-[#3F3124]">No fraud escalations logged yet.</p>
          ) : (data?.escalations || []).map((esc) => (
            <div key={esc.escalationRef} className="p-2.5 rounded-xl bg-[#F3E7D4] border border-[#D9C7AB]">
              <div className="flex justify-between font-bold">
                <span>{esc.escalationRef} &rarr; {esc.escalatedTo}</span>
                <span>{esc.priority}</span>
              </div>
              <div className="text-[11px] text-[#3F3124]">{esc.notes}</div>
            </div>
          ))}
        </div>
      </div>

      {modal && (
        <div className="fixed inset-0 z-50 bg-black/40 flex items-center justify-center p-4">
          <form onSubmit={handleAction} className="bg-[#F3E7D4] border border-[#CEB896] rounded-2xl p-5 max-w-md w-full space-y-3 shadow-2xl">
            <h3 className="text-base font-bold">{modal.action} Fraud Alert #{modal.alertId}</h3>
            <textarea value={notes} onChange={(e) => setNotes(e.target.value)} placeholder="Investigation referral or manager acknowledgement note..." className="w-full rounded-xl border border-[#9A7C59] bg-white p-2.5 text-xs" rows={3} required />
            <div className="flex justify-end gap-2 text-xs">
              <button type="button" onClick={() => setModal(null)} className="px-3 py-1.5 rounded-xl border border-[#CEB896]">Cancel</button>
              <button type="submit" className="px-3.5 py-1.5 rounded-xl bg-[#70411A] text-white font-semibold">Confirm</button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
};

export const BranchServiceTab: React.FC = () => {
  const [data, setData] = useState<{ complaints: any[]; serviceRequests: any[] } | null>(null);
  const [modal, setModal] = useState<string | null>(null);
  const [status, setStatus] = useState('RESOLVED');
  const [reason, setReason] = useState('');
  const [msg, setMsg] = useState<{ type: 'ok' | 'err'; text: string } | null>(null);

  const load = async () => {
    try {
      const res = await branchManagerApi.getServiceOverview();
      setData(res);
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Unable to load customer service queue.' });
    }
  };

  useEffect(() => {
    load();
  }, []);

  const handleUpdate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!modal) return;
    try {
      await branchManagerApi.updateComplaint(modal, status, reason);
      setMsg({ type: 'ok', text: `Complaint ${modal} updated to ${status}.` });
      setModal(null);
      setReason('');
      load();
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Complaint update failed.' });
    }
  };

  return (
    <div className="space-y-5">
      <div>
        <h2 className="text-lg font-bold text-[#1B130D] flex items-center gap-2">
          <Headphones className="w-5 h-5 text-[#70411A]" /> Branch Customer Service &amp; Complaints
        </h2>
        <p className="text-xs text-[#3F3124]">Manage complaints, disputes, escalations, and customer service requests</p>
      </div>

      {msg && (
        <div className={`p-3 rounded-xl text-xs border ${msg.type === 'ok' ? 'bg-emerald-50 border-emerald-200 text-emerald-800' : 'bg-rose-50 border-rose-200 text-rose-800'}`}>
          {msg.text}
        </div>
      )}

      <div className="rounded-2xl bg-[#EFE2CE] border border-[#CEB896] p-4 space-y-3">
        <h3 className="text-sm font-bold text-[#1B130D]">Customer Complaints &amp; Disputes</h3>
        {(data?.complaints || []).length === 0 ? (
          <p className="text-xs text-[#3F3124]">No branch complaints recorded.</p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-xs text-left">
              <thead className="text-[10px] uppercase text-[#3F3124] border-b border-[#D9C7AB]">
                <tr>
                  <th className="py-2 pr-3">ID &amp; Subject</th>
                  <th className="py-2 pr-3">Customer</th>
                  <th className="py-2 pr-3">Priority / Category</th>
                  <th className="py-2 pr-3">Status</th>
                  <th className="py-2">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[#D9C7AB]/60">
                {(data?.complaints || []).map((c) => (
                  <tr key={c.complaintId}>
                    <td className="py-2 pr-3">
                      <span className="font-mono font-bold text-[#70411A]">{c.complaintId}</span>
                      <div className="font-semibold">{c.subject}</div>
                    </td>
                    <td className="py-2 pr-3">{c.customerName} ({c.customerNumber})</td>
                    <td className="py-2 pr-3">{c.priority} &bull; {c.category}</td>
                    <td className="py-2 pr-3"><span className={`px-2 py-0.5 rounded-full text-[10px] border ${statusBadge(c.status)}`}>{c.status}</span></td>
                    <td className="py-2">
                      <button type="button" onClick={() => setModal(c.complaintId)} className="px-2.5 py-1 rounded-lg bg-[#70411A] text-white text-[11px] font-semibold">
                        Resolve / Escalate
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      <div className="rounded-2xl bg-[#EFE2CE] border border-[#CEB896] p-4 space-y-2 text-xs">
        <h3 className="text-sm font-bold text-[#1B130D]">Branch Service Requests</h3>
        {(data?.serviceRequests || []).length === 0 ? (
          <p className="text-[#3F3124]">No service requests logged.</p>
        ) : (data?.serviceRequests || []).map((s) => (
          <div key={s.requestId} className="p-2.5 rounded-xl bg-[#F3E7D4] border border-[#D9C7AB] flex justify-between">
            <div>
              <span className="font-mono font-bold text-[#70411A]">{s.requestId}</span> &bull; {s.requestType}
              <div className="text-[11px] text-[#3F3124]">{s.description} &bull; {formatDateTime(s.createdAt)}</div>
            </div>
            <span className={`px-2 py-0.5 rounded-full text-[10px] h-fit border ${statusBadge(s.status)}`}>{s.status}</span>
          </div>
        ))}
      </div>

      {modal && (
        <div className="fixed inset-0 z-50 bg-black/40 flex items-center justify-center p-4">
          <form onSubmit={handleUpdate} className="bg-[#F3E7D4] border border-[#CEB896] rounded-2xl p-5 max-w-md w-full space-y-3 shadow-2xl">
            <h3 className="text-base font-bold">Update Complaint: {modal}</h3>
            <select value={status} onChange={(e) => setStatus(e.target.value)} className="w-full rounded-xl border border-[#9A7C59] bg-white px-3 py-2 text-xs">
              <option value="RESOLVED">RESOLVED</option>
              <option value="IN_PROGRESS">IN_PROGRESS</option>
              <option value="ESCALATED">ESCALATED</option>
              <option value="CLOSED">CLOSED</option>
            </select>
            <textarea value={reason} onChange={(e) => setReason(e.target.value)} placeholder="Resolution or escalation summary..." className="w-full rounded-xl border border-[#9A7C59] bg-white p-2.5 text-xs" rows={3} required />
            <div className="flex justify-end gap-2 text-xs">
              <button type="button" onClick={() => setModal(null)} className="px-3 py-1.5 rounded-xl border border-[#CEB896]">Cancel</button>
              <button type="submit" className="px-3.5 py-1.5 rounded-xl bg-[#70411A] text-white font-semibold">Save</button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
};
