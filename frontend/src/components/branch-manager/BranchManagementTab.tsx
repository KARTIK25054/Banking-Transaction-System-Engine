import React, { useState, useEffect } from 'react';
import { Building2, Clock, Save, CheckCircle2, AlertCircle } from 'lucide-react';
import { branchManagerApi } from '../../services/api';
import { BranchSummaryData } from '../../types';
import { formatInr, statusBadge } from './branchFormatters';
import { useAuth } from '../../context/AuthContext';
import { hasPermission } from '../../utils/rbac';

interface Props {
  branch: BranchSummaryData | null;
  onUpdated: () => void;
}

export const BranchManagementTab: React.FC<Props> = ({ branch, onUpdated }) => {
  const { user } = useAuth();
  const canEdit = hasPermission(user, 'BRANCH_DETAILS_UPDATE');

  const [operatingHours, setOperatingHours] = useState(branch?.operatingHours || '');
  const [operationalStatus, setOperationalStatus] = useState(branch?.operationalStatus || 'OPEN');
  const [dailyCashLimit, setDailyCashLimit] = useState(String(branch?.dailyCashLimit || 5000000));
  const [highValueTxnThreshold, setHighValueTxnThreshold] = useState(String(branch?.highValueTxnThreshold || 200000));
  const [reason, setReason] = useState('');
  const [saving, setSaving] = useState(false);
  const [msg, setMsg] = useState<{ type: 'ok' | 'err'; text: string } | null>(null);

  useEffect(() => {
    if (branch) {
      setOperatingHours(branch.operatingHours || '');
      setOperationalStatus(branch.operationalStatus || 'OPEN');
      setDailyCashLimit(String(branch.dailyCashLimit ?? 5000000));
      setHighValueTxnThreshold(String(branch.highValueTxnThreshold ?? 200000));
    }
  }, [branch]);

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!reason.trim() || reason.trim().length < 5) {
      setMsg({ type: 'err', text: 'Please record a valid operational reason (min 5 characters).' });
      return;
    }
    setSaving(true);
    setMsg(null);
    try {
      await branchManagerApi.updateBranchConfig({
        operatingHours,
        operationalStatus,
        dailyCashLimit: Number(dailyCashLimit),
        highValueTxnThreshold: Number(highValueTxnThreshold),
        reason,
      });
      setReason('');
      setMsg({ type: 'ok', text: 'Branch operational configuration updated and logged in audit trail.' });
      onUpdated();
    } catch (err: any) {
      setMsg({ type: 'err', text: err?.response?.data?.message || 'Failed to update branch configuration.' });
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="space-y-5">
      <div className="grid grid-cols-1 md:grid-cols-4 gap-4">
        <div className="p-4 rounded-2xl bg-[#E9D9C0] border border-[#CEB896]">
          <div className="text-[11px] font-semibold uppercase text-[#3F3124]">Branch Code &amp; IFSC</div>
          <div className="text-lg font-bold text-[#1B130D] font-mono mt-1">{branch?.branchCode}</div>
          <div className="text-xs text-[#3F3124]">IFSC: {branch?.ifscCode}</div>
        </div>
        <div className="p-4 rounded-2xl bg-[#E9D9C0] border border-[#CEB896]">
          <div className="text-[11px] font-semibold uppercase text-[#3F3124]">Branch Name &amp; City</div>
          <div className="text-base font-bold text-[#1B130D] mt-1">{branch?.branchName}</div>
          <div className="text-xs text-[#3F3124]">{branch?.city}</div>
        </div>
        <div className="p-4 rounded-2xl bg-[#E9D9C0] border border-[#CEB896]">
          <div className="text-[11px] font-semibold uppercase text-[#3F3124]">Vault Cash Position</div>
          <div className="text-lg font-bold text-[#70411A] mt-1">{formatInr(branch?.vaultCashBalance)}</div>
          <div className="text-xs text-[#3F3124]">Daily Cap: {formatInr(branch?.dailyCashLimit)}</div>
        </div>
        <div className="p-4 rounded-2xl bg-[#E9D9C0] border border-[#CEB896]">
          <div className="text-[11px] font-semibold uppercase text-[#3F3124]">Operational Status</div>
          <div className="mt-2">
            <span className={`px-2.5 py-1 rounded-full text-xs font-bold border ${statusBadge(branch?.operationalStatus)}`}>
              {branch?.operationalStatus || 'OPEN'}
            </span>
          </div>
        </div>
      </div>

      <form onSubmit={handleSave} className="p-5 rounded-2xl bg-[#EFE2CE] border border-[#CEB896] space-y-4">
        <div className="flex items-center gap-2 font-bold text-[#1B130D] border-b border-[#D9C7AB] pb-2">
          <Building2 className="w-4 h-4 text-[#70411A]" />
          <span>Branch Configuration, Operating Hours &amp; Approval Thresholds</span>
        </div>

        {msg && (
          <div className={`p-3 rounded-xl text-xs flex items-center gap-2 border ${
            msg.type === 'ok' ? 'bg-emerald-50 border-emerald-200 text-emerald-800' : 'bg-rose-50 border-rose-200 text-rose-800'
          }`}>
            {msg.type === 'ok' ? <CheckCircle2 className="w-4 h-4" /> : <AlertCircle className="w-4 h-4" />}
            <span>{msg.text}</span>
          </div>
        )}

        <div className="grid grid-cols-1 md:grid-cols-2 gap-4 text-xs">
          <div>
            <label className="font-semibold text-[#3F3124] flex items-center gap-1 mb-1">
              <Clock className="w-3.5 h-3.5" /> Operating Hours
            </label>
            <input
              value={operatingHours}
              onChange={(e) => setOperatingHours(e.target.value)}
              disabled={!canEdit}
              className="w-full rounded-xl border border-[#9A7C59] bg-white px-3 py-2 text-sm text-[#1B130D]"
              required
            />
          </div>
          <div>
            <label className="block font-semibold text-[#3F3124] mb-1">Branch Operational Status</label>
            <select
              value={operationalStatus}
              onChange={(e) => setOperationalStatus(e.target.value)}
              disabled={!canEdit}
              className="w-full rounded-xl border border-[#9A7C59] bg-white px-3 py-2 text-sm text-[#1B130D]"
            >
              <option value="OPEN">OPEN</option>
              <option value="RESTRICTED">RESTRICTED</option>
              <option value="MAINTENANCE">MAINTENANCE</option>
              <option value="CLOSED">CLOSED</option>
            </select>
          </div>
          <div>
            <label className="block font-semibold text-[#3F3124] mb-1">Daily Cash Limit (INR)</label>
            <input
              type="number"
              value={dailyCashLimit}
              onChange={(e) => setDailyCashLimit(e.target.value)}
              disabled={!canEdit}
              className="w-full rounded-xl border border-[#9A7C59] bg-white px-3 py-2 text-sm text-[#1B130D]"
            />
          </div>
          <div>
            <label className="block font-semibold text-[#3F3124] mb-1">High-Value Transaction Threshold (INR)</label>
            <input
              type="number"
              value={highValueTxnThreshold}
              onChange={(e) => setHighValueTxnThreshold(e.target.value)}
              disabled={!canEdit}
              className="w-full rounded-xl border border-[#9A7C59] bg-white px-3 py-2 text-sm text-[#1B130D]"
            />
          </div>
        </div>

        {canEdit && (
          <>
            <div className="text-xs">
              <label className="block font-semibold text-[#3F3124] mb-1">Audit Reason (Mandatory)</label>
              <input
                value={reason}
                onChange={(e) => setReason(e.target.value)}
                placeholder="State compliance or operational reason for threshold/status adjustment..."
                className="w-full rounded-xl border border-[#9A7C59] bg-white px-3 py-2 text-sm text-[#1B130D]"
                required
              />
            </div>
            <button
              type="submit"
              disabled={saving}
              className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-[#70411A] hover:bg-[#542F11] text-white text-xs font-semibold disabled:opacity-50"
            >
              <Save className="w-4 h-4" />
              {saving ? 'Saving...' : 'Save Configuration'}
            </button>
          </>
        )}
      </form>
    </div>
  );
};
