import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { BarChart3, ClipboardList, UserCog, Download, ShieldCheck } from 'lucide-react';
import { branchManagerApi } from '../../services/api';
import { BranchAuditLogItem, BranchManagerProfileData, BranchSummaryData } from '../../types';
import { formatInr, formatDateTime, statusBadge } from './branchFormatters';
import { useAuth } from '../../context/AuthContext';
import { hasPermission } from '../../utils/rbac';

export const BranchReportsTab: React.FC = () => {
  const { user } = useAuth();
  const canExport = hasPermission(user, 'BRANCH_REPORT_EXPORT');

  const [reportType, setReportType] = useState('DAILY_BRANCH');
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [report, setReport] = useState<any | null>(null);
  const [loading, setLoading] = useState(false);

  const load = async () => {
    setLoading(true);
    try {
      const res = await branchManagerApi.getReport({
        reportType,
        fromDate: fromDate || undefined,
        toDate: toDate || undefined,
      });
      setReport(res);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, [reportType]);

  const handleExportCsv = async () => {
    const csvText = await branchManagerApi.exportReportCsv({ fromDate: fromDate || undefined, toDate: toDate || undefined });
    const blob = new Blob([csvText], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `branch-report-${report?.branchCode || 'branch'}.csv`;
    a.click();
    URL.revokeObjectURL(url);
  };

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-bold text-[#1B130D] flex items-center gap-2">
            <BarChart3 className="w-5 h-5 text-[#70411A]" /> Branch Reports &amp; Exports
          </h2>
          <p className="text-xs text-[#3F3124]">Authorized branch reports backed by live PostgreSQL aggregates</p>
        </div>
        <div className="flex flex-wrap gap-2 text-xs">
          <select value={reportType} onChange={(e) => setReportType(e.target.value)} className="rounded-xl border border-[#9A7C59] bg-white px-2.5 py-1.5">
            <option value="DAILY_BRANCH">Daily Branch Report</option>
            <option value="MONTHLY_BRANCH">Monthly Branch Report</option>
            <option value="TRANSACTIONS">Transaction Report</option>
            <option value="DEPOSITS_WITHDRAWALS">Deposits &amp; Withdrawals</option>
            <option value="LOAN_PERFORMANCE">Loan Performance</option>
            <option value="EMPLOYEE_PERFORMANCE">Employee Performance</option>
            <option value="CASH_RECONCILIATION">Cash Reconciliation</option>
            <option value="CUSTOMER_GROWTH">Customer Acquisition</option>
            <option value="RISK_COMPLIANCE">Risk &amp; Compliance</option>
          </select>
          <input type="date" value={fromDate} onChange={(e) => setFromDate(e.target.value)} className="rounded-xl border border-[#9A7C59] bg-white px-2.5 py-1.5" />
          <input type="date" value={toDate} onChange={(e) => setToDate(e.target.value)} className="rounded-xl border border-[#9A7C59] bg-white px-2.5 py-1.5" />
          <button type="button" onClick={load} className="px-3 py-1.5 rounded-xl bg-[#261D15] text-white font-semibold">Generate</button>
          {canExport && (
            <button type="button" onClick={handleExportCsv} className="inline-flex items-center gap-1 px-3 py-1.5 rounded-xl bg-[#70411A] text-white font-semibold">
              <Download className="w-3.5 h-3.5" /> Export CSV
            </button>
          )}
        </div>
      </div>

      {loading ? (
        <div className="p-6 text-center text-xs text-[#3F3124]">Generating report...</div>
      ) : report && (
        <div className="space-y-4">
          <div className="grid grid-cols-2 md:grid-cols-5 gap-3 text-xs">
            <div className="p-3 rounded-xl bg-[#E9D9C0] border border-[#CEB896]"><div className="text-[#3F3124]">Transactions</div><div className="text-lg font-bold">{report.transactionCount}</div></div>
            <div className="p-3 rounded-xl bg-[#E9D9C0] border border-[#CEB896]"><div className="text-[#3F3124]">Deposits</div><div className="text-lg font-bold text-emerald-800">{formatInr(report.depositVolume)}</div></div>
            <div className="p-3 rounded-xl bg-[#E9D9C0] border border-[#CEB896]"><div className="text-[#3F3124]">Withdrawals</div><div className="text-lg font-bold text-rose-800">{formatInr(report.withdrawalVolume)}</div></div>
            <div className="p-3 rounded-xl bg-[#E9D9C0] border border-[#CEB896]"><div className="text-[#3F3124]">Loan Volume</div><div className="text-lg font-bold text-[#70411A]">{formatInr(report.loanDisbursedVolume)}</div></div>
            <div className="p-3 rounded-xl bg-[#E9D9C0] border border-[#CEB896]"><div className="text-[#3F3124]">Customers</div><div className="text-lg font-bold">{report.customerCount}</div></div>
          </div>

          <div className="p-4 rounded-2xl bg-[#EFE2CE] border border-[#CEB896] text-xs space-y-2">
            <div className="font-bold">Report Rows ({(report.transactions || []).length} transactions)</div>
            <div className="overflow-x-auto max-h-64">
              <table className="w-full text-left">
                <thead className="text-[10px] uppercase text-[#3F3124] border-b border-[#D9C7AB]">
                  <tr><th className="py-1.5 pr-3">Txn ID</th><th className="py-1.5 pr-3">Type</th><th className="py-1.5 pr-3">Amount</th><th className="py-1.5 pr-3">Status</th><th className="py-1.5">By</th></tr>
                </thead>
                <tbody className="divide-y divide-[#D9C7AB]/60">
                  {(report.transactions || []).map((t: any) => (
                    <tr key={t.transactionId}>
                      <td className="py-1.5 pr-3 font-mono font-semibold text-[#70411A]">{t.transactionId}</td>
                      <td className="py-1.5 pr-3">{t.type}</td>
                      <td className="py-1.5 pr-3">{formatInr(t.amount)}</td>
                      <td className="py-1.5 pr-3">{t.status}</td>
                      <td className="py-1.5">{t.initiatedBy || '-'}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

export const BranchAuditComplianceTab: React.FC = () => {
  const [auditLogs, setAuditLogs] = useState<BranchAuditLogItem[]>([]);
  const [compliance, setCompliance] = useState<any | null>(null);

  useEffect(() => {
    Promise.all([branchManagerApi.getAuditLogs(0, 30), branchManagerApi.getCompliance()])
      .then(([logsRes, compRes]) => {
        setAuditLogs(logsRes.content || []);
        setCompliance(compRes);
      })
      .catch(() => undefined);
  }, []);

  return (
    <div className="space-y-5">
      <div>
        <h2 className="text-lg font-bold text-[#1B130D] flex items-center gap-2">
          <ClipboardList className="w-5 h-5 text-[#70411A]" /> Branch Audit &amp; Compliance
        </h2>
        <p className="text-xs text-[#3F3124]">Immutable branch governance trail, KYC compliance summary, cash variances &amp; security events</p>
      </div>

      {compliance && (
        <div className="grid grid-cols-2 md:grid-cols-4 gap-3 text-xs">
          <div className="p-3 rounded-xl bg-[#E9D9C0] border border-[#CEB896]"><div>KYC Verified</div><div className="text-lg font-bold text-emerald-800">{compliance.kycVerified}</div></div>
          <div className="p-3 rounded-xl bg-[#E9D9C0] border border-[#CEB896]"><div>KYC Pending</div><div className="text-lg font-bold text-amber-800">{compliance.kycPending}</div></div>
          <div className="p-3 rounded-xl bg-[#E9D9C0] border border-[#CEB896]"><div>KYC Rejected</div><div className="text-lg font-bold text-rose-800">{compliance.kycRejected}</div></div>
          <div className="p-3 rounded-xl bg-[#E9D9C0] border border-[#CEB896]"><div>Cash Variances</div><div className="text-lg font-bold">{compliance.cashVarianceCount}</div></div>
        </div>
      )}

      <div className="rounded-2xl bg-[#EFE2CE] border border-[#CEB896] p-4 space-y-2 text-xs">
        <div className="font-bold text-sm">Immutable Branch Audit Log</div>
        <div className="overflow-x-auto">
          <table className="w-full text-left">
            <thead className="text-[10px] uppercase text-[#3F3124] border-b border-[#D9C7AB]">
              <tr><th className="py-2 pr-3">Audit ID</th><th className="py-2 pr-3">Actor</th><th className="py-2 pr-3">Action</th><th className="py-2 pr-3">Target</th><th className="py-2 pr-3">Reason</th><th className="py-2">Time</th></tr>
            </thead>
            <tbody className="divide-y divide-[#D9C7AB]/60">
              {auditLogs.map((a) => (
                <tr key={a.auditId}>
                  <td className="py-2 pr-3 font-mono font-bold text-[#70411A]">{a.auditId}</td>
                  <td className="py-2 pr-3">{a.actorUsername} ({a.actorRole})</td>
                  <td className="py-2 pr-3"><span className={`px-2 py-0.5 rounded text-[10px] border ${statusBadge(a.outcome)}`}>{a.actionType}</span></td>
                  <td className="py-2 pr-3 font-mono">{a.entityRef || a.entityType}</td>
                  <td className="py-2 pr-3">{a.reason || '-'}</td>
                  <td className="py-2">{formatDateTime(a.createdAt)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
};

export const BranchProfileTab: React.FC<{ profile: BranchManagerProfileData | null; branch: BranchSummaryData | null }> = ({
  profile,
  branch,
}) => {
  const [loginHistory, setLoginHistory] = useState<any[]>([]);
  useEffect(() => {
    branchManagerApi.getCompliance().then((c) => setLoginHistory(c.recentLoginHistory || [])).catch(() => undefined);
  }, []);

  return (
    <div className="space-y-5">
      <div className="p-5 rounded-2xl bg-[#EFE2CE] border border-[#CEB896] space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-[#D9C7AB] pb-3">
          <div className="flex items-center gap-2 font-bold text-base text-[#1B130D]">
            <UserCog className="w-5 h-5 text-[#70411A]" />
            <span>Branch Manager Profile &amp; Authorities</span>
          </div>
          <Link to="/security" className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-[#70411A] text-white text-xs font-semibold">
            <ShieldCheck className="w-3.5 h-3.5" /> Security, Password &amp; MFA
          </Link>
        </div>
        <div className="grid grid-cols-1 md:grid-cols-3 gap-4 text-xs">
          <div><div className="text-[#3F3124]">Username &amp; Email</div><div className="font-bold text-sm mt-0.5">{profile?.username}</div><div>{profile?.email}</div></div>
          <div><div className="text-[#3F3124]">Employee &amp; Manager ID</div><div className="font-bold font-mono text-sm mt-0.5">{profile?.employeeId} &bull; {profile?.managerId}</div><div>{profile?.department}</div></div>
          <div><div className="text-[#3F3124]">Assigned Branch</div><div className="font-bold text-sm mt-0.5">{branch?.branchCode} — {branch?.branchName}</div><div>Txn Limit: {formatInr(profile?.delegatedTxnLimit)} &bull; Loan Limit: {formatInr(profile?.delegatedLoanLimit)}</div></div>
        </div>
      </div>

      <div className="p-5 rounded-2xl bg-[#EFE2CE] border border-[#CEB896] space-y-2 text-xs">
        <div className="font-bold text-sm">Recent Login &amp; Security Events</div>
        {loginHistory.length === 0 ? (
          <p className="text-[#3F3124]">No recent login events logged.</p>
        ) : loginHistory.slice(0, 8).map((ev: any, idx: number) => (
          <div key={idx} className="p-2 rounded-xl bg-[#F3E7D4] border border-[#D9C7AB] flex justify-between">
            <span><b>{ev.eventType}</b> &bull; {ev.outcome} &bull; {ev.ipAddress || 'local'}</span>
            <span className="text-[#3F3124]">{formatDateTime(ev.createdAt)}</span>
          </div>
        ))}
      </div>
    </div>
  );
};
