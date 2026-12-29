import React, { useEffect, useState } from 'react';
import {
  AlertTriangle,
  ArrowUpRight,
  CheckCircle2,
  Clock,
  MessageSquare,
  RefreshCw,
  Star,
} from 'lucide-react';
import { STATUS_COLORS } from '../constants';
import { ApiError } from '../services/apiClient';
import { fetchComplaintEscalationHistory } from '../services/complaintApi';
import { Complaint, ComplaintStatus, EscalationHistoryEntry } from '../types';

interface ComplaintHistoryTimelineProps {
  complaint: Complaint;
}

const ComplaintHistoryTimeline: React.FC<ComplaintHistoryTimelineProps> = ({ complaint }) => {
  const [escalationHistory, setEscalationHistory] = useState<EscalationHistoryEntry[]>([]);
  const [historyLoading, setHistoryLoading] = useState(false);
  const [historyError, setHistoryError] = useState('');
  const [retryCount, setRetryCount] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setHistoryLoading(true);
    setHistoryError('');

    fetchComplaintEscalationHistory(complaint.id)
      .then((entries) => {
        if (!cancelled) {
          setEscalationHistory(entries);
        }
      })
      .catch((error) => {
        if (!cancelled) {
          setHistoryError(
            error instanceof ApiError
              ? error.message
              : 'Unable to load escalation history.'
          );
        }
      })
      .finally(() => {
        if (!cancelled) {
          setHistoryLoading(false);
        }
      });

    return () => {
      cancelled = true;
    };
  }, [complaint.id, complaint.updatedAt, complaint.escalationLevel, retryCount]);

  const hasRemarks =
    Boolean(complaint.mentorRemarks) ||
    Boolean(complaint.hodRemarks) ||
    Boolean(complaint.adminRemarks);

  return (
    <div className="space-y-5">
      {hasRemarks && (
        <div className="grid gap-3">
          {complaint.mentorRemarks && (
            <div className="p-4 bg-blue-50/70 border border-blue-100 rounded-2xl">
              <div className="text-[10px] font-black text-blue-700 uppercase tracking-widest mb-1 flex items-center">
                <MessageSquare className="h-3 w-3 mr-1.5" /> Mentor Remarks
              </div>
              <p className="text-xs font-semibold text-slate-700">{complaint.mentorRemarks}</p>
            </div>
          )}
          {complaint.hodRemarks && (
            <div className="p-4 bg-amber-50/70 border border-amber-100 rounded-2xl">
              <div className="text-[10px] font-black text-amber-700 uppercase tracking-widest mb-1 flex items-center">
                <MessageSquare className="h-3 w-3 mr-1.5" /> HOD Remarks
              </div>
              <p className="text-xs font-semibold text-slate-700">{complaint.hodRemarks}</p>
            </div>
          )}
          {complaint.adminRemarks && (
            <div className="p-4 bg-purple-50/70 border border-purple-100 rounded-2xl">
              <div className="text-[10px] font-black text-purple-700 uppercase tracking-widest mb-1 flex items-center">
                <MessageSquare className="h-3 w-3 mr-1.5" /> Admin Remarks
              </div>
              <p className="text-xs font-semibold text-slate-700">{complaint.adminRemarks}</p>
            </div>
          )}
        </div>
      )}

      {complaint.feedback && (
        <div className="bg-amber-50/50 border border-amber-100 rounded-2xl p-4">
          <div className="flex items-center mb-1">
            <div className="flex mr-3">
              {[1, 2, 3, 4, 5].map((star) => (
                <Star
                  key={star}
                  className={`h-3.5 w-3.5 ${
                    complaint.feedback!.rating >= star
                      ? 'fill-amber-400 text-amber-400'
                      : 'text-slate-200'
                  }`}
                />
              ))}
            </div>
            <span className="text-[10px] font-black text-amber-800 uppercase tracking-widest">
              Student Rating ({complaint.feedback.rating}/5)
            </span>
          </div>
          {complaint.feedback.comment && (
            <p className="text-[11px] text-slate-600 font-bold italic">
              "{complaint.feedback.comment}"
            </p>
          )}
        </div>
      )}

      {(historyLoading || historyError || escalationHistory.length > 0) && (
        <div className="pt-4 border-t border-slate-100">
          <div className="flex items-center justify-between gap-2 mb-3">
            <div className="text-[10px] font-black text-red-600 uppercase tracking-widest flex items-center">
              <ArrowUpRight className="h-3.5 w-3.5 mr-1.5" />
              Escalation History
            </div>
            {historyLoading && (
              <span className="text-[10px] font-bold text-slate-400 flex items-center">
                <RefreshCw className="h-3 w-3 mr-1 animate-spin" /> Loading...
              </span>
            )}
          </div>

          {historyError ? (
            <div
              role="alert"
              className="p-3 bg-red-50 border border-red-100 rounded-xl text-red-600 text-xs font-bold flex items-center justify-between gap-3"
            >
              <div className="flex items-center gap-2">
                <AlertTriangle className="h-4 w-4 shrink-0" />
                <span>{historyError}</span>
              </div>
              <button
                type="button"
                onClick={() => setRetryCount((c) => c + 1)}
                className="px-2.5 py-1 bg-white border border-red-200 rounded-lg text-[10px] font-black uppercase tracking-wider hover:bg-red-100 transition-colors"
              >
                Retry
              </button>
            </div>
          ) : (
            <div className="space-y-3">
              {escalationHistory.map((entry) => (
                <div
                  key={entry.id}
                  className="p-3.5 bg-red-50/50 border border-red-100 rounded-2xl space-y-1.5"
                >
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <span className="text-[10px] font-black text-red-700 uppercase tracking-widest">
                      {entry.previousLevel} &rarr; {entry.newLevel}
                    </span>
                    <span className="text-[9px] text-slate-500 font-black bg-white px-2.5 py-0.5 rounded-full border border-red-100">
                      {new Date(entry.escalatedAt).toLocaleString()}
                    </span>
                  </div>
                  <div className="text-[10px] font-bold text-slate-500">
                    Escalated by {entry.escalatedBy}
                  </div>
                  <p className="text-[11px] font-semibold text-slate-700 italic leading-relaxed">
                    "{entry.reason}"
                  </p>
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      {complaint.statusHistory && complaint.statusHistory.length > 0 && (
        <div className="pt-4 border-t border-slate-100">
          <div className="text-[10px] font-black text-slate-400 uppercase tracking-widest mb-4 flex items-center">
            <Clock className="h-3 w-3 mr-2" />
            Grievance Audit Timeline
          </div>
          <div className="relative space-y-5 before:absolute before:left-[11px] before:top-2 before:bottom-2 before:w-[2px] before:bg-slate-100">
            {complaint.statusHistory.map((update, idx) => {
              const badgeClass =
                STATUS_COLORS[update.status as keyof typeof STATUS_COLORS] ||
                'bg-slate-100 text-slate-800';
              return (
                <div key={idx} className="relative pl-9">
                  <div
                    className={`absolute left-0 top-1 w-6 h-6 rounded-full border-4 border-white shadow-sm flex items-center justify-center z-10 ${badgeClass}`}
                  >
                    {update.status === ComplaintStatus.RESOLVED ? (
                      <CheckCircle2 className="h-3 w-3" />
                    ) : (
                      <Clock className="h-3 w-3" />
                    )}
                  </div>
                  <div className="flex flex-col md:flex-row md:items-center justify-between gap-1">
                    <div>
                      <span className="text-[11px] font-black text-slate-800 uppercase tracking-tighter">
                        {update.status}
                      </span>
                      <div className="text-[10px] text-slate-400 font-bold">
                        Action by {update.updatedBy}
                      </div>
                    </div>
                    <div className="text-[9px] text-slate-400 font-black bg-slate-50 px-3 py-1 rounded-full border border-slate-100 w-fit">
                      {new Date(update.timestamp).toLocaleString()}
                    </div>
                  </div>
                  {update.remarks && (
                    <div className="mt-2 p-3 bg-slate-50/70 rounded-xl text-[11px] font-semibold text-slate-600 italic border border-slate-100 leading-relaxed">
                      "{update.remarks}"
                    </div>
                  )}
                </div>
              );
            })}
          </div>
        </div>
      )}
    </div>
  );
};

export default ComplaintHistoryTimeline;
