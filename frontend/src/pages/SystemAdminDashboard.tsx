import React, { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { Bell, Shield } from 'lucide-react';
import { systemAdminApi } from '../services/api';
import { SysAdminDashboardTab } from '../components/system-admin/SysAdminDashboardTab';
import { SysAdminRolesMatrixTab, SysAdminUsersTab } from '../components/system-admin/SysAdminUserRoleTab';
import {
  SysAdminBranchesTab,
  SysAdminConfigTab,
  SysAdminSecurityTab,
} from '../components/system-admin/SysAdminBranchConfigSecurityTab';
import {
  SysAdminAuditTab,
  SysAdminBackupsTab,
  SysAdminIntegrationsTab,
  SysAdminMonitoringTab,
  SysAdminNotificationsMaintenanceTab,
  SysAdminProfileTab,
  SysAdminReportsTab,
} from '../components/system-admin/SysAdminOpsMonitoringBackupTab';

export const SYSTEM_ADMIN_TAB_TITLES: Record<string, string> = {
  overview: 'Dashboard / System Overview',
  health: 'Dashboard / System Health',
  performance: 'Dashboard / Application Performance',
  'sec-summary': 'Dashboard / Security Overview',
  activity: 'Dashboard / User Activity',
  alerts: 'Dashboard / System Alerts',
  users: 'User Management / All Users',
  'users-suspended': 'User Management / Suspended & Locked',
  'users-inactive': 'User Management / Inactive Users',
  roles: 'Roles & Permissions / Roles Directory',
  matrix: 'Roles & Permissions / Permission Matrix',
  assign: 'Roles & Permissions / User-Role Mapping',
  branches: 'Branch Administration / Technical Config',
  configs: 'System Configuration / Settings & Policies',
  'feature-flags': 'System Configuration / Feature Flags',
  security: 'Security & Access Control / Overview',
  sessions: 'Security & Access Control / Active Sessions',
  incidents: 'Security & Access Control / Security Incidents',
  monitoring: 'System Monitoring / Infrastructure & Jobs',
  'audit-logs': 'Audit Logs / Immutable Trail',
  integrations: 'Integrations & API / Registry',
  backups: 'Backup & Recovery / Executions & DR',
  notifications: 'Notifications / Templates & Announcements',
  maintenance: 'Maintenance & Updates / Schedule & Mode',
  reports: 'Reports & Analytics / System Reports',
  profile: 'My Profile / Administrator Security',
};

export const SystemAdminDashboard: React.FC = () => {
  const [searchParams, setSearchParams] = useSearchParams();
  const activeTab = searchParams.get('tab') || 'overview';
  const [profile, setProfile] = useState<any | null>(null);

  useEffect(() => {
    systemAdminApi.getProfile().then(setProfile).catch(() => {});
  }, []);

  const navigateTab = (tab: string) => setSearchParams({ tab });

  const renderTab = () => {
    switch (activeTab) {
      case 'overview':
        return <SysAdminDashboardTab section="overview" onNavigateTab={navigateTab} />;
      case 'health':
        return <SysAdminDashboardTab section="health" onNavigateTab={navigateTab} />;
      case 'performance':
        return <SysAdminDashboardTab section="performance" onNavigateTab={navigateTab} />;
      case 'sec-summary':
        return <SysAdminDashboardTab section="security" onNavigateTab={navigateTab} />;
      case 'activity':
        return <SysAdminDashboardTab section="activity" onNavigateTab={navigateTab} />;
      case 'alerts':
        return <SysAdminDashboardTab section="alerts" onNavigateTab={navigateTab} />;

      case 'users':
        return <SysAdminUsersTab presetStatus="" />;
      case 'users-suspended':
        return <SysAdminUsersTab presetStatus="SUSPENDED" />;
      case 'users-inactive':
        return <SysAdminUsersTab presetStatus="INACTIVE" />;

      case 'roles':
        return <SysAdminRolesMatrixTab viewMode="roles" />;
      case 'matrix':
        return <SysAdminRolesMatrixTab viewMode="matrix" />;
      case 'assign':
        return <SysAdminRolesMatrixTab viewMode="assign" />;

      case 'branches':
        return <SysAdminBranchesTab />;
      case 'configs':
        return <SysAdminConfigTab presetCategory="ALL" />;
      case 'feature-flags':
        return <SysAdminConfigTab presetCategory="FEATURE_FLAG" />;

      case 'security':
        return <SysAdminSecurityTab focus="security" />;
      case 'sessions':
        return <SysAdminSecurityTab focus="sessions" />;
      case 'incidents':
        return <SysAdminSecurityTab focus="incidents" />;

      case 'monitoring':
        return <SysAdminMonitoringTab />;
      case 'audit-logs':
        return <SysAdminAuditTab />;
      case 'integrations':
        return <SysAdminIntegrationsTab />;
      case 'backups':
        return <SysAdminBackupsTab />;
      case 'notifications':
        return <SysAdminNotificationsMaintenanceTab mode="notifications" />;
      case 'maintenance':
        return <SysAdminNotificationsMaintenanceTab mode="maintenance" />;
      case 'reports':
        return <SysAdminReportsTab />;
      case 'profile':
        return <SysAdminProfileTab profile={profile} />;
      default:
        return <SysAdminDashboardTab section="overview" onNavigateTab={navigateTab} />;
    }
  };

  return (
    <div className="space-y-4">
      {/* Breadcrumb & Operations Status Bar */}
      <div className="bg-white border border-slate-200 rounded-xl px-4 py-2.5 shadow-sm flex flex-wrap items-center justify-between gap-2 text-xs">
        <div className="flex items-center gap-2 text-slate-600">
          <Shield className="w-4 h-4 text-slate-800" />
          <span className="font-semibold text-slate-900">System Administration</span>
          <span>/</span>
          <span className="font-medium text-blue-700">{SYSTEM_ADMIN_TAB_TITLES[activeTab] || activeTab}</span>
        </div>
        <div className="flex items-center gap-3">
          <span className="inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full bg-emerald-50 text-emerald-800 border border-emerald-200 font-semibold">
            <span className="w-2 h-2 rounded-full bg-emerald-500" /> System Status: Operational
          </span>
          {profile && (
            <button onClick={() => navigateTab('profile')} className="inline-flex items-center gap-1 text-slate-700 font-semibold hover:text-blue-700">
              <Bell className="w-3.5 h-3.5" /> {profile.adminId} ({profile.adminTier})
            </button>
          )}
        </div>
      </div>

      {renderTab()}
    </div>
  );
};

export default SystemAdminDashboard;
