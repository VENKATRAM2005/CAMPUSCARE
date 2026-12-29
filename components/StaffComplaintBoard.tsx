import React, { useState } from 'react';
import { AlertTriangle, Filter, RefreshCw } from 'lucide-react';
import {
  EscalateComplaintPayload,
  UpdateComplaintClassificationPayload,
  UpdateComplaintStatusPayload,
} from '../services/complaintApi';
import { Complaint, ComplaintStatus, EscalationLevel, Role, UserSession } from '../types';
import StaffComplaintCard from './StaffComplaintCard';

interface StaffComplaintBoardProps {
  title: string;
  subtitlePrefix: string;
  session: UserSession;
  viewerRole: Role;
  expectedLevel: EscalationLevel;
  complaints: Complaint[];
  isLoading: boolean;
  error: string;
  onRetry: () => void;
  onUpdateStatus: (complaintId: string, payload: UpdateComplaintStatusPayload) => Promise<void>;
  onUpdateClassification: (
    complaintId: string,
    payload: UpdateComplaintClassificationPayload
  ) => Promise<void>;
  onEscalate?: (complaintId: string, payload: EscalateComplaintPayload) => Promise<void>;
}

const StaffComplaintBoard: React.FC<StaffComplaintBoardProps> = ({
  title,
  subtitlePrefix,
  session,
  viewerRole,
  expectedLevel,
  complaints,
  isLoading,
  error,
  onRetry,
  onUpdateStatus,
  onUpdateClassification,
  onEscalate,
}) => {
  const [activeTab, setActiveTab] = useState<'ACTIVE' | 'RESOLVED'>('ACTIVE');

  const filtered = complaints.filter((complaint) =>
    activeTab === 'ACTIVE'
      ? complaint.status !== ComplaintStatus.RESOLVED
      : complaint.status === ComplaintStatus.RESOLVED
  );

  return (
    <div className={`role-board role-${viewerRole.toLowerCase()} space-y-6 sm:space-y-8`}>
      <div className="flex flex-col md:flex-row justify-between items-start md:items-center gap-6">
        <div>
          <h2 className="text-2xl md:text-3xl font-bold text-slate-900">
            {title}
          </h2>
          <div className="flex items-center mt-1 space-x-3 font-bold">
            <span className="text-slate-400">
              {session.department ? `${session.department} ${subtitlePrefix}` : subtitlePrefix}
            </span>
            <span className="text-blue-600 uppercase tracking-widest text-xs">{session.name}</span>
          </div>
        </div>

        <div className="flex items-center gap-3">
          <div className="flex bg-slate-200/60 p-1.5 rounded-[1.5rem] shadow-inner">
            <button
              type="button"
              onClick={() => setActiveTab('ACTIVE')}
              className={`px-4 py-2.5 rounded-xl text-xs font-black uppercase tracking-widest transition-all ${
                activeTab === 'ACTIVE' ? 'bg-white text-slate-900 shadow-md' : 'text-slate-500'
              }`}
            >
              Active
            </button>
            <button
              type="button"
              onClick={() => setActiveTab('RESOLVED')}
              className={`px-4 py-2.5 rounded-xl text-xs font-black uppercase tracking-widest transition-all ${
                activeTab === 'RESOLVED' ? 'bg-white text-emerald-600 shadow-md' : 'text-slate-500'
              }`}
            >
              Resolved
            </button>
          </div>
          <button
            type="button"
            onClick={onRetry}
            disabled={isLoading}
            title="Refresh complaints"
            className="p-3 bg-white border border-slate-200 rounded-2xl text-slate-500 hover:text-slate-900 transition-colors disabled:opacity-50"
          >
            <RefreshCw className={`h-4 w-4 ${isLoading ? 'animate-spin' : ''}`} />
          </button>
        </div>
      </div>

      {error && (
        <div
          role="alert"
          className="p-5 bg-red-50 border border-red-100 rounded-2xl text-red-700 text-sm font-bold flex items-center justify-between gap-4"
        >
          <div className="flex items-center gap-3">
            <AlertTriangle className="h-5 w-5 shrink-0" />
            <span>{error}</span>
          </div>
          <button
            type="button"
            onClick={onRetry}
            className="px-4 py-2 bg-white border border-red-200 rounded-xl text-xs font-black uppercase tracking-wider hover:bg-red-100 transition-colors"
          >
            Retry
          </button>
        </div>
      )}

      {isLoading ? (
        <div className="bg-white rounded-2xl p-8 sm:p-12 text-center border border-slate-100 shadow-sm">
          <RefreshCw className="h-10 w-10 text-blue-500 mx-auto mb-4 animate-spin" />
          <p className="text-slate-500 font-bold text-sm uppercase tracking-widest">
            Loading complaints...
          </p>
        </div>
      ) : filtered.length === 0 ? (
        <div className="bg-white rounded-2xl p-8 sm:p-12 text-center border-2 border-dashed border-slate-200">
          <Filter className="h-16 w-16 text-slate-200 mx-auto mb-5" />
          <p className="text-slate-400 font-black text-xl tracking-tighter uppercase">
            {activeTab === 'ACTIVE' ? 'No Active Complaints in Queue' : 'No Resolved Complaints'}
          </p>
        </div>
      ) : (
        <div className="grid gap-4 sm:gap-5">
          {filtered.map((complaint) => {
            const canModify =
              complaint.status !== ComplaintStatus.RESOLVED &&
              complaint.escalationLevel === expectedLevel;
            return (
              <StaffComplaintCard
                key={complaint.id}
                complaint={complaint}
                viewerRole={viewerRole}
                canModify={canModify}
                readOnlyNotice={
                  complaint.status !== ComplaintStatus.RESOLVED && !canModify
                    ? `Escalated to ${complaint.escalationLevel} tier (read-only access retained).`
                    : undefined
                }
                onUpdateStatus={onUpdateStatus}
                onUpdateClassification={onUpdateClassification}
                onEscalate={onEscalate}
              />
            );
          })}
        </div>
      )}
    </div>
  );
};

export default StaffComplaintBoard;
