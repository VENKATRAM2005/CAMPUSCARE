import React, { useEffect, useState } from 'react';
import {
  AlertTriangle,
  ArrowUpRight,
  Building,
  CheckCircle2,
  Clock,
  Lock,
  Shield,
  Tag,
  User,
} from 'lucide-react';
import { COMPLAINT_CATEGORIES, PRIORITY_COLORS, STATUS_COLORS } from '../constants';
import { ApiError } from '../services/apiClient';
import {
  EscalateComplaintPayload,
  UpdateComplaintClassificationPayload,
  UpdateComplaintStatusPayload,
} from '../services/complaintApi';
import {
  Complaint,
  ComplaintCategory,
  ComplaintStatus,
  EscalationLevel,
  Priority,
  Role,
} from '../types';
import ComplaintHistoryTimeline from './ComplaintHistoryTimeline';

interface StaffComplaintCardProps {
  complaint: Complaint;
  viewerRole: Role;
  canModify: boolean;
  readOnlyNotice?: string;
  onUpdateStatus: (complaintId: string, payload: UpdateComplaintStatusPayload) => Promise<void>;
  onUpdateClassification: (
    complaintId: string,
    payload: UpdateComplaintClassificationPayload
  ) => Promise<void>;
  onEscalate?: (complaintId: string, payload: EscalateComplaintPayload) => Promise<void>;
}

const StaffComplaintCard: React.FC<StaffComplaintCardProps> = ({
  complaint,
  viewerRole,
  canModify,
  readOnlyNotice,
  onUpdateStatus,
  onUpdateClassification,
  onEscalate,
}) => {
  const [remarks, setRemarks] = useState('');
  const [selectedCategory, setSelectedCategory] = useState<ComplaintCategory>(complaint.category);
  const [selectedPriority, setSelectedPriority] = useState<Priority>(complaint.priority);
  const [isUpdatingStatus, setIsUpdatingStatus] = useState(false);
  const [isUpdatingClassification, setIsUpdatingClassification] = useState(false);
  const [showEscalationForm, setShowEscalationForm] = useState(false);
  const [escalationReason, setEscalationReason] = useState('');
  const [confirmingEscalation, setConfirmingEscalation] = useState(false);
  const [isEscalating, setIsEscalating] = useState(false);
  const [actionError, setActionError] = useState('');

  useEffect(() => {
    setSelectedCategory(complaint.category);
    setSelectedPriority(complaint.priority);
  }, [complaint.category, complaint.priority]);

  useEffect(() => {
    setShowEscalationForm(false);
    setConfirmingEscalation(false);
    setEscalationReason('');
  }, [complaint.escalationLevel, complaint.status]);

  const isBusy = isUpdatingStatus || isUpdatingClassification || isEscalating;
  const isResolved = complaint.status === ComplaintStatus.RESOLVED;

  const escalationTarget: EscalationLevel | null =
    onEscalate && canModify && !isResolved
      ? viewerRole === Role.MENTOR &&
        complaint.escalationLevel === EscalationLevel.MENTOR &&
        complaint.category !== ComplaintCategory.MENTOR_RELATED
        ? EscalationLevel.HOD
        : viewerRole === Role.HOD && complaint.escalationLevel === EscalationLevel.HOD
        ? EscalationLevel.ADMIN
        : null
      : null;

  const handleStatusChange = async (status: ComplaintStatus) => {
    if (isBusy || !canModify) return;
    setActionError('');

    if (remarks.trim().length > 2000) {
      setActionError('Remarks must be at most 2000 characters.');
      return;
    }

    setIsUpdatingStatus(true);
    try {
      await onUpdateStatus(complaint.id, {
        status,
        remarks: remarks.trim() || undefined,
      });
      setRemarks('');
    } catch (err) {
      setActionError(
        err instanceof ApiError ? err.message : 'Unable to update complaint status.'
      );
    } finally {
      setIsUpdatingStatus(false);
    }
  };

  const handleClassificationSave = async () => {
    if (isBusy || !canModify) return;
    setActionError('');

    setIsUpdatingClassification(true);
    try {
      await onUpdateClassification(complaint.id, {
        category: selectedCategory,
        priority: selectedPriority,
      });
    } catch (err) {
      setActionError(
        err instanceof ApiError ? err.message : 'Unable to update complaint classification.'
      );
    } finally {
      setIsUpdatingClassification(false);
    }
  };

  const handleReviewEscalation = () => {
    if (isBusy || !escalationTarget) return;
    setActionError('');

    const trimmed = escalationReason.trim();
    if (!trimmed) {
      setActionError('Escalation reason is required.');
      return;
    }
    if (trimmed.length > 1000) {
      setActionError('Escalation reason must be at most 1000 characters.');
      return;
    }
    setConfirmingEscalation(true);
  };

  const handleConfirmEscalation = async () => {
    if (isBusy || !escalationTarget || !onEscalate) return;
    setActionError('');

    const trimmed = escalationReason.trim();
    if (!trimmed) {
      setConfirmingEscalation(false);
      setActionError('Escalation reason is required.');
      return;
    }
    if (trimmed.length > 1000) {
      setConfirmingEscalation(false);
      setActionError('Escalation reason must be at most 1000 characters.');
      return;
    }

    setIsEscalating(true);
    try {
      await onEscalate(complaint.id, { reason: trimmed });
      setShowEscalationForm(false);
      setConfirmingEscalation(false);
      setEscalationReason('');
    } catch (err) {
      setConfirmingEscalation(false);
      setActionError(
        err instanceof ApiError ? err.message : 'Unable to escalate complaint.'
      );
    } finally {
      setIsEscalating(false);
    }
  };

  const classificationChanged =
    selectedCategory !== complaint.category || selectedPriority !== complaint.priority;

  const statusBadgeClass =
    STATUS_COLORS[complaint.status as keyof typeof STATUS_COLORS] || 'bg-slate-100 text-slate-800';
  const priorityBadgeClass = complaint.priority === Priority.HIGH
    ? 'bg-red-100 text-red-800 ring-1 ring-inset ring-red-200'
    : complaint.priority === Priority.MEDIUM
      ? 'bg-amber-100 text-amber-900 ring-1 ring-inset ring-amber-200'
      : 'bg-emerald-100 text-emerald-800 ring-1 ring-inset ring-emerald-200';
  const roleAccent = viewerRole === Role.MENTOR
    ? 'border-l-emerald-500'
    : viewerRole === Role.HOD
      ? 'border-l-amber-500'
      : viewerRole === Role.ADMIN
        ? 'border-l-violet-500'
        : 'border-l-blue-500';

  return (
    <div
      className={`bg-white rounded-2xl border border-l-4 transition-shadow duration-200 shadow-sm hover:shadow-md ${roleAccent} ${
        complaint.priority === Priority.HIGH && !isResolved
          ? 'border-red-300 escalated-pulse'
          : 'border-slate-200'
      }`}
    >
      <div className="p-4 sm:p-6 lg:p-7">
        <div className="flex min-w-0 flex-col gap-6 xl:flex-row xl:gap-8">
          <div className="flex-1 space-y-6">
            <div className="flex flex-wrap items-center gap-3">
              <span
                className={`px-4 py-1.5 rounded-full text-[10px] font-black uppercase tracking-widest shadow-sm ${statusBadgeClass}`}
              >
                {complaint.status}
              </span>
              <span
                className={`px-4 py-1.5 rounded-full text-[10px] font-black uppercase tracking-widest shadow-sm ${priorityBadgeClass}`}
              >
                {complaint.priority}
              </span>
              <span className="bg-slate-900 text-white px-4 py-1.5 rounded-full text-[10px] font-black uppercase tracking-widest flex items-center">
                <Shield className="h-3 w-3 mr-1.5" /> Tier: {complaint.escalationLevel}
              </span>
              <span className="bg-slate-50 text-slate-600 px-4 py-1.5 rounded-full text-[10px] font-black uppercase tracking-widest border border-slate-100">
                {complaint.category.replace('_', ' ')}
              </span>
              <span className={`px-4 py-1.5 rounded-full text-[10px] font-black uppercase tracking-widest ${complaint.sentiment ? 'bg-violet-50 text-violet-700' : 'bg-slate-100 text-slate-500'}`}>
                Sentiment: {complaint.sentiment ?? 'Not analysed'}
              </span>
              <div className="flex-1" />
              <span className="text-[10px] font-mono text-slate-400 font-bold uppercase tracking-widest">
                ID: #{complaint.id}
              </span>
            </div>

            <div>
              <h3 className="text-2xl md:text-3xl font-black text-slate-900 leading-tight tracking-tighter">
                {complaint.title}
              </h3>
              <p className="text-slate-600 font-medium text-base md:text-lg mt-3 leading-relaxed">
                {complaint.description}
              </p>
              {complaint.aiSummary && <div className="mt-4 p-4 rounded-2xl bg-indigo-50 border border-indigo-100 text-sm text-indigo-900"><p className="font-black text-[10px] uppercase tracking-widest mb-1">AI analysis</p><p>{complaint.aiSummary}</p><p className="mt-2 text-xs font-bold">Suggested: {complaint.aiSuggestedCategory?.replace('_', ' ')} · {complaint.aiSuggestedPriority}</p></div>}
              {complaint.imageUrl && (
                <div className="mt-5 w-full max-w-2xl rounded-[2rem] overflow-hidden border border-slate-100 shadow-md">
                  <img
                    src={complaint.imageUrl}
                    alt="Complaint evidence"
                    className="w-full h-auto object-cover"
                    referrerPolicy="no-referrer"
                  />
                </div>
              )}
            </div>

            <div className="grid md:grid-cols-3 gap-4 p-5 bg-slate-50/70 rounded-[1.5rem] border border-slate-100">
              <div className="flex items-center text-[11px] font-black text-slate-600 uppercase tracking-wider">
                <User className="h-4 w-4 mr-2.5 text-blue-500 shrink-0" />
                <span>
                  {complaint.studentName || 'Unknown'} &bull; {complaint.studentId || 'N/A'}
                  {complaint.studentDept ? ` (${complaint.studentDept})` : ''}
                </span>
              </div>
              <div className="flex items-center text-[11px] font-black text-slate-600 uppercase tracking-wider">
                <Building className="h-4 w-4 mr-2.5 text-amber-500 shrink-0" />
                <span>Handler Dept: {complaint.department}</span>
              </div>
              <div className="flex items-center text-[11px] font-black text-slate-500 uppercase tracking-wider">
                <Clock className="h-4 w-4 mr-2.5 text-slate-400 shrink-0" />
                <span>{new Date(complaint.createdAt).toLocaleString()}</span>
              </div>
            </div>

            {isResolved && complaint.resolvedByRole && (
              <div className="p-4 bg-emerald-50 border border-emerald-100 rounded-2xl flex items-center justify-between">
                <div className="flex items-center space-x-3">
                  <CheckCircle2 className="h-5 w-5 text-emerald-600" />
                  <span className="text-xs font-black text-emerald-900 uppercase tracking-widest">
                    Resolved by {complaint.resolvedByRole}
                  </span>
                </div>
                <span className="text-[10px] font-bold text-emerald-700">
                  {new Date(complaint.updatedAt).toLocaleString()}
                </span>
              </div>
            )}

            <ComplaintHistoryTimeline complaint={complaint} />
          </div>

          <div className="xl:w-88 xl:max-w-sm flex flex-col justify-start space-y-5 border-t xl:border-t-0 xl:border-l border-slate-100 pt-8 xl:pt-0 xl:pl-8">
            {canModify ? (
              <>
                <div className="space-y-2">
                  <label className="text-[10px] font-black text-slate-400 uppercase tracking-widest ml-1">
                    Action Remarks (Optional)
                  </label>
                  <textarea
                    value={remarks}
                    onChange={(e) => setRemarks(e.target.value)}
                    disabled={isBusy}
                    maxLength={2000}
                    className="w-full text-sm font-semibold p-4 bg-slate-50 border border-slate-200 rounded-2xl outline-none focus:ring-2 focus:ring-blue-600 transition-all disabled:opacity-60"
                    placeholder="Add status remarks..."
                    rows={3}
                  />
                </div>

                <div className="grid grid-cols-1 gap-2.5">
                  <button
                    type="button"
                    onClick={() => handleStatusChange(ComplaintStatus.IN_PROGRESS)}
                    disabled={isBusy || complaint.status === ComplaintStatus.IN_PROGRESS}
                    className={`w-full py-3.5 rounded-2xl text-[10px] font-black uppercase tracking-[0.2em] flex items-center justify-center space-x-2 transition-all disabled:opacity-50 disabled:cursor-not-allowed ${
                      complaint.status === ComplaintStatus.IN_PROGRESS
                        ? 'bg-blue-600 text-white shadow-md'
                        : 'bg-slate-100 text-slate-700 hover:bg-slate-200'
                    }`}
                  >
                    <Clock className="h-4 w-4" />
                    <span>
                      {isUpdatingStatus
                        ? 'Updating...'
                        : complaint.status === ComplaintStatus.IN_PROGRESS
                        ? 'In Progress'
                        : 'Start Progress'}
                    </span>
                  </button>

                  <button
                    type="button"
                    onClick={() => handleStatusChange(ComplaintStatus.RESOLVED)}
                    disabled={isBusy}
                    className="w-full py-3.5 rounded-2xl text-[10px] font-black uppercase tracking-[0.2em] bg-emerald-600 text-white hover:bg-emerald-700 flex items-center justify-center space-x-2 transition-all shadow-lg shadow-emerald-100 disabled:opacity-50 disabled:cursor-not-allowed"
                  >
                    <CheckCircle2 className="h-4 w-4" />
                    <span>{isUpdatingStatus ? 'Saving...' : 'Mark Resolved'}</span>
                  </button>
                </div>

                <div className="pt-4 border-t border-slate-100 space-y-3">
                  <div className="text-[10px] font-black text-slate-400 uppercase tracking-widest flex items-center">
                    <Tag className="h-3.5 w-3.5 mr-1.5" /> Classification Correction
                  </div>
                  <div className="grid grid-cols-2 gap-2">
                    <select
                      aria-label="Complaint category"
                      value={selectedCategory}
                      onChange={(e) => setSelectedCategory(e.target.value as ComplaintCategory)}
                      disabled={isBusy}
                      className="bg-slate-50 border border-slate-200 rounded-xl px-3 py-2.5 text-[11px] font-bold text-slate-700 outline-none focus:ring-2 focus:ring-blue-600 disabled:opacity-60"
                    >
                      {COMPLAINT_CATEGORIES.map((cat) => (
                        <option key={cat} value={cat}>
                          {cat.replace('_', ' ')}
                        </option>
                      ))}
                    </select>
                    <select
                      aria-label="Complaint priority"
                      value={
                        selectedCategory === ComplaintCategory.RAGGING
                          ? Priority.HIGH
                          : selectedPriority
                      }
                      onChange={(e) => setSelectedPriority(e.target.value as Priority)}
                      disabled={isBusy || selectedCategory === ComplaintCategory.RAGGING}
                      className="bg-slate-50 border border-slate-200 rounded-xl px-3 py-2.5 text-[11px] font-bold text-slate-700 outline-none focus:ring-2 focus:ring-blue-600 disabled:opacity-60"
                    >
                      {Object.values(Priority).map((p) => (
                        <option key={p} value={p}>
                          {p}
                        </option>
                      ))}
                    </select>
                  </div>
                  <button
                    type="button"
                    onClick={handleClassificationSave}
                    disabled={isBusy || !classificationChanged}
                    className="w-full py-3 rounded-xl text-[10px] font-black uppercase tracking-[0.15em] bg-slate-900 text-white hover:bg-slate-800 transition-all disabled:opacity-40 disabled:cursor-not-allowed"
                  >
                    {isUpdatingClassification ? 'Updating Classification...' : 'Update Classification'}
                  </button>
                </div>

                {escalationTarget && (
                  <div className="pt-4 border-t border-slate-100 space-y-3">
                    {!showEscalationForm ? (
                      <button
                        type="button"
                        onClick={() => {
                          setActionError('');
                          setShowEscalationForm(true);
                        }}
                        disabled={isBusy}
                        className="w-full py-3 rounded-xl text-[10px] font-black uppercase tracking-[0.15em] bg-red-50 text-red-700 border border-red-200 hover:bg-red-100 flex items-center justify-center space-x-2 transition-all disabled:opacity-50 disabled:cursor-not-allowed"
                      >
                        <ArrowUpRight className="h-3.5 w-3.5" />
                        <span>
                          Escalate to {escalationTarget === EscalationLevel.HOD ? 'HOD' : 'Admin'}
                        </span>
                      </button>
                    ) : (
                      <div className="p-4 bg-red-50/60 border border-red-100 rounded-2xl space-y-3">
                        <div className="flex items-center justify-between">
                          <span className="text-[10px] font-black text-red-700 uppercase tracking-widest flex items-center">
                            <ArrowUpRight className="h-3.5 w-3.5 mr-1" />
                            Escalate to {escalationTarget}
                          </span>
                          <span className="text-[10px] font-bold text-slate-400">
                            {escalationReason.trim().length}/1000
                          </span>
                        </div>

                        <textarea
                          aria-label="Escalation reason"
                          value={escalationReason}
                          onChange={(e) => setEscalationReason(e.target.value)}
                          disabled={isBusy || confirmingEscalation}
                          maxLength={1000}
                          rows={3}
                          placeholder={`Reason for escalating to ${escalationTarget}...`}
                          className="w-full text-xs font-semibold p-3 bg-white border border-red-200 rounded-xl outline-none focus:ring-2 focus:ring-red-500 disabled:opacity-60"
                        />

                        {confirmingEscalation ? (
                          <div className="space-y-2.5">
                            <p className="text-[11px] font-bold text-red-800 leading-snug">
                              Confirm escalation from {complaint.escalationLevel} to{' '}
                              {escalationTarget}? You will retain read-only access.
                            </p>
                            <div className="grid grid-cols-2 gap-2">
                              <button
                                type="button"
                                onClick={() => setConfirmingEscalation(false)}
                                disabled={isBusy}
                                className="py-2.5 rounded-xl text-[10px] font-black uppercase tracking-widest bg-white text-slate-600 border border-slate-200 hover:bg-slate-100 disabled:opacity-50"
                              >
                                Edit Reason
                              </button>
                              <button
                                type="button"
                                onClick={handleConfirmEscalation}
                                disabled={isBusy}
                                className="py-2.5 rounded-xl text-[10px] font-black uppercase tracking-widest bg-red-600 text-white hover:bg-red-700 disabled:opacity-50 disabled:cursor-not-allowed"
                              >
                                {isEscalating ? 'Escalating...' : 'Confirm Escalate'}
                              </button>
                            </div>
                          </div>
                        ) : (
                          <div className="grid grid-cols-2 gap-2">
                            <button
                              type="button"
                              onClick={() => {
                                setShowEscalationForm(false);
                                setEscalationReason('');
                                setActionError('');
                              }}
                              disabled={isBusy}
                              className="py-2.5 rounded-xl text-[10px] font-black uppercase tracking-widest bg-white text-slate-600 border border-slate-200 hover:bg-slate-100 disabled:opacity-50"
                            >
                              Cancel
                            </button>
                            <button
                              type="button"
                              onClick={handleReviewEscalation}
                              disabled={isBusy || !escalationReason.trim()}
                              className="py-2.5 rounded-xl text-[10px] font-black uppercase tracking-widest bg-red-600 text-white hover:bg-red-700 disabled:opacity-40 disabled:cursor-not-allowed"
                            >
                              Review Escalation
                            </button>
                          </div>
                        )}
                      </div>
                    )}
                  </div>
                )}
              </>
            ) : (
              <div className="text-center p-6 bg-slate-50 rounded-[2rem] border border-slate-100 space-y-2">
                {isResolved ? (
                  <CheckCircle2 className="h-9 w-9 text-emerald-500 mx-auto" />
                ) : (
                  <Lock className="h-9 w-9 text-slate-400 mx-auto" />
                )}
                <div className="text-slate-900 font-black text-[11px] uppercase tracking-[0.2em]">
                  {isResolved ? 'Case Closed' : 'Read-Only View'}
                </div>
                {readOnlyNotice && (
                  <p className="text-[11px] font-semibold text-slate-500 leading-relaxed">
                    {readOnlyNotice}
                  </p>
                )}
              </div>
            )}

            {actionError && (
              <div
                role="alert"
                className="p-3.5 bg-red-50 border border-red-100 rounded-xl text-red-600 text-xs font-bold flex items-start gap-2"
              >
                <AlertTriangle className="h-4 w-4 shrink-0 mt-0.5" />
                <span>{actionError}</span>
              </div>
            )}
          </div>
        </div>
      </div>
    </div>
  );
};

export default StaffComplaintCard;
