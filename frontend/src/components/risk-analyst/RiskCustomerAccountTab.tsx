import React, { useEffect, useState } from 'react';
import { Info, RefreshCw, ShieldAlert, Snowflake, UserCheck, X } from 'lucide-react';
import { riskAnalystApi } from '../../services/api';
import { formatDateTime, getScoreColor, getSeverityStyle } from './riskFormatters';

export const RiskCustomersTab: React.FC<{
  branchCode?: string;
  presetLevel?: string;
}> = ({ branchCode, presetLevel }) => {
  const [rows, setRows] = useState<any[]>([]);
  const [riskLevel, setRiskLevel] = useState(presetLevel || '');
  const [q, setQ] = useState('');
  const [selected, setSelected] = useState<any | null>(null);
  const [assessTarget, setAssessTarget] = useState<any | null>(null);
  const [remark, setRemark] = useState('');
  const [msg, setMsg] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    if (presetLevel !== undefined) setRiskLevel(presetLevel);
  }, [presetLevel]);

  const load = async () => {
    setLoading(true);
    try {
      const res = await riskAnalystApi.getCustomers({
        branchCode,
        riskLevel: riskLevel || undefined,
        q: q || undefined,
      });
      setRows(res || []);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, [branchCode, riskLevel]);

  const handleAssess = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!assessTarget) return;
    await riskAnalystApi.assessCustomerRisk(assessTarget.customerNumber, remark);
    setMsg(`Recomputed explainable risk score for ${assessTarget.customerNumber}`);
    setAssessTarget(null);
    setRemark('');
    await load();
  };

  return (
    <div className="space-y-4">
      <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm flex flex-col md:flex-row md:items-center md:justify-between gap-3">
        <div>
          <h2 className="text-base font-bold text-slate-900">Customer Risk Assessment & Explainable Scoring</h2>
          <p className="text-xs text-slate-500">
            Transparent scoring derived strictly from KYC status, transaction anomaly rate, alert history, velocity, and loan exposure (no protected demographic attributes).
          </p>
        </div>
        <div className="flex gap-2">
          <input
            value={q}
            onChange={(e) => setQ(e.target.value)}
            onKeyDown={(e) => e.key === 'Enter' && load()}
            placeholder="Customer name or number..."
            className="px-3 py-1.5 text-xs border rounded-lg"
          />
          <select value={riskLevel} onChange={(e) => setRiskLevel(e.target.value)} className="px-2.5 py-1.5 text-xs border rounded-lg">
            <option value="">All Tiers</option>
            <option value="HIGH">HIGH</option>
            <option value="MEDIUM">MEDIUM</option>
            <option value="LOW">LOW</option>
          </select>
          <button onClick={load} className="px-3 py-1.5 text-xs font-semibold bg-slate-900 text-white rounded-lg">
            Search
          </button>
        </div>
      </div>

      {msg && <div className="bg-emerald-50 border border-emerald-200 text-emerald-800 px-4 py-2 rounded-lg text-xs">{msg}</div>}

      <div className="bg-white border border-slate-200 rounded-xl shadow-sm overflow-x-auto">
        <table className="min-w-full text-xs">
          <thead className="bg-slate-50 text-slate-600 uppercase">
            <tr>
              <th className="px-3 py-2.5 text-left">Customer</th>
              <th className="px-3 py-2.5 text-left">KYC Status</th>
              <th className="px-3 py-2.5 text-left">Risk Score</th>
              <th className="px-3 py-2.5 text-left">Risk Tier</th>
              <th className="px-3 py-2.5 text-left">Last Assessed</th>
              <th className="px-3 py-2.5 text-right">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading ? (
              <tr><td colSpan={6} className="px-4 py-8 text-center text-slate-500">Scoring customer profiles...</td></tr>
            ) : rows.length === 0 ? (
              <tr><td colSpan={6} className="px-4 py-8 text-center text-slate-500">No customers found.</td></tr>
            ) : (
              rows.map((c) => {
                const tier = getSeverityStyle(c.riskLevel);
                return (
                  <tr key={c.customerNumber} className="hover:bg-slate-50">
                    <td className="px-3 py-2.5">
                      <div className="font-semibold text-slate-900">{c.customerName}</div>
                      <div className="font-mono text-[11px] text-slate-500">{c.customerNumber} • {c.branchCode}</div>
                    </td>
                    <td className="px-3 py-2.5">
                      <span className={`px-2 py-0.5 rounded font-medium ${c.kycStatus === 'VERIFIED' ? 'bg-emerald-50 text-emerald-700' : 'bg-amber-50 text-amber-800'}`}>
                        {c.kycStatus}
                      </span>
                    </td>
                    <td className="px-3 py-2.5">
                      <span className={`px-2 py-0.5 rounded border font-bold ${getScoreColor(c.riskScore || 0)}`}>
                        {c.riskScore ?? 0} / 100
                      </span>
                    </td>
                    <td className="px-3 py-2.5">
                      <span className={`px-2 py-0.5 rounded-full border font-semibold ${tier.bg} ${tier.text} ${tier.border}`}>
                        {c.riskLevel}
                      </span>
                    </td>
                    <td className="px-3 py-2.5 text-slate-500">{formatDateTime(c.assessedAt)}</td>
                    <td className="px-3 py-2.5 text-right space-x-1 whitespace-nowrap">
                      <button
                        onClick={() => setSelected(c)}
                        className="inline-flex items-center gap-1 px-2 py-1 rounded border border-slate-300 text-slate-700 hover:bg-slate-100"
                      >
                        <Info className="w-3 h-3" /> Explain Factors
                      </button>
                      <button
                        onClick={() => setAssessTarget(c)}
                        className="inline-flex items-center gap-1 px-2 py-1 rounded bg-blue-600 text-white font-semibold hover:bg-blue-700"
                      >
                        <RefreshCw className="w-3 h-3" /> Recompute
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
        <div className="bg-slate-900 text-white rounded-xl p-5 space-y-3">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-bold flex items-center gap-2">
              <UserCheck className="w-4 h-4 text-emerald-400" />
              Explainable Risk Factors — {selected.customerName} ({selected.customerNumber})
            </h3>
            <button onClick={() => setSelected(null)} className="text-slate-400 hover:text-white"><X className="w-4 h-4" /></button>
          </div>
          <div className="grid grid-cols-2 md:grid-cols-5 gap-3 text-xs">
            <div className="bg-slate-800 p-3 rounded-lg">
              <div className="text-slate-400">KYC Verification Factor</div>
              <div className="text-lg font-bold">{selected.kycRiskScore ?? 0}</div>
            </div>
            <div className="bg-slate-800 p-3 rounded-lg">
              <div className="text-slate-400">Velocity Spike Factor</div>
              <div className="text-lg font-bold">{selected.velocityRiskScore ?? 0}</div>
            </div>
            <div className="bg-slate-800 p-3 rounded-lg">
              <div className="text-slate-400">Amount Anomaly Score</div>
              <div className="text-lg font-bold">{selected.amountAnomalyScore ?? 0}</div>
            </div>
            <div className="bg-slate-800 p-3 rounded-lg">
              <div className="text-slate-400">Failed Txn Factor</div>
              <div className="text-lg font-bold">{selected.failedTxnScore ?? 0}</div>
            </div>
            <div className="bg-slate-800 p-3 rounded-lg">
              <div className="text-slate-400">Alert History Score</div>
              <div className="text-lg font-bold">{selected.alertHistoryScore ?? 0}</div>
            </div>
          </div>
          {selected.explainableFactors && (
            <p className="text-xs text-slate-300 bg-slate-800/80 p-2.5 rounded-lg">
              Explainable Basis: {selected.explainableFactors}
            </p>
          )}
        </div>
      )}

      {assessTarget && (
        <div className="fixed inset-0 z-50 bg-slate-900/50 flex items-center justify-center p-4">
          <form onSubmit={handleAssess} className="bg-white rounded-xl max-w-md w-full p-5 shadow-xl space-y-3">
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-bold">Recompute Customer Risk — {assessTarget.customerNumber}</h3>
              <button type="button" onClick={() => setAssessTarget(null)}><X className="w-4 h-4" /></button>
            </div>
            <textarea
              value={remark}
              onChange={(e) => setRemark(e.target.value)}
              rows={3}
              placeholder="Optional analyst risk note or KYC observation..."
              className="w-full border rounded-lg px-2.5 py-2 text-xs"
            />
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setAssessTarget(null)} className="px-3 py-1.5 text-xs border rounded-lg">Cancel</button>
              <button type="submit" className="px-4 py-1.5 text-xs font-semibold bg-slate-900 text-white rounded-lg">Run Risk Model</button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
};

export const RiskAccountsTab: React.FC<{
  branchCode?: string;
  presetFilter?: string;
}> = ({ branchCode, presetFilter }) => {
  const [accounts, setAccounts] = useState<any[]>([]);
  const [filter, setFilter] = useState(presetFilter || '');
  const [modalAcc, setModalAcc] = useState<any | null>(null);
  const [actionType, setActionType] = useState<'FREEZE' | 'LIMIT_REDUCTION'>('FREEZE');
  const [riskLevel, setRiskLevel] = useState('HIGH');
  const [reason, setReason] = useState('');
  const [msg, setMsg] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    if (presetFilter !== undefined) setFilter(presetFilter);
  }, [presetFilter]);

  const load = async () => {
    setLoading(true);
    try {
      const res = await riskAnalystApi.getAccounts(branchCode, filter || undefined);
      setAccounts(res || []);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, [branchCode, filter]);

  const handleRecommend = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!modalAcc) return;
    const res = await riskAnalystApi.recommendAccountRestriction(modalAcc.accountNumber, {
      actionType,
      riskLevel,
      reason,
    });
    setMsg(`Restriction recommendation ${res.approvalRef} queued for Branch Manager / Admin Maker-Checker approval.`);
    setModalAcc(null);
    setReason('');
    await load();
  };

  return (
    <div className="space-y-4">
      <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm flex flex-col md:flex-row md:items-center md:justify-between gap-3">
        <div>
          <h2 className="text-base font-bold text-slate-900">Account Risk Monitoring & Maker-Checker Controls</h2>
          <p className="text-xs text-slate-500">
            Track frozen accounts, repeated alert triggers, dormancy indicators, and multi-account links. Analysts recommend restrictions through Maker-Checker approval.
          </p>
        </div>
        <select value={filter} onChange={(e) => setFilter(e.target.value)} className="px-3 py-1.5 text-xs border rounded-lg">
          <option value="">All Branch Accounts</option>
          <option value="FROZEN">Frozen Accounts</option>
          <option value="REPEATED_ALERTS">Accounts with Alerts</option>
          <option value="DORMANT">Dormant Activity (&gt;30d inactive)</option>
        </select>
      </div>

      {msg && <div className="bg-emerald-50 border border-emerald-200 text-emerald-800 px-4 py-2 rounded-lg text-xs">{msg}</div>}

      <div className="bg-white border border-slate-200 rounded-xl shadow-sm overflow-x-auto">
        <table className="min-w-full text-xs">
          <thead className="bg-slate-50 text-slate-600 uppercase">
            <tr>
              <th className="px-3 py-2.5 text-left">Account (Masked)</th>
              <th className="px-3 py-2.5 text-left">Customer</th>
              <th className="px-3 py-2.5 text-left">Status</th>
              <th className="px-3 py-2.5 text-center">Alerts</th>
              <th className="px-3 py-2.5 text-center">30d Txns</th>
              <th className="px-3 py-2.5 text-center">Linked Accts</th>
              <th className="px-3 py-2.5 text-left">Dormancy</th>
              <th className="px-3 py-2.5 text-right">Governance Action</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading ? (
              <tr><td colSpan={8} className="px-4 py-8 text-center text-slate-500">Loading monitored accounts...</td></tr>
            ) : accounts.length === 0 ? (
              <tr><td colSpan={8} className="px-4 py-8 text-center text-slate-500">No matching accounts.</td></tr>
            ) : (
              accounts.map((a) => (
                <tr key={a.accountNumber} className="hover:bg-slate-50">
                  <td className="px-3 py-2.5 font-mono font-bold text-slate-800">{a.maskedAccount}</td>
                  <td className="px-3 py-2.5">
                    <div className="font-semibold text-slate-900">{a.customerName}</div>
                    <div className="text-[11px] text-slate-500">{a.customerNumber}</div>
                  </td>
                  <td className="px-3 py-2.5">
                    <span className={`px-2 py-0.5 rounded font-semibold ${a.status === 'FROZEN' ? 'bg-cyan-100 text-cyan-800' : 'bg-emerald-50 text-emerald-700'}`}>
                      {a.status}
                    </span>
                  </td>
                  <td className="px-3 py-2.5 text-center font-bold text-red-700">{a.alertCount}</td>
                  <td className="px-3 py-2.5 text-center">{a.recent30dTxnCount}</td>
                  <td className="px-3 py-2.5 text-center">{a.linkedAccountsCount}</td>
                  <td className="px-3 py-2.5">
                    {a.dormantIndicator ? (
                      <span className="px-2 py-0.5 rounded bg-amber-50 text-amber-800 font-medium">DORMANT</span>
                    ) : (
                      <span className="text-slate-400">Active</span>
                    )}
                  </td>
                  <td className="px-3 py-2.5 text-right">
                    <button
                      onClick={() => setModalAcc(a)}
                      className="inline-flex items-center gap-1 px-2.5 py-1 rounded bg-slate-900 text-white font-semibold hover:bg-slate-800"
                    >
                      <Snowflake className="w-3 h-3" /> Recommend Restriction
                    </button>
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>

      {modalAcc && (
        <div className="fixed inset-0 z-50 bg-slate-900/50 flex items-center justify-center p-4">
          <form onSubmit={handleRecommend} className="bg-white rounded-xl max-w-md w-full p-5 shadow-xl space-y-3">
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-bold flex items-center gap-1.5">
                <ShieldAlert className="w-4 h-4 text-red-600" /> Recommend Account Restriction ({modalAcc.maskedAccount})
              </h3>
              <button type="button" onClick={() => setModalAcc(null)}><X className="w-4 h-4" /></button>
            </div>
            <p className="text-[11px] text-amber-800 bg-amber-50 border border-amber-200 p-2 rounded">
              Dual-control safeguard: Risk Analysts submit restriction recommendations to the Branch Manager / Admin approval queue rather than freezing funds unilaterally.
            </p>
            <div className="grid grid-cols-2 gap-2 text-xs">
              <div>
                <label className="block font-semibold mb-1">Recommendation Type</label>
                <select value={actionType} onChange={(e) => setActionType(e.target.value as any)} className="w-full border rounded-lg px-2 py-1.5">
                  <option value="FREEZE">Account Freeze</option>
                  <option value="LIMIT_REDUCTION">Daily Limit Reduction</option>
                </select>
              </div>
              <div>
                <label className="block font-semibold mb-1">Risk Level</label>
                <select value={riskLevel} onChange={(e) => setRiskLevel(e.target.value)} className="w-full border rounded-lg px-2 py-1.5">
                  <option value="CRITICAL">CRITICAL</option>
                  <option value="HIGH">HIGH</option>
                  <option value="MEDIUM">MEDIUM</option>
                </select>
              </div>
            </div>
            <div className="text-xs">
              <label className="block font-semibold mb-1">Justification & Case Reference</label>
              <textarea
                required
                minLength={5}
                value={reason}
                onChange={(e) => setReason(e.target.value)}
                rows={3}
                placeholder="Summarize suspicious indicators supporting restriction..."
                className="w-full border rounded-lg px-2.5 py-2"
              />
            </div>
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setModalAcc(null)} className="px-3 py-1.5 text-xs border rounded-lg">Cancel</button>
              <button type="submit" className="px-4 py-1.5 text-xs font-semibold bg-red-600 text-white rounded-lg">Queue Approval Request</button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
};
