import React, { useEffect, useState } from 'react';
import { Check, Download, FileSpreadsheet, Lock, Shield, Sliders, X } from 'lucide-react';
import { Link } from 'react-router-dom';
import { riskAnalystApi } from '../../services/api';
import { RiskAnalystProfileData } from '../../types';
import { formatDateTime } from './riskFormatters';

export const RiskRulesTab: React.FC<{ branchCode?: string }> = ({ branchCode }) => {
  const [rules, setRules] = useState<any[]>([]);
  const [requests, setRequests] = useState<any[]>([]);
  const [canApprove, setCanApprove] = useState(false);
  const [proposalModal, setProposalModal] = useState<any | null>(null);
  const [proposedThreshold, setProposedThreshold] = useState('');
  const [proposedEnabled, setProposedEnabled] = useState(true);
  const [justification, setJustification] = useState('');
  const [msg, setMsg] = useState<string | null>(null);

  const load = async () => {
    const res = await riskAnalystApi.getRules(branchCode);
    setRules(res.rules || []);
    setRequests(res.changeRequests || []);
    setCanApprove(Boolean(res.canApproveRuleChanges));
  };

  useEffect(() => {
    load();
  }, [branchCode]);

  const submitProposal = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!proposalModal) return;
    const res = await riskAnalystApi.proposeRuleChange(proposalModal.id, {
      proposedThreshold,
      proposedEnabled,
      justification,
    });
    setMsg(`Proposal ${res.requestRef} submitted for Admin / Risk Lead sign-off.`);
    setProposalModal(null);
    setJustification('');
    await load();
  };

  const handleDecision = async (requestRef: string, decision: 'APPROVED' | 'REJECTED') => {
    await riskAnalystApi.decideRuleChange(requestRef, decision, `Admin ${decision} via rule governance panel`);
    setMsg(`Proposal ${requestRef} marked ${decision}`);
    await load();
  };

  return (
    <div className="space-y-5">
      <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm">
        <div className="flex items-center gap-2">
          <Sliders className="w-4 h-4 text-slate-700" />
          <h2 className="text-base font-bold text-slate-900">Risk & Fraud Detection Rules (Controlled Governance)</h2>
        </div>
        <p className="text-xs text-slate-500 mt-1">
          Analysts inspect active engine rules, trigger volume, and false-positive effectiveness rates. Direct rule edits require Admin dual-control approval via change requests.
        </p>
      </div>

      {msg && <div className="bg-emerald-50 border border-emerald-200 text-emerald-800 px-4 py-2 rounded-lg text-xs">{msg}</div>}

      <div className="bg-white border border-slate-200 rounded-xl shadow-sm overflow-x-auto">
        <table className="min-w-full text-xs">
          <thead className="bg-slate-50 text-slate-600 uppercase">
            <tr>
              <th className="px-3 py-2.5 text-left">Rule Code</th>
              <th className="px-3 py-2.5 text-left">Name & Category</th>
              <th className="px-3 py-2.5 text-left">Threshold</th>
              <th className="px-3 py-2.5 text-center">Status</th>
              <th className="px-3 py-2.5 text-center">Triggered / Confirmed / FP Rate</th>
              <th className="px-3 py-2.5 text-right">Governance</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {rules.map((r) => (
              <tr key={r.id} className="hover:bg-slate-50">
                <td className="px-3 py-2.5 font-mono font-bold text-slate-800">{r.ruleCode}</td>
                <td className="px-3 py-2.5">
                  <div className="font-semibold text-slate-900">{r.ruleName}</div>
                  <div className="text-[11px] text-slate-500">{r.detectionCategory || r.category} • Severity: {r.severity}</div>
                </td>
                <td className="px-3 py-2.5 font-mono text-slate-700">{r.thresholdSummary || r.thresholdValue}</td>
                <td className="px-3 py-2.5 text-center">
                  <span className={`px-2 py-0.5 rounded font-semibold ${r.enabled ? 'bg-emerald-50 text-emerald-700' : 'bg-slate-200 text-slate-600'}`}>
                    {r.enabled ? 'ACTIVE' : 'DISABLED'}
                  </span>
                </td>
                <td className="px-3 py-2.5 text-center text-slate-700">
                  {r.triggeredCount ?? 0} triggers / {r.falsePositiveCount ?? 0} false positives
                </td>
                <td className="px-3 py-2.5 text-right">
                  <button
                    onClick={() => {
                      setProposalModal(r);
                      setProposedThreshold(r.thresholdSummary || r.thresholdValue || '');
                      setProposedEnabled(Boolean(r.enabled));
                    }}
                    className="px-2.5 py-1 rounded border border-indigo-300 text-indigo-700 font-semibold hover:bg-indigo-50"
                  >
                    Propose Change
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {/* Change Requests */}
      <div className="bg-white border border-slate-200 rounded-xl shadow-sm overflow-hidden">
        <div className="px-4 py-3 border-b border-slate-200 flex items-center justify-between">
          <h3 className="text-sm font-bold text-slate-900">Rule Threshold Change Proposals</h3>
          {!canApprove && (
            <span className="inline-flex items-center gap-1 text-[11px] text-amber-800 bg-amber-50 px-2 py-0.5 rounded border border-amber-200">
              <Lock className="w-3 h-3" /> Approval restricted to Risk Lead / Admin
            </span>
          )}
        </div>
        <div className="overflow-x-auto">
          <table className="min-w-full text-xs">
            <thead className="bg-slate-50 text-slate-600 uppercase">
              <tr>
                <th className="px-3 py-2 text-left">Ref</th>
                <th className="px-3 py-2 text-left">Rule</th>
                <th className="px-3 py-2 text-left">Proposed Threshold</th>
                <th className="px-3 py-2 text-left">Requested By</th>
                <th className="px-3 py-2 text-left">Status</th>
                {canApprove && <th className="px-3 py-2 text-right">Admin Sign-off</th>}
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {requests.length === 0 ? (
                <tr><td colSpan={6} className="px-4 py-6 text-center text-slate-500">No pending or historical proposals.</td></tr>
              ) : (
                requests.map((req) => (
                  <tr key={req.requestRef}>
                    <td className="px-3 py-2 font-mono font-bold">{req.requestRef}</td>
                    <td className="px-3 py-2">{req.ruleCode}</td>
                    <td className="px-3 py-2 font-mono">{req.proposedThreshold} ({req.proposedEnabled ? 'ON' : 'OFF'})</td>
                    <td className="px-3 py-2">{req.requestedBy}</td>
                    <td className="px-3 py-2"><span className="px-2 py-0.5 rounded bg-slate-100 font-semibold">{req.status}</span></td>
                    {canApprove && (
                      <td className="px-3 py-2 text-right space-x-1">
                        {(req.status === 'PENDING' || req.status === 'PENDING_APPROVAL') && (
                          <>
                            <button onClick={() => handleDecision(req.requestRef, 'APPROVED')} className="px-2 py-1 rounded bg-emerald-600 text-white font-semibold">
                              <Check className="w-3 h-3 inline" /> Approve
                            </button>
                            <button onClick={() => handleDecision(req.requestRef, 'REJECTED')} className="px-2 py-1 rounded bg-red-600 text-white font-semibold">
                              Reject
                            </button>
                          </>
                        )}
                      </td>
                    )}
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      {proposalModal && (
        <div className="fixed inset-0 z-50 bg-slate-900/50 flex items-center justify-center p-4">
          <form onSubmit={submitProposal} className="bg-white rounded-xl max-w-md w-full p-5 shadow-xl space-y-3">
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-bold">Propose Change — {proposalModal.ruleCode}</h3>
              <button type="button" onClick={() => setProposalModal(null)}><X className="w-4 h-4" /></button>
            </div>
            <div className="text-xs">
              <label className="block font-semibold mb-1">Proposed Threshold Value</label>
              <input required value={proposedThreshold} onChange={(e) => setProposedThreshold(e.target.value)} className="w-full border rounded-lg px-2.5 py-1.5" />
            </div>
            <label className="flex items-center gap-2 text-xs">
              <input type="checkbox" checked={proposedEnabled} onChange={(e) => setProposedEnabled(e.target.checked)} />
              Keep Rule Enabled in Production Engine
            </label>
            <textarea
              required
              minLength={5}
              value={justification}
              onChange={(e) => setJustification(e.target.value)}
              rows={3}
              placeholder="Provide quantitative FP/recall justification..."
              className="w-full border rounded-lg px-2.5 py-2 text-xs"
            />
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setProposalModal(null)} className="px-3 py-1.5 text-xs border rounded-lg">Cancel</button>
              <button type="submit" className="px-4 py-1.5 text-xs font-semibold bg-indigo-600 text-white rounded-lg">Submit for Approval</button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
};

export const RiskReportsTab: React.FC<{
  branchCode?: string;
  defaultType?: string;
}> = ({ branchCode, defaultType = 'RISK_SUMMARY' }) => {
  const [type, setType] = useState(defaultType);
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [report, setReport] = useState<any | null>(null);

  const load = async () => {
    const res = await riskAnalystApi.getReport({
      branchCode,
      type,
      fromDate: fromDate || undefined,
      toDate: toDate || undefined,
    });
    setReport(res);
  };

  useEffect(() => {
    setType(defaultType);
  }, [defaultType]);

  useEffect(() => {
    load();
  }, [branchCode, type]);

  const exportCsv = async () => {
    const csv = await riskAnalystApi.exportReportCsv({
      branchCode,
      fromDate: fromDate || undefined,
      toDate: toDate || undefined,
    });
    const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' });
    const url = window.URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `risk-report-${branchCode || 'branch'}.csv`;
    a.click();
    window.URL.revokeObjectURL(url);
  };

  return (
    <div className="space-y-4">
      <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm flex flex-col lg:flex-row lg:items-center lg:justify-between gap-3">
        <div>
          <h2 className="text-base font-bold text-slate-900 flex items-center gap-2">
            <FileSpreadsheet className="w-4 h-4 text-emerald-700" /> Risk Analytics & Masked Regulatory Reports
          </h2>
          <p className="text-xs text-slate-500">All exported CSVs mask customer account numbers (****XXXX) in compliance with PII controls.</p>
        </div>
        <div className="flex flex-wrap items-center gap-2 text-xs">
          <select value={type} onChange={(e) => setType(e.target.value)} className="border rounded-lg px-2.5 py-1.5">
            <option value="RISK_SUMMARY">Daily / Period Risk Summary</option>
            <option value="SUSPICIOUS_ACTIVITY">Suspicious Activity Report</option>
            <option value="FRAUD_TREND">Fraud Trend Report</option>
            <option value="CUSTOMER_RISK">Customer Risk Profile Report</option>
            <option value="LOAN_RISK">Loan Portfolio Risk Report</option>
            <option value="COMPLIANCE_AUDIT">Compliance Escalation Audit</option>
          </select>
          <input type="date" value={fromDate} onChange={(e) => setFromDate(e.target.value)} className="border rounded-lg px-2 py-1.5" />
          <input type="date" value={toDate} onChange={(e) => setToDate(e.target.value)} className="border rounded-lg px-2 py-1.5" />
          <button onClick={load} className="px-3 py-1.5 bg-slate-900 text-white rounded-lg font-semibold">Generate</button>
          <button onClick={exportCsv} className="inline-flex items-center gap-1 px-3 py-1.5 bg-emerald-700 text-white rounded-lg font-semibold">
            <Download className="w-3.5 h-3.5" /> Export Masked CSV
          </button>
        </div>
      </div>

      {report && (
        <div className="grid grid-cols-2 md:grid-cols-4 gap-4">
          {Object.entries(report.summary || report)
            .filter(([, val]) => typeof val === 'string' || typeof val === 'number')
            .map(([k, val]) => (
              <div key={k} className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm">
                <div className="text-[11px] uppercase font-semibold text-slate-500">{k}</div>
                <div className="text-xl font-bold text-slate-900 mt-1">{String(val)}</div>
              </div>
            ))}
        </div>
      )}
    </div>
  );
};

export const RiskAuditTab: React.FC<{ branchCode?: string }> = ({ branchCode }) => {
  const [logs, setLogs] = useState<any[]>([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    setLoading(true);
    riskAnalystApi
      .getAuditLogs(0, 40, branchCode)
      .then((res) => setLogs(res.content || []))
      .finally(() => setLoading(false));
  }, [branchCode]);

  return (
    <div className="bg-white border border-slate-200 rounded-xl shadow-sm overflow-hidden">
      <div className="px-4 py-3 border-b border-slate-200">
        <h2 className="text-base font-bold text-slate-900">Immutable Risk & Compliance Audit Trail</h2>
        <p className="text-xs text-slate-500">Every alert triage, case state change, evidence upload, restriction recommendation, and CSV export is logged.</p>
      </div>
      <div className="overflow-x-auto">
        <table className="min-w-full text-xs">
          <thead className="bg-slate-50 text-slate-600 uppercase">
            <tr>
              <th className="px-3 py-2 text-left">Audit ID</th>
              <th className="px-3 py-2 text-left">Actor / Role</th>
              <th className="px-3 py-2 text-left">Action</th>
              <th className="px-3 py-2 text-left">Entity</th>
              <th className="px-3 py-2 text-left">Reason / Details</th>
              <th className="px-3 py-2 text-left">Timestamp</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading ? (
              <tr><td colSpan={6} className="px-4 py-8 text-center text-slate-500">Loading audit logs...</td></tr>
            ) : logs.length === 0 ? (
              <tr><td colSpan={6} className="px-4 py-8 text-center text-slate-500">No risk audit events recorded yet.</td></tr>
            ) : (
              logs.map((l) => (
                <tr key={l.auditId} className="hover:bg-slate-50">
                  <td className="px-3 py-2 font-mono font-bold text-slate-700">{l.auditId}</td>
                  <td className="px-3 py-2">
                    <span className="font-semibold text-slate-900">{l.actorUsername}</span>
                    <div className="text-[11px] text-slate-400">{l.actorRole}</div>
                  </td>
                  <td className="px-3 py-2 font-semibold text-indigo-700">{l.actionType}</td>
                  <td className="px-3 py-2 font-mono">{l.entityType}: {l.entityRef}</td>
                  <td className="px-3 py-2 text-slate-600 max-w-sm truncate">{l.reason || l.details}</td>
                  <td className="px-3 py-2 text-slate-500">{formatDateTime(l.createdAt)}</td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
};

export const RiskProfileTab: React.FC<{ profile: RiskAnalystProfileData | null }> = ({ profile }) => {
  if (!profile) return null;
  return (
    <div className="bg-white border border-slate-200 rounded-xl p-6 shadow-sm space-y-5">
      <div className="flex flex-col md:flex-row md:items-center md:justify-between gap-4 border-b border-slate-200 pb-4">
        <div className="flex items-center gap-3">
          <div className="w-12 h-12 rounded-xl bg-slate-900 text-white flex items-center justify-center">
            <Shield className="w-6 h-6" />
          </div>
          <div>
            <h2 className="text-lg font-bold text-slate-900">{profile.username} — Risk Analyst Credentials</h2>
            <p className="text-xs text-slate-500">
              Analyst ID: {profile.analystId} • Employee ID: {profile.employeeId} • Branch: {profile.branchCode} ({profile.branchName})
            </p>
          </div>
        </div>
        <Link
          to="/security"
          className="inline-flex items-center gap-1.5 px-4 py-2 text-xs font-semibold rounded-lg bg-slate-900 text-white hover:bg-slate-800"
        >
          Manage MFA & Trusted Devices →
        </Link>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-3 gap-4 text-xs">
        <div className="bg-slate-50 border rounded-lg p-3.5">
          <div className="text-slate-500">Department & Scope</div>
          <div className="font-bold text-slate-900 mt-1">{profile.department}</div>
          <div className="text-slate-600 mt-0.5">
            {profile.crossBranchScope ? 'Cross-Branch Enterprise Surveillance' : `Assigned Branch Only (${profile.branchCode})`}
          </div>
        </div>
        <div className="bg-slate-50 border rounded-lg p-3.5">
          <div className="text-slate-500">Employment & Shift Status</div>
          <div className="font-bold text-slate-900 mt-1">{profile.employmentStatus}</div>
          <div className="text-emerald-700 font-semibold mt-0.5">{profile.shiftStatus}</div>
        </div>
        <div className="bg-slate-50 border rounded-lg p-3.5">
          <div className="text-slate-500">Granted Authorities</div>
          <div className="font-bold text-slate-900 mt-1">{profile.permissions.length} Fine-Grained Permissions</div>
          <div className="text-slate-600 mt-0.5">Roles: {profile.roles.join(', ')}</div>
        </div>
      </div>

      <div>
        <h3 className="text-xs font-bold uppercase tracking-wide text-slate-600 mb-2">Active Security Permissions</h3>
        <div className="flex flex-wrap gap-1.5">
          {profile.permissions.map((perm) => (
            <span key={perm} className="px-2 py-0.5 text-[11px] font-mono bg-slate-100 text-slate-700 border border-slate-200 rounded">
              {perm}
            </span>
          ))}
        </div>
      </div>
    </div>
  );
};
