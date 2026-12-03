import React from 'react';
import {
  Users, CreditCard, ArrowDownToLine, ArrowUpFromLine, Activity, Landmark,
  FileClock, CheckSquare, UserCheck, Vault, AlertTriangle, RefreshCw
} from 'lucide-react';
import {
  ResponsiveContainer, AreaChart, Area, BarChart, Bar, PieChart, Pie, Cell,
  XAxis, YAxis, Tooltip, CartesianGrid, Legend
} from 'recharts';
import { BranchDashboardData } from '../../types';
import { formatInr, formatDateTime, statusBadge } from './branchFormatters';

const CHART_COLORS = ['#70411A', '#8E4322', '#C57B27', '#2E7D32', '#4E3424', '#9A7C59'];

interface Props {
  data: BranchDashboardData | null;
  loading: boolean;
  onRefresh: () => void;
  onSelectTab: (tab: string) => void;
}

const ChartCard: React.FC<{ title: string; subtitle?: string; hasData: boolean; children: React.ReactNode }> = ({
  title,
  subtitle,
  hasData,
  children,
}) => (
  <div className="p-4 rounded-2xl bg-[#EFE2CE] border border-[#CEB896] shadow-sm space-y-2">
    <div>
      <h3 className="text-sm font-bold text-[#1B130D]">{title}</h3>
      {subtitle && <p className="text-[11px] text-[#3F3124]">{subtitle}</p>}
    </div>
    {!hasData ? (
      <div className="h-52 flex items-center justify-center rounded-xl bg-[#F3E7D4]/70 border border-dashed border-[#CEB896] text-xs text-[#3F3124]">
        No telemetry data available yet for this metric.
      </div>
    ) : (
      <div className="h-52 w-full">{children}</div>
    )}
  </div>
);

export const BranchDashboardTab: React.FC<Props> = ({ data, loading, onRefresh, onSelectTab }) => {
  if (!data) {
    return (
      <div className="p-8 rounded-2xl bg-[#EFE2CE] border border-[#CEB896] text-center text-sm text-[#3F3124]">
        {loading ? 'Loading real-time branch telemetry...' : 'Branch dashboard telemetry is currently unavailable.'}
      </div>
    );
  }

  const kpis = [
    { label: 'Branch Customers', value: String(data.totalBranchCustomers), sub: `${data.kycPendingCount} KYC pending`, icon: Users, tab: 'customers' },
    { label: 'Active Accounts', value: String(data.totalActiveAccounts), sub: data.branchInfo?.branchCode, icon: CreditCard, tab: 'accounts' },
    { label: 'Total Branch Deposits', value: formatInr(data.totalBranchDeposits), sub: 'Settled inflows', icon: ArrowDownToLine, tab: 'transactions' },
    { label: 'Total Withdrawals', value: formatInr(data.totalBranchWithdrawals), sub: 'Settled outflows', icon: ArrowUpFromLine, tab: 'transactions' },
    { label: 'Transactions Today', value: String(data.totalTransactionsToday), sub: 'Current business day', icon: Activity, tab: 'transactions' },
    { label: 'Active Loans', value: String(data.totalActiveLoans), sub: `${data.overdueLoansCount} overdue`, icon: Landmark, tab: 'loans' },
    { label: 'Pending Loans', value: String(data.pendingLoanApplications), sub: 'Awaiting underwriting/decision', icon: FileClock, tab: 'loans' },
    { label: 'Pending Approvals', value: String(data.pendingApprovals), sub: 'Maker-checker queue', icon: CheckSquare, tab: 'approvals' },
    { label: 'Branch Employees', value: String(data.totalBranchEmployees), sub: 'Tellers & Loan Officers', icon: UserCheck, tab: 'employees' },
    { label: 'Branch Cash Position', value: formatInr(data.branchCashPosition), sub: 'Vault + open drawers', icon: Vault, tab: 'cash' },
  ];

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-bold text-[#1B130D]">Executive Branch Operations Overview</h2>
          <p className="text-xs text-[#3F3124]">
            Live database telemetry for {data.branchInfo?.branchName} ({data.branchInfo?.branchCode})
          </p>
        </div>
        <button
          type="button"
          onClick={onRefresh}
          disabled={loading}
          className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-[#261D15] text-[#EFE4D2] text-xs font-semibold hover:bg-[#362A1F] disabled:opacity-50"
        >
          <RefreshCw className={`w-3.5 h-3.5 ${loading ? 'animate-spin' : ''}`} /> Refresh
        </button>
      </div>

      {/* 10 Summary Cards */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-3.5">
        {kpis.map((kpi) => {
          const Icon = kpi.icon;
          return (
            <button
              key={kpi.label}
              type="button"
              onClick={() => onSelectTab(kpi.tab)}
              className="text-left p-4 rounded-2xl bg-[#E9D9C0] hover:bg-[#E2CEAF] border border-[#CEB896] transition-colors shadow-sm"
            >
              <div className="flex items-center justify-between text-[#70411A]">
                <span className="text-[11px] font-semibold uppercase tracking-wider text-[#3F3124]">{kpi.label}</span>
                <Icon className="w-4 h-4 shrink-0" />
              </div>
              <div className="text-lg font-bold text-[#1B130D] mt-1.5 truncate">{kpi.value}</div>
              <div className="text-[11px] text-[#3F3124] mt-0.5 truncate">{kpi.sub || 'Live'}</div>
            </button>
          );
        })}
      </div>

      {/* 8 Analytics & Charts */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
        <ChartCard
          title="1. Daily Transaction Volume"
          subtitle="Settled branch volume & attempt count by date"
          hasData={(data.dailyTransactionVolumeChart || []).length > 0}
        >
          <ResponsiveContainer width="100%" height="100%">
            <AreaChart data={data.dailyTransactionVolumeChart}>
              <CartesianGrid strokeDasharray="3 3" stroke="#D9C7AB" />
              <XAxis dataKey="date" tick={{ fontSize: 10 }} />
              <YAxis tick={{ fontSize: 10 }} />
              <Tooltip />
              <Area type="monotone" dataKey="volume" stroke="#70411A" fill="#D9A86C" name="Volume (INR)" />
            </AreaChart>
          </ResponsiveContainer>
        </ChartCard>

        <ChartCard
          title="2. Monthly Deposits vs Withdrawals"
          subtitle="Cash & settled inflows compared to outflows"
          hasData={(data.monthlyDepositsVsWithdrawalsChart || []).length > 0}
        >
          <ResponsiveContainer width="100%" height="100%">
            <BarChart data={data.monthlyDepositsVsWithdrawalsChart}>
              <CartesianGrid strokeDasharray="3 3" stroke="#D9C7AB" />
              <XAxis dataKey="month" tick={{ fontSize: 10 }} />
              <YAxis tick={{ fontSize: 10 }} />
              <Tooltip />
              <Legend />
              <Bar dataKey="deposits" fill="#2E7D32" name="Deposits" />
              <Bar dataKey="withdrawals" fill="#8E4322" name="Withdrawals" />
            </BarChart>
          </ResponsiveContainer>
        </ChartCard>

        <ChartCard
          title="3. Loan Portfolio Distribution"
          subtitle="Principal exposure by loan category"
          hasData={(data.loanPortfolioDistributionChart || []).length > 0}
        >
          <ResponsiveContainer width="100%" height="100%">
            <PieChart>
              <Pie data={data.loanPortfolioDistributionChart} dataKey="amount" nameKey="category" outerRadius={70} label>
                {(data.loanPortfolioDistributionChart || []).map((_, idx) => (
                  <Cell key={idx} fill={CHART_COLORS[idx % CHART_COLORS.length]} />
                ))}
              </Pie>
              <Tooltip />
              <Legend />
            </PieChart>
          </ResponsiveContainer>
        </ChartCard>

        <ChartCard
          title="4. Customer Growth Trend"
          subtitle="New & cumulative branch customers"
          hasData={(data.customerGrowthChart || []).length > 0}
        >
          <ResponsiveContainer width="100%" height="100%">
            <AreaChart data={data.customerGrowthChart}>
              <CartesianGrid strokeDasharray="3 3" stroke="#D9C7AB" />
              <XAxis dataKey="month" tick={{ fontSize: 10 }} />
              <YAxis tick={{ fontSize: 10 }} />
              <Tooltip />
              <Area type="monotone" dataKey="totalCustomers" stroke="#4E3424" fill="#CEB896" name="Total Customers" />
            </AreaChart>
          </ResponsiveContainer>
        </ChartCard>

        <ChartCard
          title="5. Transaction Type Distribution"
          subtitle="Transaction count across DEPOSIT, WITHDRAWAL & TRANSFER"
          hasData={(data.transactionTypeDistributionChart || []).length > 0}
        >
          <ResponsiveContainer width="100%" height="100%">
            <BarChart data={data.transactionTypeDistributionChart}>
              <CartesianGrid strokeDasharray="3 3" stroke="#D9C7AB" />
              <XAxis dataKey="type" tick={{ fontSize: 10 }} />
              <YAxis tick={{ fontSize: 10 }} />
              <Tooltip />
              <Bar dataKey="count" fill="#70411A" name="Count" />
            </BarChart>
          </ResponsiveContainer>
        </ChartCard>

        <ChartCard
          title="6. Branch Employee Performance"
          subtitle="Transactions, loans managed & active workload"
          hasData={(data.employeePerformanceChart || []).length > 0}
        >
          <ResponsiveContainer width="100%" height="100%">
            <BarChart data={data.employeePerformanceChart}>
              <CartesianGrid strokeDasharray="3 3" stroke="#D9C7AB" />
              <XAxis dataKey="name" tick={{ fontSize: 10 }} />
              <YAxis tick={{ fontSize: 10 }} />
              <Tooltip />
              <Legend />
              <Bar dataKey="transactions" fill="#70411A" name="Transactions" />
              <Bar dataKey="loans" fill="#C57B27" name="Loans" />
              <Bar dataKey="workload" fill="#4E3424" name="Active Tasks" />
            </BarChart>
          </ResponsiveContainer>
        </ChartCard>

        <ChartCard
          title="7. Loan Repayment & Overdue Trend"
          subtitle="EMI schedules paid vs overdue vs upcoming"
          hasData={(data.loanRepaymentOverdueChart || []).length > 0}
        >
          <ResponsiveContainer width="100%" height="100%">
            <BarChart data={data.loanRepaymentOverdueChart}>
              <CartesianGrid strokeDasharray="3 3" stroke="#D9C7AB" />
              <XAxis dataKey="month" tick={{ fontSize: 10 }} />
              <YAxis tick={{ fontSize: 10 }} />
              <Tooltip />
              <Legend />
              <Bar dataKey="paid" stackId="a" fill="#2E7D32" name="Paid" />
              <Bar dataKey="overdue" stackId="a" fill="#B91C1C" name="Overdue" />
              <Bar dataKey="upcoming" stackId="a" fill="#C57B27" name="Upcoming" />
            </BarChart>
          </ResponsiveContainer>
        </ChartCard>

        <ChartCard
          title="8. Branch Cash Position Trend"
          subtitle="Vault + active teller drawer balances by date"
          hasData={(data.branchCashPositionTrendChart || []).length > 0}
        >
          <ResponsiveContainer width="100%" height="100%">
            <AreaChart data={data.branchCashPositionTrendChart}>
              <CartesianGrid strokeDasharray="3 3" stroke="#D9C7AB" />
              <XAxis dataKey="date" tick={{ fontSize: 10 }} />
              <YAxis tick={{ fontSize: 10 }} />
              <Tooltip />
              <Area type="monotone" dataKey="totalCash" stroke="#70411A" fill="#E2CEAF" name="Total Branch Cash (INR)" />
            </AreaChart>
          </ResponsiveContainer>
        </ChartCard>
      </div>

      {/* 8 Operational Panels */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
        <div className="p-4 rounded-2xl bg-[#EFE2CE] border border-[#CEB896] space-y-3">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-bold text-[#1B130D]">Recent Branch Transactions</h3>
            <button type="button" onClick={() => onSelectTab('transactions')} className="text-xs font-semibold text-[#70411A] hover:underline">View all</button>
          </div>
          {(data.recentTransactions || []).length === 0 ? (
            <p className="text-xs text-[#3F3124]">No recent branch transactions.</p>
          ) : (
            <div className="space-y-1.5 text-xs">
              {data.recentTransactions.slice(0, 5).map((t) => (
                <div key={t.transactionId} className="flex items-center justify-between p-2 rounded-xl bg-[#F3E7D4] border border-[#D9C7AB]">
                  <div>
                    <span className="font-mono font-bold text-[#70411A]">{t.transactionId}</span>
                    <div className="text-[11px] text-[#3F3124]">{t.type} &bull; {t.sourceAccount || t.destinationAccount}</div>
                  </div>
                  <div className="text-right">
                    <div className="font-bold">{formatInr(t.amount)}</div>
                    <span className={`px-1.5 py-0.5 rounded text-[10px] border ${statusBadge(t.status)}`}>{t.status}</span>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>

        <div className="p-4 rounded-2xl bg-[#EFE2CE] border border-[#CEB896] space-y-3">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-bold text-[#1B130D]">Pending Approval Queue</h3>
            <button type="button" onClick={() => onSelectTab('approvals')} className="text-xs font-semibold text-[#70411A] hover:underline">Manage queue</button>
          </div>
          {(data.pendingApprovalQueue || []).length === 0 ? (
            <p className="text-xs text-[#3F3124]">No pending approval items.</p>
          ) : (
            <div className="space-y-1.5 text-xs">
              {data.pendingApprovalQueue.slice(0, 5).map((a) => (
                <div key={a.approvalRef} className="flex items-center justify-between p-2 rounded-xl bg-[#F3E7D4] border border-[#D9C7AB]">
                  <div>
                    <span className="font-mono font-bold text-[#8E4322]">{a.approvalRef}</span> &bull; {a.requestType}
                    <div className="text-[11px] text-[#3F3124]">By {a.initiatedBy} &bull; {a.sourceQueue}</div>
                  </div>
                  <span className={`px-2 py-0.5 rounded-full text-[10px] font-semibold border ${statusBadge(a.status)}`}>{a.status}</span>
                </div>
              ))}
            </div>
          )}
        </div>

        <div className="p-4 rounded-2xl bg-[#EFE2CE] border border-[#CEB896] space-y-3">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-bold text-[#1B130D] flex items-center gap-1.5">
              <AlertTriangle className="w-4 h-4 text-amber-700" /> Latest Fraud &amp; Risk Alerts
            </h3>
            <button type="button" onClick={() => onSelectTab('risk')} className="text-xs font-semibold text-[#70411A] hover:underline">Escalate alerts</button>
          </div>
          {(data.latestFraudAlerts || []).length === 0 ? (
            <p className="text-xs text-[#3F3124]">No active fraud alerts for this branch.</p>
          ) : (
            <div className="space-y-1.5 text-xs">
              {data.latestFraudAlerts.slice(0, 5).map((f) => (
                <div key={f.id} className="flex items-center justify-between p-2 rounded-xl bg-[#F3E7D4] border border-[#D9C7AB]">
                  <div>
                    <span className="font-mono font-bold">#{f.id}</span> &bull; {f.triggeredRule || f.transactionId}
                    <div className="text-[11px] text-[#3F3124]">Risk Score: {f.riskScore} ({f.riskLevel})</div>
                  </div>
                  <span className={`px-2 py-0.5 rounded-full text-[10px] border ${statusBadge(f.status)}`}>{f.status}</span>
                </div>
              ))}
            </div>
          )}
        </div>

        <div className="p-4 rounded-2xl bg-[#EFE2CE] border border-[#CEB896] space-y-3">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-bold text-[#1B130D]">Branch Employees &amp; Cash Positions</h3>
            <button type="button" onClick={() => onSelectTab('employees')} className="text-xs font-semibold text-[#70411A] hover:underline">Staff roster</button>
          </div>
          <div className="space-y-1.5 text-xs">
            {(data.branchEmployees || []).map((e) => (
              <div key={e.username} className="flex items-center justify-between p-2 rounded-xl bg-[#F3E7D4] border border-[#D9C7AB]">
                <div>
                  <span className="font-bold text-[#1B130D]">{e.username}</span>{' '}
                  <span className="text-[10px] font-mono text-[#70411A]">({e.employeeId} • {e.role})</span>
                  <div className="text-[11px] text-[#3F3124]">
                    {e.drawerCode ? `Drawer ${e.drawerCode}: ${formatInr(e.currentDrawerBalance)}` : `${e.loansManaged} loans • ${e.department}`}
                  </div>
                </div>
                <span className={`px-2 py-0.5 rounded-full text-[10px] border ${statusBadge(e.shiftStatus)}`}>{e.shiftStatus}</span>
              </div>
            ))}
          </div>
        </div>

        <div className="p-4 rounded-2xl bg-[#EFE2CE] border border-[#CEB896] space-y-3">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-bold text-[#1B130D]">Loans Awaiting Review</h3>
            <button type="button" onClick={() => onSelectTab('loans')} className="text-xs font-semibold text-[#70411A] hover:underline">Review loans</button>
          </div>
          {(data.loanApplicationsAwaitingReview || []).length === 0 ? (
            <p className="text-xs text-[#3F3124]">No loan applications awaiting review.</p>
          ) : (
            <div className="space-y-1.5 text-xs">
              {data.loanApplicationsAwaitingReview.slice(0, 5).map((l) => (
                <div key={l.loanId} className="flex items-center justify-between p-2 rounded-xl bg-[#F3E7D4] border border-[#D9C7AB]">
                  <div>
                    <span className="font-mono font-bold text-[#70411A]">{l.loanId}</span> &bull; {l.customerName}
                    <div className="text-[11px] text-[#3F3124]">{l.loanCategory} &bull; {formatInr(l.amount)} &bull; Officer: {l.assignedOfficer || 'Unassigned'}</div>
                  </div>
                  <span className={`px-2 py-0.5 rounded-full text-[10px] border ${statusBadge(l.status)}`}>{l.status}</span>
                </div>
              ))}
            </div>
          )}
        </div>

        <div className="p-4 rounded-2xl bg-[#EFE2CE] border border-[#CEB896] space-y-3">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-bold text-[#1B130D]">Complaints &amp; Cash Reconciliations</h3>
            <button type="button" onClick={() => onSelectTab('cash')} className="text-xs font-semibold text-[#70411A] hover:underline">Cash &amp; Service</button>
          </div>
          {(data.cashReconciliationStatuses || []).length === 0 && (data.complaintsRequiringAttention || []).length === 0 ? (
            <p className="text-xs text-[#3F3124]">No open complaints or pending cash reconciliations.</p>
          ) : (
            <div className="space-y-1.5 text-xs">
              {(data.complaintsRequiringAttention || []).slice(0, 3).map((c) => (
                <div key={c.complaintId} className="flex items-center justify-between p-2 rounded-xl bg-[#F3E7D4] border border-[#D9C7AB]">
                  <div>
                    <span className="font-mono font-bold text-rose-800">{c.complaintId}</span> &bull; {c.subject}
                    <div className="text-[11px] text-[#3F3124]">{c.category} &bull; {formatDateTime(c.createdAt)}</div>
                  </div>
                  <span className={`px-2 py-0.5 rounded-full text-[10px] border ${statusBadge(c.status)}`}>{c.status}</span>
                </div>
              ))}
              {(data.cashReconciliationStatuses || []).slice(0, 3).map((r) => (
                <div key={r.reconciliationId} className="flex items-center justify-between p-2 rounded-xl bg-[#F3E7D4] border border-[#D9C7AB]">
                  <div>
                    <span className="font-mono font-bold text-[#70411A]">{r.reconciliationId}</span> &bull; EOD Reconciliation
                    <div className="text-[11px] text-[#3F3124]">Expected {formatInr(r.systemExpectedBalance)} &bull; Variance {formatInr(r.varianceAmount)}</div>
                  </div>
                  <span className={`px-2 py-0.5 rounded-full text-[10px] border ${statusBadge(r.status)}`}>{r.status}</span>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
