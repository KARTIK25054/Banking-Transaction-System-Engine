import React, { useEffect, useState } from 'react';
import { Eye, Flag, Link2, Search, X } from 'lucide-react';
import { riskAnalystApi } from '../../services/api';
import { formatDateTime, formatInr, getSeverityStyle } from './riskFormatters';

export const RiskTransactionsTab: React.FC<{
  branchCode?: string;
  presetFilter?: string;
}> = ({ branchCode, presetFilter }) => {
  const [rows, setRows] = useState<any[]>([]);
  const [loading, setLoading] = useState(true);
  const [type, setType] = useState('');
  const [status, setStatus] = useState('');
  const [riskLevel, setRiskLevel] = useState('');
  const [minAmount, setMinAmount] = useState('');
  const [q, setQ] = useState('');
  const [detail, setDetail] = useState<any | null>(null);
  const [reviewModal, setReviewModal] = useState<any | null>(null);
  const [reviewAction, setReviewAction] = useState<'FLAG' | 'REVIEWED'>('FLAG');
  const [reviewCategory, setReviewCategory] = useState('UNUSUAL_AMOUNT');
  const [reviewSeverity, setReviewSeverity] = useState('HIGH');
  const [reviewReason, setReviewReason] = useState('');
  const [msg, setMsg] = useState<string | null>(null);

  useEffect(() => {
    if (presetFilter === 'SUSPICIOUS') setRiskLevel('HIGH');
    else if (presetFilter === 'DEPOSIT') setType('DEPOSIT');
    else if (presetFilter === 'WITHDRAWAL') setType('WITHDRAWAL');
    else if (presetFilter === 'TRANSFER') setType('TRANSFER');
    else if (presetFilter === 'FAILED') setStatus('FAILED');
    else if (presetFilter === 'HIGH_VALUE') setMinAmount('50000');
  }, [presetFilter]);

  const load = async () => {
    setLoading(true);
    try {
      const res = await riskAnalystApi.searchTransactions({
        branchCode,
        type: type || undefined,
        status: status || undefined,
        riskLevel: riskLevel || undefined,
        minAmount: minAmount ? Number(minAmount) : undefined,
        q: q || undefined,
        page: 0,
        size: 30,
      });
      setRows(res.content || []);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, [branchCode, type, status, riskLevel, minAmount]);

  const inspectDetail = async (txnId: string) => {
    const res = await riskAnalystApi.getTransactionDetail(txnId);
    setDetail(res);
  };

  const submitReview = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!reviewModal) return;
    await riskAnalystApi.reviewTransaction(reviewModal.transactionId, {
      action: reviewAction,
      category: reviewCategory,
      severity: reviewSeverity,
      reason: reviewReason,
    });
    setMsg(`Transaction ${reviewModal.transactionId} recorded as ${reviewAction}`);
    setReviewModal(null);
    setReviewReason('');
    await load();
  };

  return (
    <div className="space-y-4">
      <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm">
        <h2 className="text-base font-bold text-slate-900">Transaction Surveillance & Pattern Analysis</h2>
        <p className="text-xs text-slate-500 mb-3">
          Inspect historical baselines, anomaly deviations, and document manual suspicious-activity flags.
        </p>
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-6 gap-2.5">
          <div className="relative lg:col-span-2">
            <Search className="w-4 h-4 text-slate-400 absolute left-3 top-2.5" />
            <input
              value={q}
              onChange={(e) => setQ(e.target.value)}
              onKeyDown={(e) => e.key === 'Enter' && load()}
              placeholder="Search TXN ID, account, description..."
              className="w-full pl-9 pr-3 py-2 text-xs border border-slate-300 rounded-lg"
            />
          </div>
          <select value={type} onChange={(e) => setType(e.target.value)} className="px-2.5 py-2 text-xs border border-slate-300 rounded-lg">
            <option value="">All Types</option>
            <option value="DEPOSIT">Cash Deposit</option>
            <option value="WITHDRAWAL">Cash Withdrawal</option>
            <option value="TRANSFER">Fund Transfer</option>
          </select>
          <select value={status} onChange={(e) => setStatus(e.target.value)} className="px-2.5 py-2 text-xs border border-slate-300 rounded-lg">
            <option value="">All Statuses</option>
            <option value="COMPLETED">COMPLETED</option>
            <option value="FAILED">FAILED</option>
            <option value="FLAGGED">FLAGGED</option>
            <option value="REVERSED">REVERSED</option>
          </select>
          <select value={riskLevel} onChange={(e) => setRiskLevel(e.target.value)} className="px-2.5 py-2 text-xs border border-slate-300 rounded-lg">
            <option value="">All Risk Tiers</option>
            <option value="CRITICAL">CRITICAL</option>
            <option value="HIGH">HIGH</option>
            <option value="MEDIUM">MEDIUM</option>
            <option value="LOW">LOW</option>
          </select>
          <button onClick={load} className="px-3 py-2 text-xs font-semibold bg-slate-900 text-white rounded-lg hover:bg-slate-800">
            Filter Results
          </button>
        </div>
      </div>

      {msg && (
        <div className="bg-emerald-50 border border-emerald-200 text-emerald-800 px-4 py-2 rounded-lg text-xs font-medium">
          {msg}
        </div>
      )}

      <div className="bg-white border border-slate-200 rounded-xl shadow-sm overflow-hidden">
        <div className="overflow-x-auto">
          <table className="min-w-full text-xs">
            <thead className="bg-slate-50 text-slate-600 uppercase">
              <tr>
                <th className="px-3 py-2.5 text-left">TXN ID</th>
                <th className="px-3 py-2.5 text-left">Type</th>
                <th className="px-3 py-2.5 text-left">Accounts (Masked)</th>
                <th className="px-3 py-2.5 text-right">Amount</th>
                <th className="px-3 py-2.5 text-left">Risk</th>
                <th className="px-3 py-2.5 text-left">Rule Trigger</th>
                <th className="px-3 py-2.5 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {loading ? (
                <tr>
                  <td colSpan={7} className="px-4 py-8 text-center text-slate-500">Scanning transactions...</td>
                </tr>
              ) : rows.length === 0 ? (
                <tr>
                  <td colSpan={7} className="px-4 py-8 text-center text-slate-500">No matching transactions.</td>
                </tr>
              ) : (
                rows.map((t) => {
                  const sev = getSeverityStyle(t.riskLevel);
                  return (
                    <tr key={t.transactionId} className="hover:bg-slate-50">
                      <td className="px-3 py-2.5 font-mono font-semibold text-slate-800">
                        <div>{t.transactionId}</div>
                        <div className="text-[11px] font-sans text-slate-400">{formatDateTime(t.createdAt)}</div>
                      </td>
                      <td className="px-3 py-2.5">
                        <span className="font-semibold text-slate-800">{t.type || t.transactionType}</span>
                        <div className="text-[11px] text-slate-500">{t.status}</div>
                      </td>
                      <td className="px-3 py-2.5 text-slate-700 font-mono">
                        {t.maskedAccount || '—'} ({t.customerNumber || '—'})
                      </td>
                      <td className="px-3 py-2.5 text-right font-bold text-slate-900">{formatInr(t.amount)}</td>
                      <td className="px-3 py-2.5">
                        <span className={`px-2 py-0.5 rounded-full border font-semibold ${sev.bg} ${sev.text} ${sev.border}`}>
                          {t.riskLevel} ({t.riskScore ?? 0})
                        </span>
                      </td>
                      <td className="px-3 py-2.5 text-slate-600 max-w-xs truncate">{t.detectionReason || t.triggeredRule || 'Normal profile'}</td>
                      <td className="px-3 py-2.5 text-right space-x-1 whitespace-nowrap">
                        <button
                          onClick={() => inspectDetail(t.transactionId)}
                          className="inline-flex items-center gap-1 px-2 py-1 rounded border border-slate-300 text-slate-700 hover:bg-slate-100"
                        >
                          <Eye className="w-3 h-3" /> Baseline
                        </button>
                        <button
                          onClick={() => {
                            setReviewModal(t);
                            setReviewAction('FLAG');
                          }}
                          className="inline-flex items-center gap-1 px-2 py-1 rounded bg-orange-600 text-white font-semibold hover:bg-orange-700"
                        >
                          <Flag className="w-3 h-3" /> Flag / Review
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

      {/* Behavioral Baseline Drawer */}
      {detail && (
        <div className="bg-slate-900 text-white rounded-xl p-5 shadow-lg space-y-3">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-bold">
              Behavioral Baseline Comparison — {detail.transactionId} ({detail.maskedAccount})
            </h3>
            <button onClick={() => setDetail(null)} className="text-slate-300 hover:text-white">
              <X className="w-4 h-4" />
            </button>
          </div>
          <div className="grid grid-cols-2 md:grid-cols-4 gap-3 text-xs">
            <div className="bg-slate-800 rounded-lg p-3">
              <div className="text-slate-400">Current Txn Amount</div>
              <div className="text-base font-bold">{formatInr(detail.amount)}</div>
            </div>
            <div className="bg-slate-800 rounded-lg p-3">
              <div className="text-slate-400">90d Historical Avg</div>
              <div className="text-base font-bold">{formatInr(detail.historical90dAvgAmount)}</div>
            </div>
            <div className="bg-slate-800 rounded-lg p-3">
              <div className="text-slate-400">Triggered Rule</div>
              <div className="text-base font-bold text-amber-300">
                {detail.triggeredRule || 'NONE'}
              </div>
            </div>
            <div className="bg-slate-800 rounded-lg p-3">
              <div className="text-slate-400">90d Baseline Count</div>
              <div className="text-base font-bold">{detail.historical90dCount ?? 0} txns</div>
            </div>
          </div>
          <p className="text-xs text-slate-300">{detail.detectionReason}</p>
        </div>
      )}

      {/* Review / Flag Modal */}
      {reviewModal && (
        <div className="fixed inset-0 z-50 bg-slate-900/50 flex items-center justify-center p-4">
          <form onSubmit={submitReview} className="bg-white rounded-xl max-w-md w-full p-5 shadow-xl space-y-3">
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-bold text-slate-900">Document Transaction Review — {reviewModal.transactionId}</h3>
              <button type="button" onClick={() => setReviewModal(null)}><X className="w-4 h-4 text-slate-500" /></button>
            </div>
            <div className="grid grid-cols-2 gap-2 text-xs">
              <div>
                <label className="block font-semibold text-slate-700 mb-1">Action</label>
                <select value={reviewAction} onChange={(e) => setReviewAction(e.target.value as any)} className="w-full border rounded-lg px-2 py-1.5">
                  <option value="FLAG">Flag Suspicious & Raise Alert</option>
                  <option value="REVIEWED">Mark Reviewed (Safe)</option>
                </select>
              </div>
              <div>
                <label className="block font-semibold text-slate-700 mb-1">Severity</label>
                <select value={reviewSeverity} onChange={(e) => setReviewSeverity(e.target.value)} className="w-full border rounded-lg px-2 py-1.5">
                  <option value="CRITICAL">CRITICAL</option>
                  <option value="HIGH">HIGH</option>
                  <option value="MEDIUM">MEDIUM</option>
                  <option value="LOW">LOW</option>
                </select>
              </div>
            </div>
            <div className="text-xs">
              <label className="block font-semibold text-slate-700 mb-1">Risk Pattern Category</label>
              <select value={reviewCategory} onChange={(e) => setReviewCategory(e.target.value)} className="w-full border rounded-lg px-2 py-1.5">
                <option value="UNUSUAL_AMOUNT">UNUSUAL_AMOUNT</option>
                <option value="VELOCITY_SPIKE">VELOCITY_SPIKE</option>
                <option value="BENEFICIARY_ANOMALY">BENEFICIARY_ANOMALY</option>
                <option value="POTENTIAL_ATO">POTENTIAL_ATO</option>
                <option value="DUPLICATE_TRANSFER">DUPLICATE_TRANSFER</option>
              </select>
            </div>
            <div className="text-xs">
              <label className="block font-semibold text-slate-700 mb-1">Mandatory Rationale (min 5 chars)</label>
              <textarea
                required
                minLength={5}
                value={reviewReason}
                onChange={(e) => setReviewReason(e.target.value)}
                rows={3}
                placeholder="Document specific anomaly indicators observed..."
                className="w-full border rounded-lg px-2.5 py-2"
              />
            </div>
            <div className="flex justify-end gap-2 pt-2">
              <button type="button" onClick={() => setReviewModal(null)} className="px-3 py-1.5 text-xs border rounded-lg">Cancel</button>
              <button type="submit" className="px-4 py-1.5 text-xs font-semibold bg-slate-900 text-white rounded-lg">Submit Assessment</button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
};

export const RiskFraudTab: React.FC<{
  branchCode?: string;
  title?: string;
  onOpenCase: (caseId: string) => void;
}> = ({ branchCode, title = 'Fraud & Suspicious Activity Alerts', onOpenCase }) => {
  const [alerts, setAlerts] = useState<any[]>([]);
  const [statusFilter, setStatusFilter] = useState('');
  const [levelFilter, setLevelFilter] = useState('');
  const [selected, setSelected] = useState<any | null>(null);
  const [actionStatus, setActionStatus] = useState('UNDER_REVIEW');
  const [linkedIds, setLinkedIds] = useState('');
  const [reason, setReason] = useState('');
  const [feedback, setFeedback] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  const load = async () => {
    setLoading(true);
    try {
      const res = await riskAnalystApi.searchAlerts({
        branchCode,
        status: statusFilter || undefined,
        level: levelFilter || undefined,
        page: 0,
        size: 30,
      });
      setAlerts(res.content || []);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, [branchCode, statusFilter, levelFilter]);

  const handleSubmitAction = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selected) return;
    await riskAnalystApi.actionAlert(selected.id, {
      status: actionStatus,
      linkedAlertIds: linkedIds || undefined,
      reason,
    });
    setFeedback(`Alert #${selected.id} updated -> ${actionStatus}`);
    setSelected(null);
    setReason('');
    setLinkedIds('');
    await load();
  };

  const openInvestigation = async (alert: any) => {
    const c = await riskAnalystApi.createCase({
      title: `Case from Alert #${alert.id}: ${alert.alertCategory || 'Fraud Alert'}`,
      linkedAlertId: alert.id,
      transactionId: alert.transactionId,
      accountNumber: alert.accountNumber,
      riskCategory: alert.alertCategory || 'FRAUD_ALERT',
      severity: alert.riskLevel || 'HIGH',
      initialFindings: alert.reason,
    });
    onOpenCase(c.caseId);
  };

  return (
    <div className="space-y-4">
      <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm flex flex-col md:flex-row md:items-center md:justify-between gap-3">
        <div>
          <h2 className="text-base font-bold text-slate-900">{title}</h2>
          <p className="text-xs text-slate-500">
            Verify automated alerts, document false positives, link related alerts, or open formal investigation cases.
          </p>
        </div>
        <div className="flex gap-2">
          <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="px-2.5 py-1.5 text-xs border rounded-lg">
            <option value="">All Statuses</option>
            <option value="OPEN">OPEN</option>
            <option value="UNDER_REVIEW">UNDER_REVIEW</option>
            <option value="ESCALATED">ESCALATED</option>
            <option value="RESOLVED">RESOLVED</option>
            <option value="DISMISSED">DISMISSED (False Positive)</option>
          </select>
          <select value={levelFilter} onChange={(e) => setLevelFilter(e.target.value)} className="px-2.5 py-1.5 text-xs border rounded-lg">
            <option value="">All Levels</option>
            <option value="CRITICAL">CRITICAL</option>
            <option value="HIGH">HIGH</option>
            <option value="MEDIUM">MEDIUM</option>
          </select>
        </div>
      </div>

      {feedback && <div className="bg-emerald-50 border border-emerald-200 text-emerald-800 px-4 py-2 rounded-lg text-xs">{feedback}</div>}

      <div className="bg-white border border-slate-200 rounded-xl shadow-sm overflow-x-auto">
        <table className="min-w-full text-xs">
          <thead className="bg-slate-50 text-slate-600 uppercase">
            <tr>
              <th className="px-3 py-2.5 text-left">Alert ID</th>
              <th className="px-3 py-2.5 text-left">Category & Reason</th>
              <th className="px-3 py-2.5 text-left">Account</th>
              <th className="px-3 py-2.5 text-right">Amount</th>
              <th className="px-3 py-2.5 text-left">Severity / Status</th>
              <th className="px-3 py-2.5 text-left">Analyst</th>
              <th className="px-3 py-2.5 text-right">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading ? (
              <tr><td colSpan={7} className="px-4 py-8 text-center text-slate-500">Loading fraud alerts...</td></tr>
            ) : alerts.length === 0 ? (
              <tr><td colSpan={7} className="px-4 py-8 text-center text-slate-500">No alerts match filter.</td></tr>
            ) : (
              alerts.map((a) => {
                const sev = getSeverityStyle(a.riskLevel);
                return (
                  <tr key={a.id} className="hover:bg-slate-50">
                    <td className="px-3 py-2.5 font-mono font-bold">#{a.id}</td>
                    <td className="px-3 py-2.5">
                      <div className="font-semibold text-slate-900">{a.alertCategory || 'FRAUD_ALERT'}</div>
                      <div className="text-slate-500 max-w-sm truncate">{a.reason}</div>
                    </td>
                    <td className="px-3 py-2.5 font-mono text-slate-700">{a.maskedAccount}</td>
                    <td className="px-3 py-2.5 text-right font-semibold">{formatInr(a.amount)}</td>
                    <td className="px-3 py-2.5 space-x-1">
                      <span className={`px-2 py-0.5 rounded-full border font-semibold ${sev.bg} ${sev.text} ${sev.border}`}>{a.riskLevel}</span>
                      <span className="px-2 py-0.5 rounded bg-slate-100 text-slate-700">{a.status}</span>
                    </td>
                    <td className="px-3 py-2.5 text-slate-600">{a.assignedAnalyst || 'Unassigned'}</td>
                    <td className="px-3 py-2.5 text-right space-x-1 whitespace-nowrap">
                      <button
                        onClick={() => openInvestigation(a)}
                        className="px-2 py-1 rounded bg-indigo-600 text-white font-semibold hover:bg-indigo-700"
                      >
                        Open Case
                      </button>
                      <button
                        onClick={() => {
                          setSelected(a);
                          setActionStatus('UNDER_REVIEW');
                        }}
                        className="px-2 py-1 rounded border border-slate-300 text-slate-700 hover:bg-slate-100"
                      >
                        Manage
                      </button>
                    </td>
                  </tr>
                );
              })
            )}
          </tbody>
        </table>
      </div>

      {selected && (
        <div className="fixed inset-0 z-50 bg-slate-900/50 flex items-center justify-center p-4">
          <form onSubmit={handleSubmitAction} className="bg-white rounded-xl max-w-md w-full p-5 shadow-xl space-y-3">
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-bold">Manage Fraud Alert #{selected.id}</h3>
              <button type="button" onClick={() => setSelected(null)}><X className="w-4 h-4 text-slate-500" /></button>
            </div>
            <div className="text-xs">
              <label className="block font-semibold text-slate-700 mb-1">Decision / Workflow State</label>
              <select value={actionStatus} onChange={(e) => setActionStatus(e.target.value)} className="w-full border rounded-lg px-2.5 py-2">
                <option value="UNDER_REVIEW">Claim & Mark Under Review</option>
                <option value="ESCALATED">Escalate to Fraud / Compliance Committee</option>
                <option value="DISMISSED">Mark False Positive (Dismiss with Reason)</option>
                <option value="RESOLVED">Resolve Verified Alert</option>
              </select>
            </div>
            <div className="text-xs">
              <label className="block font-semibold text-slate-700 mb-1">
                <Link2 className="w-3.5 h-3.5 inline mr-1" /> Link Related Alert IDs (optional CSV)
              </label>
              <input
                value={linkedIds}
                onChange={(e) => setLinkedIds(e.target.value)}
                placeholder="e.g. 12,15"
                className="w-full border rounded-lg px-2.5 py-1.5"
              />
            </div>
            <div className="text-xs">
              <label className="block font-semibold text-slate-700 mb-1">Documented Justification (Mandatory)</label>
              <textarea
                required
                minLength={5}
                value={reason}
                onChange={(e) => setReason(e.target.value)}
                rows={3}
                placeholder="Explain evidence checked or false-positive reasoning..."
                className="w-full border rounded-lg px-2.5 py-2"
              />
            </div>
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setSelected(null)} className="px-3 py-1.5 text-xs border rounded-lg">Cancel</button>
              <button type="submit" className="px-4 py-1.5 text-xs font-semibold bg-slate-900 text-white rounded-lg">Save Action</button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
};
