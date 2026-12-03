import React, { useEffect, useState } from 'react';
import { useSearchParams, useNavigate } from 'react-router-dom';
import {
  LayoutDashboard,
  Building2,
  Users,
  UserCheck,
  CreditCard,
  ArrowRightLeft,
  Vault,
  Landmark,
  CheckSquare,
  ShieldAlert,
  Headphones,
  BarChart3,
  ClipboardList,
  UserCog,
  AlertCircle,
  Loader2,
} from 'lucide-react';
import { branchManagerApi } from '../services/api';
import { BranchDashboardData } from '../types';
import { useAuth } from '../context/AuthContext';
import { hasPermission } from '../utils/rbac';
import { BranchDashboardTab } from '../components/branch-manager/BranchDashboardTab';
import { BranchManagementTab } from '../components/branch-manager/BranchManagementTab';
import { BranchEmployeesTab } from '../components/branch-manager/BranchEmployeesTab';
import { BranchCustomersTab, BranchAccountsTab } from '../components/branch-manager/BranchCustomersAccountsTab';
import { BranchTransactionsTab, BranchCashTab } from '../components/branch-manager/BranchTransactionsCashTab';
import { BranchLoansTab, BranchApprovalsTab } from '../components/branch-manager/BranchLoansApprovalsTab';
import { BranchRiskTab, BranchServiceTab } from '../components/branch-manager/BranchRiskServiceTab';
import {
  BranchReportsTab,
  BranchAuditComplianceTab,
  BranchProfileTab,
} from '../components/branch-manager/BranchReportsAuditProfileTab';

export const BRANCH_MANAGER_TABS = [
  { id: 'dashboard', label: 'Dashboard', icon: LayoutDashboard, permission: 'BRANCH_DASHBOARD_VIEW' },
  { id: 'branch', label: 'Branch Management', icon: Building2, permission: 'BRANCH_DETAILS_VIEW' },
  { id: 'employees', label: 'Employee Management', icon: Users, permission: 'BRANCH_EMPLOYEE_VIEW' },
  { id: 'customers', label: 'Customer Management', icon: UserCheck, permission: 'BRANCH_CUSTOMER_VIEW' },
  { id: 'accounts', label: 'Account Management', icon: CreditCard, permission: 'BRANCH_ACCOUNT_VIEW' },
  { id: 'transactions', label: 'Transaction Management', icon: ArrowRightLeft, permission: 'BRANCH_TRANSACTION_VIEW' },
  { id: 'cash', label: 'Cash & Teller Ops', icon: Vault, permission: 'BRANCH_CASH_POSITION_VIEW' },
  { id: 'loans', label: 'Loan Management', icon: Landmark, permission: 'BRANCH_LOAN_VIEW' },
  { id: 'approvals', label: 'Approval Management', icon: CheckSquare, permission: 'APPROVAL_MANAGE' },
  { id: 'risk', label: 'Risk & Fraud Mgmt', icon: ShieldAlert, permission: 'BRANCH_RISK_VIEW' },
  { id: 'service', label: 'Customer Service', icon: Headphones, permission: 'BRANCH_COMPLAINT_MANAGE' },
  { id: 'reports', label: 'Reports & Analytics', icon: BarChart3, permission: 'BRANCH_REPORT_VIEW' },
  { id: 'audit', label: 'Audit & Compliance', icon: ClipboardList, permission: 'BRANCH_AUDIT_VIEW' },
  { id: 'profile', label: 'My Profile', icon: UserCog, permission: 'PROFILE_VIEW' },
] as const;

export const BranchManagerDashboard: React.FC = () => {
  const { user } = useAuth();
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();

  const permittedTabs = BRANCH_MANAGER_TABS.filter((t) => hasPermission(user, t.permission));
  const requestedTab = searchParams.get('tab') || 'dashboard';
  const activeTab = permittedTabs.some((t) => t.id === requestedTab)
    ? requestedTab
    : permittedTabs[0]?.id || 'dashboard';

  const [dashboard, setDashboard] = useState<BranchDashboardData | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const loadDashboard = async () => {
    setLoading(true);
    setError(null);
    try {
      const data = await branchManagerApi.getDashboard();
      setDashboard(data);
    } catch (err: any) {
      setError(err?.response?.data?.message || 'Unable to load Branch Manager portal telemetry.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadDashboard();
  }, [user?.username]);

  const selectTab = (tabId: string) => {
    navigate(`/branch-manager?tab=${tabId}`);
  };

  if (permittedTabs.length === 0) {
    return (
      <div className="max-w-3xl mx-auto p-8 text-center text-sm text-[#3F3124]">
        You do not hold any active Branch Manager permissions. Contact System Administration.
      </div>
    );
  }

  return (
    <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-6 space-y-5">
      {/* Compact Header Strip */}
      <div className="flex flex-wrap items-center justify-between gap-3 bg-[#EFE2CE] border border-[#CEB896] rounded-2xl px-5 py-3.5 shadow-sm">
        <div className="flex items-center gap-3">
          <div className="w-10 h-10 rounded-xl bg-[#261D15] text-[#D9A86C] flex items-center justify-center">
            <Building2 className="w-5 h-5" />
          </div>
          <div>
            <div className="flex items-center gap-2 flex-wrap">
              <h1 className="text-base sm:text-lg font-bold text-[#1B130D]">Branch Manager Command Center</h1>
              {dashboard?.branchInfo && (
                <span className="px-2 py-0.5 rounded-full text-[11px] font-mono font-bold bg-[#70411A] text-white">
                  {dashboard.branchInfo.branchCode} &bull; {dashboard.branchInfo.operationalStatus}
                </span>
              )}
            </div>
            <p className="text-xs text-[#3F3124]">
              {dashboard?.branchInfo
                ? `${dashboard.branchInfo.branchName}, ${dashboard.branchInfo.city} • Manager ID: ${dashboard.managerProfile?.managerId || user?.managerId || 'N/A'}`
                : 'Loading assigned branch details...'}
            </p>
          </div>
        </div>

        {/* Mobile Quick Tab Switcher */}
        <select
          value={activeTab}
          onChange={(e) => selectTab(e.target.value)}
          className="lg:hidden rounded-xl border border-[#9A7C59] bg-white px-3 py-1.5 text-xs font-semibold text-[#1B130D]"
        >
          {permittedTabs.map((t) => (
            <option key={t.id} value={t.id}>
              {t.label}
            </option>
          ))}
        </select>
      </div>

      {error && (
        <div className="p-3.5 rounded-xl bg-rose-50 border border-rose-200 text-rose-800 text-xs flex items-center gap-2">
          <AlertCircle className="w-4 h-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {loading && !dashboard ? (
        <div className="py-12 flex items-center justify-center gap-2 text-sm text-[#3F3124]">
          <Loader2 className="w-5 h-5 animate-spin text-[#70411A]" />
          <span>Loading branch oversight workspace...</span>
        </div>
      ) : (
        <>
          {activeTab === 'dashboard' && (
            <BranchDashboardTab data={dashboard} loading={loading} onRefresh={loadDashboard} onSelectTab={selectTab} />
          )}
          {activeTab === 'branch' && (
            <BranchManagementTab branch={dashboard?.branchInfo || null} onUpdated={loadDashboard} />
          )}
          {activeTab === 'employees' && <BranchEmployeesTab />}
          {activeTab === 'customers' && <BranchCustomersTab />}
          {activeTab === 'accounts' && <BranchAccountsTab />}
          {activeTab === 'transactions' && <BranchTransactionsTab />}
          {activeTab === 'cash' && <BranchCashTab />}
          {activeTab === 'loans' && <BranchLoansTab />}
          {activeTab === 'approvals' && <BranchApprovalsTab />}
          {activeTab === 'risk' && <BranchRiskTab />}
          {activeTab === 'service' && <BranchServiceTab />}
          {activeTab === 'reports' && <BranchReportsTab />}
          {activeTab === 'audit' && <BranchAuditComplianceTab />}
          {activeTab === 'profile' && (
            <BranchProfileTab profile={dashboard?.managerProfile || null} branch={dashboard?.branchInfo || null} />
          )}
        </>
      )}
    </div>
  );
};

export default BranchManagerDashboard;
