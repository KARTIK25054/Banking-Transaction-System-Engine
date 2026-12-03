import React, { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { ShieldCheck } from 'lucide-react';
import { riskAnalystApi } from '../services/api';
import { BranchSummaryData, RiskAnalystProfileData } from '../types';
import { RiskDashboardTab } from '../components/risk-analyst/RiskDashboardTab';
import { RiskFraudTab, RiskTransactionsTab } from '../components/risk-analyst/RiskTransactionsFraudTab';
import { RiskAccountsTab, RiskCustomersTab } from '../components/risk-analyst/RiskCustomerAccountTab';
import { RiskInvestigationsTab, RiskLoanTab } from '../components/risk-analyst/RiskInvestigationLoanTab';
import {
  RiskAuditTab,
  RiskProfileTab,
  RiskReportsTab,
  RiskRulesTab,
} from '../components/risk-analyst/RiskRulesReportsAuditProfileTab';

export const RISK_ANALYST_TABS = [
  'overview',
  'monitoring',
  'critical-alerts',
  'pending-queue',
  'activity',
  'transactions',
  'suspicious-txns',
  'high-value-txns',
  'unusual-deposits',
  'unusual-withdrawals',
  'unusual-transfers',
  'failed-txns',
  'fraud-alerts',
  'ato-detection',
  'login-activity',
  'customers',
  'high-risk-customers',
  'accounts',
  'frozen-accounts',
  'dormant-accounts',
  'investigations',
  'my-investigations',
  'escalated-cases',
  'resolved-cases',
  'loans',
  'loan-verification',
  'loan-overdue',
  'rules',
  'reports',
  'audit-logs',
  'profile',
] as const;

export const RiskAnalystDashboard: React.FC = () => {
  const [searchParams, setSearchParams] = useSearchParams();
  const activeTab = searchParams.get('tab') || 'overview';
  const [profile, setProfile] = useState<RiskAnalystProfileData | null>(null);
  const [scopes, setScopes] = useState<BranchSummaryData[]>([]);
  const [selectedBranch, setSelectedBranch] = useState<string>('');
  const [selectedCaseId, setSelectedCaseId] = useState<string | null>(null);

  useEffect(() => {
    Promise.all([riskAnalystApi.getProfile(), riskAnalystApi.getScope()]).then(([prof, brs]) => {
      setProfile(prof);
      setScopes(brs || []);
      setSelectedBranch(prof.branchCode || (brs?.[0]?.branchCode ?? 'BR001'));
    });
  }, []);

  const navigateTab = (tab: string) => {
    setSearchParams({ tab });
  };

  const openCaseWorkspace = (caseId: string) => {
    setSelectedCaseId(caseId);
    setSearchParams({ tab: 'investigations' });
  };

  const renderContent = () => {
    switch (activeTab) {
      case 'overview':
        return <RiskDashboardTab branchCode={selectedBranch} section="overview" onNavigateTab={navigateTab} onOpenCase={openCaseWorkspace} />;
      case 'monitoring':
        return <RiskDashboardTab branchCode={selectedBranch} section="monitoring" onNavigateTab={navigateTab} onOpenCase={openCaseWorkspace} />;
      case 'critical-alerts':
        return <RiskDashboardTab branchCode={selectedBranch} section="alerts" onNavigateTab={navigateTab} onOpenCase={openCaseWorkspace} />;
      case 'pending-queue':
        return <RiskDashboardTab branchCode={selectedBranch} section="queue" onNavigateTab={navigateTab} onOpenCase={openCaseWorkspace} />;
      case 'activity':
        return <RiskDashboardTab branchCode={selectedBranch} section="activity" onNavigateTab={navigateTab} onOpenCase={openCaseWorkspace} />;

      case 'transactions':
        return <RiskTransactionsTab branchCode={selectedBranch} />;
      case 'suspicious-txns':
        return <RiskTransactionsTab branchCode={selectedBranch} presetFilter="SUSPICIOUS" />;
      case 'high-value-txns':
        return <RiskTransactionsTab branchCode={selectedBranch} presetFilter="HIGH_VALUE" />;
      case 'unusual-deposits':
        return <RiskTransactionsTab branchCode={selectedBranch} presetFilter="DEPOSIT" />;
      case 'unusual-withdrawals':
        return <RiskTransactionsTab branchCode={selectedBranch} presetFilter="WITHDRAWAL" />;
      case 'unusual-transfers':
        return <RiskTransactionsTab branchCode={selectedBranch} presetFilter="TRANSFER" />;
      case 'failed-txns':
        return <RiskTransactionsTab branchCode={selectedBranch} presetFilter="FAILED" />;

      case 'fraud-alerts':
        return <RiskFraudTab branchCode={selectedBranch} onOpenCase={openCaseWorkspace} />;
      case 'ato-detection':
        return <RiskFraudTab branchCode={selectedBranch} title="Account Takeover & Auth Anomaly Alerts" onOpenCase={openCaseWorkspace} />;
      case 'login-activity':
        return <RiskFraudTab branchCode={selectedBranch} title="Unusual Login & Failed Auth Surveillance" onOpenCase={openCaseWorkspace} />;

      case 'customers':
        return <RiskCustomersTab branchCode={selectedBranch} presetLevel="" />;
      case 'high-risk-customers':
        return <RiskCustomersTab branchCode={selectedBranch} presetLevel="HIGH" />;

      case 'accounts':
        return <RiskAccountsTab branchCode={selectedBranch} presetFilter="" />;
      case 'frozen-accounts':
        return <RiskAccountsTab branchCode={selectedBranch} presetFilter="FROZEN" />;
      case 'dormant-accounts':
        return <RiskAccountsTab branchCode={selectedBranch} presetFilter="DORMANT" />;

      case 'investigations':
        return <RiskInvestigationsTab branchCode={selectedBranch} initialCaseId={selectedCaseId} presetStatus="" />;
      case 'my-investigations':
        return <RiskInvestigationsTab branchCode={selectedBranch} initialCaseId={selectedCaseId} mineOnlyDefault />;
      case 'escalated-cases':
        return <RiskInvestigationsTab branchCode={selectedBranch} initialCaseId={selectedCaseId} presetStatus="ESCALATED" />;
      case 'resolved-cases':
        return <RiskInvestigationsTab branchCode={selectedBranch} initialCaseId={selectedCaseId} presetStatus="RESOLVED" />;

      case 'loans':
        return <RiskLoanTab branchCode={selectedBranch} presetFilter="" />;
      case 'loan-verification':
        return <RiskLoanTab branchCode={selectedBranch} presetFilter="INCOMPLETE_VERIFICATION" />;
      case 'loan-overdue':
        return <RiskLoanTab branchCode={selectedBranch} presetFilter="OVERDUE" />;

      case 'rules':
        return <RiskRulesTab branchCode={selectedBranch} />;
      case 'reports':
        return <RiskReportsTab branchCode={selectedBranch} />;
      case 'audit-logs':
        return <RiskAuditTab branchCode={selectedBranch} />;
      case 'profile':
        return <RiskProfileTab profile={profile} />;
      default:
        return <RiskDashboardTab branchCode={selectedBranch} section="overview" onNavigateTab={navigateTab} onOpenCase={openCaseWorkspace} />;
    }
  };

  return (
    <div className="space-y-5">
      {/* Top Analyst Scope Banner */}
      <div className="bg-gradient-to-r from-slate-900 via-slate-800 to-indigo-950 text-white rounded-xl p-4 shadow flex flex-col md:flex-row md:items-center md:justify-between gap-3">
        <div className="flex items-center gap-3">
          <div className="p-2.5 rounded-lg bg-white/10">
            <ShieldCheck className="w-6 h-6 text-emerald-400" />
          </div>
          <div>
            <h1 className="text-lg font-bold tracking-tight">Enterprise Risk & Fraud Surveillance Center</h1>
            <p className="text-xs text-slate-300">
              {profile ? `${profile.username} (${profile.analystId}) • ${profile.department}` : 'Loading Risk Analyst profile...'}
            </p>
          </div>
        </div>
        <div className="flex items-center gap-2 text-xs">
          <span className="text-slate-300">Scope Branch:</span>
          <select
            value={selectedBranch}
            onChange={(e) => setSelectedBranch(e.target.value)}
            disabled={!profile?.crossBranchScope && scopes.length <= 1}
            className="bg-slate-800 border border-slate-600 text-white rounded-lg px-2.5 py-1.5 font-semibold"
          >
            {scopes.map((b) => (
              <option key={b.branchCode} value={b.branchCode}>
                {b.branchCode} — {b.branchName}
              </option>
            ))}
          </select>
        </div>
      </div>

      {renderContent()}
    </div>
  );
};

export default RiskAnalystDashboard;
