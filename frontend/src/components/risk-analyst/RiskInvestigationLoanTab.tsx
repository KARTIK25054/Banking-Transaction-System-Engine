import React, { useEffect, useState } from 'react';
import { Download, FilePlus2, FileText, Paperclip, Plus, Send, ShieldAlert, X } from 'lucide-react';
import { riskAnalystApi } from '../../services/api';
import { RiskCaseItem } from '../../types';
import { CASE_STATUS_STYLES, VALID_CASE_TRANSITIONS, formatDateTime, formatInr, getSeverityStyle } from './riskFormatters';

export const RiskInvestigationsTab: React.FC<{
  branchCode?: string;
  initialCaseId?: string | null;
  presetStatus?: string;
  mineOnlyDefault?: boolean;
}> = ({ branchCode, initialCaseId, presetStatus, mineOnlyDefault = false }) => {
  const [cases, setCases] = useState<RiskCaseItem[]>([]);
  const [statusFilter, setStatusFilter] = useState(presetStatus || '');
  const [mineOnly, setMineOnly] = useState(mineOnlyDefault);
  const [workspace, setWorkspace] = useState<any | null>(null);
  const [showCreate, setShowCreate] = useState(false);
  const [createForm, setCreateForm] = useState({
    title: '',
    customerNumber: '',
    accountNumber: '',
    riskCategory: 'UNUSUAL_ACTIVITY',
    severity: 'HIGH',
    initialFindings: '',
  });
  const [noteText, setNoteText] = useState('');
  const [noteType, setNoteType] = useState('NOTE');
  const [transitionReason, setTransitionReason] = useState('');
  const [findingsInput, setFindingsInput] = useState('');
  const [uploadDesc, setUploadDesc] = useState('');
  const [uploadFile, setUploadFile] = useState<File | null>(null);
  const [msg, setMsg] = useState<string | null>(null);

  useEffect(() => {
    if (presetStatus !== undefined) setStatusFilter(presetStatus);
  }, [presetStatus]);

  useEffect(() => {
    setMineOnly(mineOnlyDefault);
  }, [mineOnlyDefault]);

  const loadCases = async () => {
    const res = await riskAnalystApi.searchCases({
      branchCode,
      status: statusFilter || undefined,
      mineOnly,
      page: 0,
      size: 30,
    });
    setCases(res.content || []);
  };

  const openWorkspace = async (caseId: string) => {
    const ws = await riskAnalystApi.getCaseWorkspace(caseId);
    setWorkspace(ws);
    setFindingsInput(ws.findings || '');
  };

  useEffect(() => {
    loadCases();
  }, [branchCode, statusFilter, mineOnly]);

  useEffect(() => {
    if (initialCaseId) {
      openWorkspace(initialCaseId);
    }
  }, [initialCaseId]);

  const handleCreateCase = async (e: React.FormEvent) => {
    e.preventDefault();
    const created = await riskAnalystApi.createCase({
      title: createForm.title,
      customerNumber: createForm.customerNumber || undefined,
      accountNumber: createForm.accountNumber || undefined,
      riskCategory: createForm.riskCategory,
      severity: createForm.severity,
      initialFindings: createForm.initialFindings || undefined,
    });
    setShowCreate(false);
    setCreateForm({ title: '', customerNumber: '', accountNumber: '', riskCategory: 'UNUSUAL_ACTIVITY', severity: 'HIGH', initialFindings: '' });
    setMsg(`Created case ${created.caseId}`);
    await loadCases();
    await openWorkspace(created.caseId);
  };

  const handleTransition = async (targetStatus: string) => {
    if (!workspace?.caseId) return;
    const reason = transitionReason.trim() || `Transitioned status to ${targetStatus} via investigation workbench`;
    await riskAnalystApi.transitionCase(workspace.caseId, {
      status: targetStatus,
      findings: findingsInput || undefined,
      reason,
      escalateTo: targetStatus === 'ESCALATED' ? 'FRAUD_AND_COMPLIANCE_COMMITTEE' : undefined,
    });
    setTransitionReason('');
    setMsg(`Case ${workspace.caseId} transitioned -> ${targetStatus}`);
    await loadCases();
    await openWorkspace(workspace.caseId);
  };

  const handleAddNote = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!workspace?.caseId || !noteText.trim()) return;
    await riskAnalystApi.addCaseNote(workspace.caseId, noteText, noteType);
    setNoteText('');
    await openWorkspace(workspace.caseId);
  };

  const handleUploadEvidence = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!workspace?.caseId || !uploadFile) return;
    await riskAnalystApi.uploadCaseEvidence(workspace.caseId, uploadFile, uploadDesc || uploadFile.name);
    setUploadFile(null);
    setUploadDesc('');
    setMsg('Evidence artifact uploaded and hash-verified');
    await openWorkspace(workspace.caseId);
  };

  const handleDownload = async (evidenceId: string, fileName: string) => {
    const blob = await riskAnalystApi.downloadEvidenceBlob(evidenceId);
    const url = window.URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = fileName;
    a.click();
    window.URL.revokeObjectURL(url);
  };

  const activeCase = workspace;
  const allowedNext = activeCase ? VALID_CASE_TRANSITIONS[activeCase.status] || [] : [];

  return (
    <div className="space-y-4">
      <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm flex flex-col md:flex-row md:items-center md:justify-between gap-3">
        <div>
          <h2 className="text-base font-bold text-slate-900">Risk Investigation Case Management</h2>
          <p className="text-xs text-slate-500">
            Enforced state machine: NEW → ASSIGNED → UNDER_INVESTIGATION → AWAITING_INFORMATION → ESCALATED → RESOLVED → CLOSED
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <label className="inline-flex items-center gap-1.5 text-xs font-medium text-slate-700 px-2.5 py-1.5 border rounded-lg bg-slate-50">
            <input type="checkbox" checked={mineOnly} onChange={(e) => setMineOnly(e.target.checked)} />
            My Cases Only
          </label>
          <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className="px-2.5 py-1.5 text-xs border rounded-lg">
            <option value="">All Statuses</option>
            <option value="NEW">NEW</option>
            <option value="ASSIGNED">ASSIGNED</option>
            <option value="UNDER_INVESTIGATION">UNDER_INVESTIGATION</option>
            <option value="AWAITING_INFORMATION">AWAITING_INFORMATION</option>
            <option value="ESCALATED">ESCALATED</option>
            <option value="RESOLVED">RESOLVED</option>
            <option value="CLOSED">CLOSED</option>
          </select>
          <button
            onClick={() => setShowCreate(true)}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-semibold bg-indigo-600 text-white rounded-lg hover:bg-indigo-700"
          >
            <FilePlus2 className="w-3.5 h-3.5" /> New Case
          </button>
        </div>
      </div>

      {msg && <div className="bg-emerald-50 border border-emerald-200 text-emerald-800 px-4 py-2 rounded-lg text-xs">{msg}</div>}

      <div className="grid grid-cols-1 xl:grid-cols-12 gap-5">
        {/* Left: Case List */}
        <div className="xl:col-span-5 bg-white border border-slate-200 rounded-xl shadow-sm overflow-hidden divide-y divide-slate-100">
          {cases.length === 0 ? (
            <div className="p-8 text-center text-xs text-slate-500">No investigation cases match the selected criteria.</div>
          ) : (
            cases.map((c) => {
              const sev = getSeverityStyle(c.severity);
              const isSelected = activeCase?.caseId === c.caseId;
              return (
                <button
                  key={c.caseId}
                  onClick={() => openWorkspace(c.caseId)}
                  className={`w-full text-left p-4 hover:bg-slate-50 transition ${isSelected ? 'bg-indigo-50/60 border-l-4 border-l-indigo-600' : ''}`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-mono text-xs font-bold text-slate-900">{c.caseId}</span>
                    <span className={`px-2 py-0.5 text-[11px] rounded-full border font-semibold ${sev.bg} ${sev.text} ${sev.border}`}>
                      {c.severity}
                    </span>
                  </div>
                  <div className="text-xs font-semibold text-slate-800 mt-1">{c.title}</div>
                  <div className="mt-2 flex items-center justify-between text-[11px] text-slate-500">
                    <span className={`px-2 py-0.5 rounded border ${CASE_STATUS_STYLES[c.status] || ''}`}>{c.status}</span>
                    <span>Analyst: {c.assignedAnalyst || 'Unassigned'}</span>
                  </div>
                </button>
              );
            })
          )}
        </div>

        {/* Right: Case Workspace */}
        <div className="xl:col-span-7 bg-white border border-slate-200 rounded-xl shadow-sm p-5 space-y-4">
          {!activeCase ? (
            <div className="py-16 text-center text-xs text-slate-500">
              Select a case on the left to inspect timeline notes, upload evidence artifacts, and transition investigation status.
            </div>
          ) : (
            <>
              <div className="flex items-start justify-between border-b border-slate-200 pb-3">
                <div>
                  <div className="flex items-center gap-2">
                    <span className="font-mono text-sm font-bold text-indigo-700">{activeCase.caseId}</span>
                    <span className={`px-2 py-0.5 text-xs rounded border font-semibold ${CASE_STATUS_STYLES[activeCase.status] || ''}`}>
                      {activeCase.status}
                    </span>
                  </div>
                  <h3 className="text-base font-bold text-slate-900 mt-1">{activeCase.title}</h3>
                  <p className="text-xs text-slate-500 mt-0.5">
                    Customer: {activeCase.customerNumber || '—'} • Account: {activeCase.maskedAccount || '—'} • SLA Deadline: {formatDateTime(activeCase.deadlineAt)}
                  </p>
                </div>
              </div>

              {/* State Transitions & Findings */}
              <div className="bg-slate-50 border border-slate-200 rounded-lg p-3.5 space-y-2.5 text-xs">
                <label className="block font-semibold text-slate-800">Findings & Assessment Summary</label>
                <textarea
                  value={findingsInput}
                  onChange={(e) => setFindingsInput(e.target.value)}
                  rows={2}
                  className="w-full border rounded-lg px-2.5 py-1.5 bg-white"
                  placeholder="Record verified evidence findings..."
                />
                <input
                  value={transitionReason}
                  onChange={(e) => setTransitionReason(e.target.value)}
                  placeholder="Audit justification for state transition (min 5 chars)..."
                  className="w-full border rounded-lg px-2.5 py-1.5 bg-white"
                />
                <div className="flex flex-wrap gap-1.5 pt-1">
                  {allowedNext.length === 0 ? (
                    <span className="text-slate-500 italic">Case is CLOSED (no further transitions).</span>
                  ) : (
                    allowedNext.map((st) => (
                      <button
                        key={st}
                        onClick={() => handleTransition(st)}
                        className={`px-2.5 py-1 rounded font-semibold text-white ${
                          st === 'ESCALATED' ? 'bg-red-600 hover:bg-red-700' : 'bg-slate-900 hover:bg-slate-800'
                        }`}
                      >
                        Move → {st}
                      </button>
                    ))
                  )}
                </div>
              </div>

              {/* Notes Stream */}
              <div className="space-y-2">
                <h4 className="text-xs font-bold uppercase tracking-wide text-slate-700 flex items-center gap-1.5">
                  <FileText className="w-3.5 h-3.5" /> Investigation Timeline & Notes ({workspace.notes?.length || 0})
                </h4>
                <div className="max-h-48 overflow-y-auto space-y-2 border border-slate-100 rounded-lg p-2.5 bg-slate-50">
                  {(workspace.notes || []).map((n: any) => (
                    <div key={n.id} className="bg-white border border-slate-200 rounded p-2 text-xs">
                      <div className="flex justify-between font-semibold text-slate-800">
                        <span>{n.authorUsername} ({n.noteType})</span>
                        <span className="text-[11px] text-slate-400">{formatDateTime(n.createdAt)}</span>
                      </div>
                      <p className="text-slate-600 mt-1">{n.content}</p>
                    </div>
                  ))}
                </div>
                <form onSubmit={handleAddNote} className="flex gap-2">
                  <select value={noteType} onChange={(e) => setNoteType(e.target.value)} className="px-2 py-1.5 text-xs border rounded-lg">
                    <option value="NOTE">NOTE</option>
                    <option value="FINDING">FINDING</option>
                    <option value="ESCALATION_MEMO">ESCALATION_MEMO</option>
                  </select>
                  <input
                    value={noteText}
                    onChange={(e) => setNoteText(e.target.value)}
                    placeholder="Append timestamped investigator note..."
                    className="flex-1 px-2.5 py-1.5 text-xs border rounded-lg"
                  />
                  <button type="submit" className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-semibold bg-indigo-600 text-white rounded-lg">
                    <Send className="w-3 h-3" /> Add
                  </button>
                </form>
              </div>

              {/* Evidence Artifacts */}
              <div className="space-y-2 border-t border-slate-200 pt-3">
                <h4 className="text-xs font-bold uppercase tracking-wide text-slate-700 flex items-center gap-1.5">
                  <Paperclip className="w-3.5 h-3.5" /> Evidence Locker ({workspace.evidence?.length || 0})
                </h4>
                <div className="space-y-1.5">
                  {(workspace.evidence || []).map((ev: any) => (
                    <div key={ev.evidenceId} className="flex items-center justify-between text-xs border border-slate-200 rounded-lg px-3 py-2 bg-slate-50">
                      <div>
                        <span className="font-semibold text-slate-800">{ev.fileName}</span>
                        <span className="text-slate-500 ml-2">({Math.round((ev.fileSize || 0) / 1024)} KB • by {ev.uploadedBy})</span>
                      </div>
                      <button
                        onClick={() => handleDownload(ev.evidenceId, ev.fileName)}
                        className="inline-flex items-center gap-1 text-indigo-700 font-semibold hover:underline"
                      >
                        <Download className="w-3.5 h-3.5" /> Download
                      </button>
                    </div>
                  ))}
                </div>
                <form onSubmit={handleUploadEvidence} className="flex flex-wrap items-center gap-2 text-xs pt-1">
                  <input type="file" onChange={(e) => setUploadFile(e.target.files?.[0] || null)} className="text-xs" />
                  <input
                    value={uploadDesc}
                    onChange={(e) => setUploadDesc(e.target.value)}
                    placeholder="Document description..."
                    className="flex-1 px-2.5 py-1.5 border rounded-lg"
                  />
                  <button
                    type="submit"
                    disabled={!uploadFile}
                    className="inline-flex items-center gap-1 px-3 py-1.5 font-semibold bg-slate-900 text-white rounded-lg disabled:opacity-40"
                  >
                    <Plus className="w-3.5 h-3.5" /> Upload Artifact
                  </button>
                </form>
              </div>
            </>
          )}
        </div>
      </div>

      {/* Create Case Modal */}
      {showCreate && (
        <div className="fixed inset-0 z-50 bg-slate-900/50 flex items-center justify-center p-4">
          <form onSubmit={handleCreateCase} className="bg-white rounded-xl max-w-md w-full p-5 shadow-xl space-y-3">
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-bold">Open Formal Risk Investigation Case</h3>
              <button type="button" onClick={() => setShowCreate(false)}><X className="w-4 h-4" /></button>
            </div>
            <input
              required
              minLength={5}
              value={createForm.title}
              onChange={(e) => setCreateForm({ ...createForm, title: e.target.value })}
              placeholder="Case title..."
              className="w-full border rounded-lg px-2.5 py-2 text-xs"
            />
            <div className="grid grid-cols-2 gap-2 text-xs">
              <input
                value={createForm.customerNumber}
                onChange={(e) => setCreateForm({ ...createForm, customerNumber: e.target.value })}
                placeholder="Customer # (e.g. CUST0001)"
                className="border rounded-lg px-2.5 py-1.5"
              />
              <input
                value={createForm.accountNumber}
                onChange={(e) => setCreateForm({ ...createForm, accountNumber: e.target.value })}
                placeholder="Account # (optional)"
                className="border rounded-lg px-2.5 py-1.5"
              />
            </div>
            <div className="grid grid-cols-2 gap-2 text-xs">
              <select
                value={createForm.riskCategory}
                onChange={(e) => setCreateForm({ ...createForm, riskCategory: e.target.value })}
                className="border rounded-lg px-2 py-1.5"
              >
                <option value="UNUSUAL_ACTIVITY">UNUSUAL_ACTIVITY</option>
                <option value="POTENTIAL_ATO">POTENTIAL_ATO</option>
                <option value="LOAN_FRAUD_SUSPICION">LOAN_FRAUD_SUSPICION</option>
                <option value="AML_STRUCTURING">AML_STRUCTURING</option>
              </select>
              <select
                value={createForm.severity}
                onChange={(e) => setCreateForm({ ...createForm, severity: e.target.value })}
                className="border rounded-lg px-2 py-1.5"
              >
                <option value="CRITICAL">CRITICAL</option>
                <option value="HIGH">HIGH</option>
                <option value="MEDIUM">MEDIUM</option>
              </select>
            </div>
            <textarea
              value={createForm.initialFindings}
              onChange={(e) => setCreateForm({ ...createForm, initialFindings: e.target.value })}
              rows={3}
              placeholder="Initial observations..."
              className="w-full border rounded-lg px-2.5 py-2 text-xs"
            />
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setShowCreate(false)} className="px-3 py-1.5 text-xs border rounded-lg">Cancel</button>
              <button type="submit" className="px-4 py-1.5 text-xs font-semibold bg-indigo-600 text-white rounded-lg">Create Case</button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
};

export const RiskLoanTab: React.FC<{
  branchCode?: string;
  presetFilter?: string;
}> = ({ branchCode, presetFilter }) => {
  const [loans, setLoans] = useState<any[]>([]);
  const [filterRisk, setFilterRisk] = useState(presetFilter || '');
  const [escalateLoan, setEscalateLoan] = useState<any | null>(null);
  const [reason, setReason] = useState('');
  const [msg, setMsg] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    if (presetFilter !== undefined) setFilterRisk(presetFilter);
  }, [presetFilter]);

  const load = async () => {
    setLoading(true);
    try {
      const res = await riskAnalystApi.getLoans(branchCode, filterRisk || undefined);
      setLoans(res || []);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, [branchCode, filterRisk]);

  const handleEscalate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!escalateLoan) return;
    const res = await riskAnalystApi.escalateLoan(escalateLoan.loanId, reason);
    setMsg(`Escalation ${res.escalationRef} created for Loan ${escalateLoan.loanId}.`);
    setEscalateLoan(null);
    setReason('');
    await load();
  };

  return (
    <div className="space-y-4">
      <div className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm flex flex-col md:flex-row md:items-center md:justify-between gap-3">
        <div>
          <h2 className="text-base font-bold text-slate-900">Loan Portfolio Risk & Underwriting Alerts</h2>
          <p className="text-xs text-slate-500">
            Detect incomplete verification, disproportionate debt exposure, and overdue repayment risk. Risk Analysts escalate suspicious loans without overriding credit approvals.
          </p>
        </div>
        <select value={filterRisk} onChange={(e) => setFilterRisk(e.target.value)} className="px-3 py-1.5 text-xs border rounded-lg">
          <option value="">All Loans</option>
          <option value="CRITICAL">Critical Risk Loans</option>
          <option value="HIGH">High Risk Loans</option>
          <option value="MEDIUM">Medium Risk Loans</option>
        </select>
      </div>

      {msg && <div className="bg-emerald-50 border border-emerald-200 text-emerald-800 px-4 py-2 rounded-lg text-xs">{msg}</div>}

      <div className="bg-white border border-slate-200 rounded-xl shadow-sm overflow-x-auto">
        <table className="min-w-full text-xs">
          <thead className="bg-slate-50 text-slate-600 uppercase">
            <tr>
              <th className="px-3 py-2.5 text-left">Loan ID</th>
              <th className="px-3 py-2.5 text-left">Applicant / KYC</th>
              <th className="px-3 py-2.5 text-right">Amount / Overdue EMIs</th>
              <th className="px-3 py-2.5 text-left">Status</th>
              <th className="px-3 py-2.5 text-left">Risk Tier & Indicators</th>
              <th className="px-3 py-2.5 text-right">Action</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading ? (
              <tr><td colSpan={6} className="px-4 py-8 text-center text-slate-500">Evaluating loan exposures...</td></tr>
            ) : loans.length === 0 ? (
              <tr><td colSpan={6} className="px-4 py-8 text-center text-slate-500">No loans match criteria.</td></tr>
            ) : (
              loans.map((l) => {
                const sev = getSeverityStyle(l.riskClassification);
                return (
                  <tr key={l.loanId} className="hover:bg-slate-50">
                    <td className="px-3 py-2.5 font-mono font-bold text-slate-800">
                      <div>{l.loanId}</div>
                      <div className="text-[11px] font-sans text-slate-500">{l.loanCategory}</div>
                    </td>
                    <td className="px-3 py-2.5">
                      <div className="font-semibold text-slate-900">{l.customerNumber}</div>
                      <div className="text-[11px] text-slate-500">KYC: {l.verificationStatus}</div>
                    </td>
                    <td className="px-3 py-2.5 text-right">
                      <div className="font-bold text-slate-900">{formatInr(l.amount)}</div>
                      <div className="text-[11px] text-slate-500">Overdue EMIs: {l.overdueInstallments ?? 0}</div>
                    </td>
                    <td className="px-3 py-2.5">
                      <span className="px-2 py-0.5 rounded bg-slate-100 font-medium">{l.status}</span>
                    </td>
                    <td className="px-3 py-2.5">
                      <span className={`px-2 py-0.5 rounded-full border font-semibold ${sev.bg} ${sev.text} ${sev.border}`}>
                        {l.riskClassification} ({l.riskScore})
                      </span>
                      <div className="text-[11px] text-amber-800 mt-1 max-w-xs">{l.riskIndicators}</div>
                    </td>
                    <td className="px-3 py-2.5 text-right">
                      <button
                        onClick={() => setEscalateLoan(l)}
                        className="inline-flex items-center gap-1 px-2.5 py-1 rounded bg-red-600 text-white font-semibold hover:bg-red-700"
                      >
                        <ShieldAlert className="w-3 h-3" /> Escalate Risk
                      </button>
                    </td>
                  </tr>
                );
              })
            )}
          </tbody>
        </table>
      </div>

      {escalateLoan && (
        <div className="fixed inset-0 z-50 bg-slate-900/50 flex items-center justify-center p-4">
          <form onSubmit={handleEscalate} className="bg-white rounded-xl max-w-md w-full p-5 shadow-xl space-y-3">
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-bold">Escalate Loan Risk — {escalateLoan.loanId}</h3>
              <button type="button" onClick={() => setEscalateLoan(null)}><X className="w-4 h-4" /></button>
            </div>
            <textarea
              required
              minLength={5}
              value={reason}
              onChange={(e) => setReason(e.target.value)}
              rows={3}
              placeholder="Document anomalous income/KYC/repayment indicators..."
              className="w-full border rounded-lg px-2.5 py-2 text-xs"
            />
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setEscalateLoan(null)} className="px-3 py-1.5 text-xs border rounded-lg">Cancel</button>
              <button type="submit" className="px-4 py-1.5 text-xs font-semibold bg-red-600 text-white rounded-lg">Send Escalation</button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
};
