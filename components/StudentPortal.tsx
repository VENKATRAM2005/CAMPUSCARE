import React, { useEffect, useState } from 'react';
import {
  AlertTriangle,
  Building,
  CheckCircle2,
  ChevronRight,
  Clock,
  Layers,
  LayoutDashboard,
  Plus,
  RefreshCw,
  Search,
  Send,
  ShieldAlert,
  Star,
  Trash2,
  User,
  X,
  Zap,
} from 'lucide-react';
import {
  COMPLAINT_CATEGORIES,
  PRIORITY_COLORS,
  STATUS_COLORS,
} from '../constants';
import { ApiError } from '../services/apiClient';
import { analyzeComplaint, ComplaintAnalysis } from '../services/aiApi';
import { CreateComplaintPayload, SubmitFeedbackPayload } from '../services/complaintApi';
import {
  Complaint,
  ComplaintCategory,
  ComplaintStatus,
  EscalationLevel,
  Priority,
  UserSession,
} from '../types';
import ComplaintHistoryTimeline from './ComplaintHistoryTimeline';

interface StudentPortalProps {
  session: UserSession;
  complaints: Complaint[];
  isLoading: boolean;
  error: string;
  onRetry: () => void;
  onAddComplaint: (payload: CreateComplaintPayload) => Promise<void>;
  onSubmitFeedback: (complaintId: string, payload: SubmitFeedbackPayload) => Promise<void>;
  onDeleteComplaint: (id: string) => Promise<void>;
}

const TITLE_MAX_LENGTH = 200;
const DESCRIPTION_MAX_LENGTH = 2000;
const IMAGE_URL_MAX_LENGTH = 5000;
const FEEDBACK_COMMENT_MAX_LENGTH = 1000;

const StudentPortal: React.FC<StudentPortalProps> = ({
  session,
  complaints,
  isLoading,
  error: loadError,
  onRetry,
  onAddComplaint,
  onSubmitFeedback,
  onDeleteComplaint,
}) => {
  const [view, setView] = useState<'DASHBOARD' | 'FORM' | 'HISTORY'>('DASHBOARD');
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [withdrawingId, setWithdrawingId] = useState<string | null>(null);
  const [confirmDeleteId, setConfirmDeleteId] = useState<string | null>(null);
  const [feedbackComplaint, setFeedbackComplaint] = useState<Complaint | null>(null);
  const [rating, setRating] = useState(0);
  const [comment, setComment] = useState('');
  const [isSubmittingFeedback, setIsSubmittingFeedback] = useState(false);
  const [feedbackError, setFeedbackError] = useState('');
  const [historyError, setHistoryError] = useState('');

  const [formData, setFormData] = useState({
    category: ComplaintCategory.OTHERS,
    title: '',
    description: '',
    image: '',
  });
  const [formError, setFormError] = useState('');
  const [analysis, setAnalysis] = useState<ComplaintAnalysis | null>(null);
  const [isAnalyzing, setIsAnalyzing] = useState(false);
  const [analysisMessage, setAnalysisMessage] = useState('');
  const [selectedPriority, setSelectedPriority] = useState(Priority.MEDIUM);

  const stats = {
    pending: complaints.filter(
      (c) => c.status === ComplaintStatus.PENDING || c.status === ComplaintStatus.IN_PROGRESS
    ).length,
    resolved: complaints.filter((c) => c.status === ComplaintStatus.RESOLVED).length,
    escalated: complaints.filter(
      (c) => c.escalationLevel === EscalationLevel.HOD || c.escalationLevel === EscalationLevel.ADMIN
    ).length,
  };

  const recentUpdates = [...complaints]
    .sort((a, b) => new Date(b.updatedAt).getTime() - new Date(a.updatedAt).getTime())
    .slice(0, 3);

  useEffect(() => {
    const needsFeedback = complaints.find(
      (c) => c.status === ComplaintStatus.RESOLVED && !c.feedback
    );
    if (needsFeedback && !feedbackComplaint) {
      setFeedbackComplaint(needsFeedback);
      setFeedbackError('');
    }
  }, [complaints, feedbackComplaint]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (isSubmitting) return;
    setFormError('');

    const trimmedTitle = formData.title.trim();
    const trimmedDescription = formData.description.trim();

    if (!trimmedTitle) {
      setFormError('Title is required.');
      return;
    }
    if (trimmedTitle.length > TITLE_MAX_LENGTH) {
      setFormError(`Title must be at most ${TITLE_MAX_LENGTH} characters.`);
      return;
    }
    if (!trimmedDescription) {
      setFormError('Description is required.');
      return;
    }
    if (trimmedDescription.length > DESCRIPTION_MAX_LENGTH) {
      setFormError(`Description must be at most ${DESCRIPTION_MAX_LENGTH} characters.`);
      return;
    }
    if (formData.image && formData.image.length > IMAGE_URL_MAX_LENGTH) {
      setFormError(`Attachment exceeds maximum ${IMAGE_URL_MAX_LENGTH} characters.`);
      return;
    }

    setIsSubmitting(true);
    try {
      await onAddComplaint({
        title: trimmedTitle,
        description: trimmedDescription,
        category: formData.category,
        priority: selectedPriority,
        imageUrl: formData.image || undefined,
        ...(analysis ? { analysisId: analysis.analysisId } : {}),
      });

      setFormData((prev) => ({ ...prev, title: '', description: '', image: '' }));
      setAnalysis(null);
      setAnalysisMessage('');
      setView('HISTORY');
    } catch (err) {
      setFormError(
        err instanceof ApiError ? err.message : 'Failed to submit complaint. Please try again.'
      );
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleAnalyze = async () => {
    const title = formData.title.trim();
    const description = formData.description.trim();
    if (!title || !description || isAnalyzing) return;
    setAnalysis(null);
    setAnalysisMessage('');
    setIsAnalyzing(true);
    try {
      const result = await analyzeComplaint(title, description);
      setAnalysis(result);
      setFormData((current) => ({ ...current, category: result.suggestedCategory }));
      setSelectedPriority(result.suggestedPriority);
      setAnalysisMessage('AI suggestions are ready. You can change category and priority below.');
    } catch {
      setAnalysisMessage('AI analysis is unavailable. You can still submit your complaint manually.');
    } finally {
      setIsAnalyzing(false);
    }
  };

  const handleWithdraw = async (id: string) => {
    if (withdrawingId) return;
    setHistoryError('');
    setWithdrawingId(id);
    try {
      await onDeleteComplaint(id);
      setConfirmDeleteId(null);
    } catch (err) {
      setHistoryError(
        err instanceof ApiError ? err.message : 'Unable to withdraw complaint. Please try again.'
      );
    } finally {
      setWithdrawingId(null);
    }
  };

  const handleFeedbackSubmit = async () => {
    if (!feedbackComplaint || isSubmittingFeedback) return;
    setFeedbackError('');

    if (rating < 1 || rating > 5) {
      setFeedbackError('Please select a rating between 1 and 5 stars.');
      return;
    }
    if (comment.trim().length > FEEDBACK_COMMENT_MAX_LENGTH) {
      setFeedbackError(`Comment must be at most ${FEEDBACK_COMMENT_MAX_LENGTH} characters.`);
      return;
    }

    setIsSubmittingFeedback(true);
    try {
      await onSubmitFeedback(feedbackComplaint.id, {
        rating,
        comment: comment.trim(),
      });
      setFeedbackComplaint(null);
      setRating(0);
      setComment('');
    } catch (err) {
      setFeedbackError(
        err instanceof ApiError ? err.message : 'Unable to submit feedback. Please try again.'
      );
    } finally {
      setIsSubmittingFeedback(false);
    }
  };

  const handleImageUpload = (e: React.ChangeEvent<HTMLInputElement>) => {
    setFormError('');
    const file = e.target.files?.[0];
    if (file) {
      if (file.size > 2 * 1024 * 1024) {
        setFormError('Image size must be less than 2MB.');
        return;
      }
      const reader = new FileReader();
      reader.onloadend = () => {
        const result = typeof reader.result === 'string' ? reader.result : '';
        if (result.length > IMAGE_URL_MAX_LENGTH) {
          setFormError(
            `Encoded image exceeds the ${IMAGE_URL_MAX_LENGTH}-character limit. Please upload a smaller image or omit the attachment.`
          );
          return;
        }
        setFormData((prev) => ({ ...prev, image: result }));
      };
      reader.readAsDataURL(file);
    }
  };

  return (
    <div className="space-y-8 animate-in fade-in slide-in-from-bottom-4 duration-700">
      {/* Feedback Modal */}
      {feedbackComplaint && (
        <div className="fixed inset-0 z-[100] flex items-center justify-center p-4 bg-slate-900/60 backdrop-blur-sm animate-in fade-in duration-300">
          <div className="bg-white rounded-[2.5rem] w-full max-w-lg overflow-hidden shadow-2xl animate-in zoom-in-95 slide-in-from-bottom-8 duration-500">
            <div className="bg-blue-600 p-8 text-white relative">
              <button
                type="button"
                onClick={() => {
                  setFeedbackComplaint(null);
                  setFeedbackError('');
                }}
                disabled={isSubmittingFeedback}
                className="absolute top-6 right-6 p-2 hover:bg-white/20 rounded-full transition-colors disabled:opacity-50"
              >
                <X className="h-5 w-5" />
              </button>
              <CheckCircle2 className="h-12 w-12 mb-4" />
              <h3 className="text-2xl font-black uppercase tracking-tighter">
                Resolution Feedback
              </h3>
              <p className="text-blue-100 font-medium mt-1">
                Your grievance "{feedbackComplaint.title}" has been resolved. How was your
                experience?
              </p>
            </div>
            <div className="p-8 space-y-6">
              <div className="space-y-3">
                <label className="text-[10px] font-black text-slate-400 uppercase tracking-widest block text-center">
                  Rate the resolution
                </label>
                <div className="flex justify-center space-x-3">
                  {[1, 2, 3, 4, 5].map((star) => (
                    <button
                      type="button"
                      key={star}
                      onClick={() => setRating(star)}
                      disabled={isSubmittingFeedback}
                      aria-label={`Rate ${star} star`}
                      className="transition-transform active:scale-90 hover:scale-110 disabled:opacity-50"
                    >
                      <Star
                        className={`h-10 w-10 ${
                          rating >= star ? 'fill-amber-400 text-amber-400' : 'text-slate-200'
                        }`}
                      />
                    </button>
                  ))}
                </div>
              </div>
              <div className="space-y-2">
                <label className="text-[10px] font-black text-slate-400 uppercase tracking-widest ml-1">
                  Comments (Optional)
                </label>
                <textarea
                  value={comment}
                  onChange={(e) => setComment(e.target.value)}
                  disabled={isSubmittingFeedback}
                  maxLength={FEEDBACK_COMMENT_MAX_LENGTH}
                  className="w-full p-4 bg-slate-50 border border-slate-200 rounded-2xl focus:ring-2 focus:ring-blue-600 outline-none transition-all font-bold text-slate-700 text-sm disabled:opacity-60"
                  placeholder="Share your thoughts on the resolution..."
                  rows={3}
                />
              </div>

              {feedbackError && (
                <p
                  role="alert"
                  className="text-red-600 text-xs font-bold text-center bg-red-50 p-3 rounded-xl border border-red-100"
                >
                  {feedbackError}
                </p>
              )}

              <button
                type="button"
                onClick={handleFeedbackSubmit}
                disabled={isSubmittingFeedback}
                className="w-full py-5 bg-blue-600 text-white rounded-2xl font-black text-xs uppercase tracking-[0.2em] shadow-xl shadow-blue-100 hover:bg-blue-700 transition-all active:scale-95 disabled:opacity-60 disabled:cursor-not-allowed"
              >
                {isSubmittingFeedback ? 'Submitting Feedback...' : 'Submit Feedback'}
              </button>
            </div>
          </div>
        </div>
      )}

      <div className="flex flex-col md:flex-row justify-between items-start md:items-center gap-6">
        <div>
          <h2 className="text-3xl font-black text-slate-900 tracking-tighter uppercase">
            Student Hub
          </h2>
          <p className="text-slate-500 font-medium">
            Verified Identity: <span className="text-blue-600 font-bold">{session.name}</span>
          </p>
        </div>
        <div className="flex items-center gap-3 w-full md:w-auto">
          <div className="flex bg-slate-100 p-1 rounded-2xl shadow-inner w-full md:w-auto overflow-x-auto">
            <button
              type="button"
              onClick={() => setView('DASHBOARD')}
              className={`flex items-center space-x-2 px-6 py-3 rounded-xl text-[10px] font-black uppercase tracking-widest transition-all whitespace-nowrap ${
                view === 'DASHBOARD'
                  ? 'bg-white text-blue-600 shadow-md'
                  : 'text-slate-500 hover:text-slate-700'
              }`}
            >
              <LayoutDashboard className="h-4 w-4" />
              <span>Overview</span>
            </button>
            <button
              type="button"
              onClick={() => setView('HISTORY')}
              className={`flex items-center space-x-2 px-6 py-3 rounded-xl text-[10px] font-black uppercase tracking-widest transition-all whitespace-nowrap ${
                view === 'HISTORY'
                  ? 'bg-white text-blue-600 shadow-md'
                  : 'text-slate-500 hover:text-slate-700'
              }`}
            >
              <Search className="h-4 w-4" />
              <span>History</span>
            </button>
            <button
              type="button"
              onClick={() => setView('FORM')}
              className={`flex items-center space-x-2 px-6 py-3 rounded-xl text-[10px] font-black uppercase tracking-widest transition-all whitespace-nowrap ${
                view === 'FORM'
                  ? 'bg-white text-blue-600 shadow-md'
                  : 'text-slate-500 hover:text-slate-700'
              }`}
            >
              <Plus className="h-4 w-4" />
              <span>File New</span>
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

      {loadError && (
        <div
          role="alert"
          className="p-5 bg-red-50 border border-red-100 rounded-2xl text-red-700 text-sm font-bold flex items-center justify-between gap-4"
        >
          <div className="flex items-center gap-3">
            <AlertTriangle className="h-5 w-5 shrink-0" />
            <span>{loadError}</span>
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

      {view === 'DASHBOARD' && (
        <div className="space-y-8 animate-in fade-in slide-in-from-bottom-4 duration-500">
          <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
            <div className="bg-white p-8 rounded-[2rem] shadow-sm border border-slate-100 flex items-center space-x-6">
              <div className="bg-blue-50 p-4 rounded-2xl">
                <Clock className="h-8 w-8 text-blue-600" />
              </div>
              <div>
                <div className="text-3xl font-black text-slate-900">{stats.pending}</div>
                <div className="text-[10px] font-black text-slate-400 uppercase tracking-widest">
                  Active Triage
                </div>
              </div>
            </div>
            <div className="bg-white p-8 rounded-[2rem] shadow-sm border border-slate-100 flex items-center space-x-6">
              <div className="bg-emerald-50 p-4 rounded-2xl">
                <CheckCircle2 className="h-8 w-8 text-emerald-600" />
              </div>
              <div>
                <div className="text-3xl font-black text-slate-900">{stats.resolved}</div>
                <div className="text-[10px] font-black text-slate-400 uppercase tracking-widest">
                  Resolved Cases
                </div>
              </div>
            </div>
            <div className="bg-white p-8 rounded-[2rem] shadow-sm border border-slate-100 flex items-center space-x-6">
              <div className="bg-red-50 p-4 rounded-2xl">
                <ShieldAlert className="h-8 w-8 text-red-600" />
              </div>
              <div>
                <div className="text-3xl font-black text-slate-900">{stats.escalated}</div>
                <div className="text-[10px] font-black text-slate-400 uppercase tracking-widest">
                  HOD / Admin Tier
                </div>
              </div>
            </div>
          </div>

          <div className="bg-white rounded-[2.5rem] p-10 shadow-sm border border-slate-100">
            <h3 className="text-xl font-black text-slate-900 uppercase tracking-tighter mb-8 flex items-center">
              <Zap className="h-5 w-5 mr-3 text-amber-500" />
              Recent Activity Ledger
            </h3>
            {isLoading ? (
              <div className="text-center py-10">
                <RefreshCw className="h-8 w-8 text-blue-500 mx-auto mb-3 animate-spin" />
                <p className="text-slate-400 font-bold uppercase text-xs tracking-widest">
                  Loading complaints...
                </p>
              </div>
            ) : recentUpdates.length > 0 ? (
              <div className="space-y-4">
                {recentUpdates.map((update) => (
                  <div
                    key={update.id}
                    className="flex items-center justify-between p-6 bg-slate-50 rounded-2xl border border-slate-100 hover:border-blue-200 transition-all group"
                  >
                    <div className="flex items-center space-x-4">
                      <div
                        className={`w-2 h-2 rounded-full ${
                          STATUS_COLORS[update.status]?.split(' ')[0] || 'bg-slate-400'
                        }`}
                      />
                      <div>
                        <div className="text-sm font-black text-slate-800 group-hover:text-blue-600 transition-colors">
                          {update.title}
                        </div>
                        <div className="text-[10px] font-bold text-slate-400 uppercase tracking-widest mt-1">
                          Status: {update.status} &bull; Tier: {update.escalationLevel} &bull;
                          Updated {new Date(update.updatedAt).toLocaleDateString()}
                        </div>
                      </div>
                    </div>
                    <button
                      type="button"
                      onClick={() => setView('HISTORY')}
                      className="flex items-center space-x-2 text-[10px] font-black text-blue-600 uppercase tracking-widest hover:translate-x-1 transition-transform"
                    >
                      <span>Audit Details</span>
                      <ChevronRight className="h-4 w-4" />
                    </button>
                  </div>
                ))}
              </div>
            ) : (
              <div className="text-center py-10">
                <p className="text-slate-400 font-bold uppercase text-xs tracking-widest">
                  No activity recorded yet
                </p>
              </div>
            )}
          </div>
        </div>
      )}

      {view === 'FORM' && (
        <div className="bg-white rounded-[2.5rem] p-10 shadow-2xl border border-slate-100 max-w-4xl mx-auto">
          <h3 className="text-2xl font-black mb-10 flex items-center text-slate-800 tracking-tighter uppercase">
            <div className="bg-blue-600 p-3 rounded-2xl mr-4 shadow-lg shadow-blue-100">
              <Send className="h-6 w-6 text-white" />
            </div>
            Grievance Redressal Form
          </h3>
          <form onSubmit={handleSubmit} noValidate className="space-y-8">
            <div className="grid md:grid-cols-3 gap-6">
              <div className="space-y-2">
                <label className="text-[10px] font-black text-slate-400 uppercase tracking-widest ml-1">
                  Student ID
                </label>
                <div className="relative">
                  <Zap className="absolute left-4 top-4 h-4 w-4 text-slate-300" />
                  <input
                    type="text"
                    value={session.id}
                    readOnly
                    className="w-full pl-11 pr-4 py-4 bg-slate-50 border border-slate-100 rounded-2xl text-slate-500 font-bold cursor-not-allowed shadow-inner"
                  />
                </div>
              </div>
              <div className="space-y-2">
                <label className="text-[10px] font-black text-slate-400 uppercase tracking-widest ml-1">
                  Student Name
                </label>
                <div className="relative">
                  <User className="absolute left-4 top-4 h-5 w-5 text-slate-300" />
                  <input
                    type="text"
                    readOnly
                    value={session.name}
                    className="w-full pl-12 pr-4 py-4 bg-slate-50 border border-slate-100 rounded-2xl text-slate-500 font-bold cursor-not-allowed shadow-inner"
                  />
                </div>
              </div>
              <div className="space-y-2">
                <label className="text-[10px] font-black text-slate-400 uppercase tracking-widest ml-1">
                  Department (Account)
                </label>
                <div className="relative">
                  <Building className="absolute left-4 top-4 h-5 w-5 text-slate-300" />
                  <input
                    type="text"
                    readOnly
                    value={session.department || 'Not assigned'}
                    className="w-full pl-12 pr-4 py-4 bg-slate-50 border border-slate-100 rounded-2xl text-slate-500 font-bold cursor-not-allowed shadow-inner"
                  />
                </div>
              </div>
            </div>

            <div className="space-y-2">
              <button type="button" onClick={handleAnalyze} disabled={isSubmitting || isAnalyzing || !formData.title.trim() || !formData.description.trim()} className="px-5 py-3 rounded-xl bg-indigo-50 text-indigo-700 border border-indigo-100 text-[10px] font-black uppercase tracking-widest hover:bg-indigo-100 disabled:opacity-50">
                {isAnalyzing ? 'Analyzing...' : 'Get AI Suggestions'}
              </button>
              {analysisMessage && <p className="text-xs font-semibold text-slate-500">{analysisMessage}</p>}
              {analysis && <div className="p-4 rounded-2xl bg-indigo-50 border border-indigo-100 text-xs text-indigo-900 space-y-1">
                <p><strong>Suggested category:</strong> {analysis.suggestedCategory.replace('_', ' ')}</p>
                <p><strong>Suggested priority:</strong> {analysis.suggestedPriority}</p>
                <p><strong>Suggested department:</strong> {analysis.suggestedDepartment}</p>
                <p><strong>Summary:</strong> {analysis.summary}</p>
              </div>}
            </div>

            <div className="space-y-2">
              <label
                htmlFor="complaint-category"
                className="text-[10px] font-black text-slate-400 uppercase tracking-widest ml-1"
              >
                Grievance Taxonomy
              </label>
              <div className="relative">
                <Layers className="absolute left-4 top-4 h-5 w-5 text-slate-400" />
                <select
                  id="complaint-category"
                  value={formData.category}
                  onChange={(e) =>
                    setFormData({ ...formData, category: e.target.value as ComplaintCategory })
                  }
                  disabled={isSubmitting}
                  className="w-full pl-12 pr-4 py-4 bg-slate-50 border border-slate-200 rounded-2xl focus:ring-2 focus:ring-blue-600 outline-none transition-all appearance-none font-bold text-slate-700 disabled:opacity-60"
                >
                  {COMPLAINT_CATEGORIES.map((cat) => (
                    <option key={cat} value={cat}>
                      {cat.replace('_', ' ')}
                    </option>
                  ))}
                </select>
              </div>
            </div>

            <div className="space-y-2">
              <label htmlFor="complaint-priority" className="text-[10px] font-black text-slate-400 uppercase tracking-widest ml-1">Priority</label>
              <select id="complaint-priority" value={selectedPriority} onChange={(e) => setSelectedPriority(e.target.value as Priority)} disabled={isSubmitting || formData.category === ComplaintCategory.RAGGING} className="w-full px-4 py-4 bg-slate-50 border border-slate-200 rounded-2xl font-bold text-slate-700 disabled:opacity-60">
                {Object.values(Priority).map((priority) => <option key={priority} value={priority}>{priority}</option>)}
              </select>
            </div>

            <div className="space-y-2">
              <label
                htmlFor="complaint-title"
                className="text-[10px] font-black text-slate-400 uppercase tracking-widest ml-1"
              >
                Subject Header ({formData.title.length}/{TITLE_MAX_LENGTH})
              </label>
              <input
                id="complaint-title"
                type="text"
                maxLength={TITLE_MAX_LENGTH}
                value={formData.title}
                onChange={(e) => {
                  setFormData({ ...formData, title: e.target.value });
                  setAnalysis(null);
                }}
                disabled={isSubmitting}
                className="w-full px-6 py-4 bg-slate-50 border border-slate-200 rounded-2xl focus:ring-2 focus:ring-blue-600 outline-none transition-all font-bold text-slate-700 disabled:opacity-60"
                placeholder="Concise header for the issue"
              />
            </div>

            <div className="space-y-2">
              <label
                htmlFor="complaint-description"
                className="text-[10px] font-black text-slate-400 uppercase tracking-widest ml-1"
              >
                Detailed Narrative ({formData.description.length}/{DESCRIPTION_MAX_LENGTH})
              </label>
              <textarea
                id="complaint-description"
                rows={5}
                maxLength={DESCRIPTION_MAX_LENGTH}
                value={formData.description}
                onChange={(e) => {
                  setFormData({ ...formData, description: e.target.value });
                  setAnalysis(null);
                }}
                disabled={isSubmitting}
                className="w-full px-6 py-4 bg-slate-50 border border-slate-200 rounded-2xl focus:ring-2 focus:ring-blue-600 outline-none transition-all font-bold text-slate-700 disabled:opacity-60"
                placeholder="Describe your grievance in detail. Precise facts enable rapid resolution."
              />
            </div>

            <div className="space-y-2">
              <label className="text-[10px] font-black text-slate-400 uppercase tracking-widest ml-1">
                Evidence / Attachment (Optional)
              </label>
              <div className="flex items-center space-x-4">
                <label className="flex-1 cursor-pointer">
                  <div className="flex items-center justify-center w-full px-6 py-4 bg-slate-50 border-2 border-dashed border-slate-200 rounded-2xl hover:border-blue-400 hover:bg-blue-50 transition-all group">
                    <div className="flex flex-col items-center">
                      <Plus className="h-6 w-6 text-slate-400 group-hover:text-blue-600 mb-1" />
                      <span className="text-[10px] font-black text-slate-400 group-hover:text-blue-600 uppercase tracking-widest">
                        {formData.image ? 'Change Evidence' : 'Upload Evidence'}
                      </span>
                    </div>
                    <input
                      type="file"
                      accept="image/*"
                      onChange={handleImageUpload}
                      disabled={isSubmitting}
                      className="hidden"
                    />
                  </div>
                </label>
                {formData.image && (
                  <div className="relative w-20 h-20 rounded-2xl overflow-hidden border border-slate-200 group">
                    <img
                      src={formData.image}
                      alt="Evidence Preview"
                      className="w-full h-full object-cover"
                    />
                    <button
                      type="button"
                      onClick={() => setFormData((prev) => ({ ...prev, image: '' }))}
                      disabled={isSubmitting}
                      className="absolute inset-0 bg-slate-900/40 flex items-center justify-center opacity-0 group-hover:opacity-100 transition-opacity"
                    >
                      <X className="h-5 w-5 text-white" />
                    </button>
                  </div>
                )}
              </div>
            </div>

            {formError && (
              <div
                role="alert"
                className="p-5 bg-red-50 text-red-600 rounded-[1.5rem] text-sm font-bold flex items-center border border-red-100"
              >
                <AlertTriangle className="h-5 w-5 mr-3 shrink-0" />
                <span>{formError}</span>
              </div>
            )}

            <button
              type="submit"
              disabled={isSubmitting}
              className={`w-full py-6 rounded-2xl font-black text-xs uppercase tracking-[0.3em] text-white transition-all shadow-2xl ${
                isSubmitting
                  ? 'bg-slate-400 cursor-not-allowed'
                  : 'bg-blue-600 hover:bg-blue-700 shadow-blue-200'
              }`}
            >
              {isSubmitting ? 'Submitting Grievance...' : 'Submit Grievance'}
            </button>
          </form>
        </div>
      )}

      {view === 'HISTORY' && (
        <div className="grid gap-6">
          {historyError && (
            <div
              role="alert"
              className="p-4 bg-red-50 border border-red-100 rounded-2xl text-red-700 text-xs font-bold flex items-center gap-2"
            >
              <AlertTriangle className="h-4 w-4 shrink-0" />
              <span>{historyError}</span>
            </div>
          )}

          {isLoading ? (
            <div className="bg-white rounded-[2.5rem] p-20 text-center border border-slate-100 shadow-sm">
              <RefreshCw className="h-10 w-10 text-blue-500 mx-auto mb-4 animate-spin" />
              <p className="text-slate-400 font-bold text-sm uppercase tracking-widest">
                Loading grievance ledger...
              </p>
            </div>
          ) : complaints.length === 0 ? (
            <div className="bg-white rounded-[2.5rem] p-24 text-center border-2 border-dashed border-slate-200 shadow-sm">
              <Search className="h-10 w-10 text-slate-200 mx-auto mb-4" />
              <p className="text-slate-400 font-bold text-xl tracking-tight uppercase">
                Grievance Ledger Empty
              </p>
              <button
                type="button"
                onClick={() => setView('FORM')}
                className="mt-6 px-8 py-3 bg-blue-50 text-blue-600 rounded-xl font-black text-xs uppercase tracking-widest hover:bg-blue-100 transition-all"
              >
                File Initial Complaint
              </button>
            </div>
          ) : (
            complaints.map((complaint) => (
              <div
                key={complaint.id}
                className="group bg-white rounded-[2rem] p-8 shadow-sm border border-slate-100 flex flex-col md:flex-row gap-8 hover:shadow-2xl transition-all duration-300 relative overflow-hidden"
              >
                <div className="flex-1 space-y-5">
                  <div className="flex flex-wrap items-center gap-3">
                    <span
                      className={`px-4 py-1.5 rounded-full text-[10px] font-black uppercase tracking-widest ${
                        STATUS_COLORS[complaint.status] || 'bg-slate-100 text-slate-800'
                      }`}
                    >
                      {complaint.status}
                    </span>
                    <span
                      className={`px-4 py-1.5 rounded-full text-[10px] font-black uppercase tracking-widest ${
                        PRIORITY_COLORS[complaint.priority] || 'bg-slate-100 text-slate-800'
                      }`}
                    >
                      {complaint.priority}
                    </span>
                    {complaint.status === ComplaintStatus.PENDING && (
                      <div className="flex items-center ml-2">
                        {confirmDeleteId === complaint.id ? (
                          <div className="flex items-center space-x-2 animate-in fade-in zoom-in-95 duration-200">
                            <button
                              type="button"
                              onClick={() => handleWithdraw(complaint.id)}
                              disabled={withdrawingId === complaint.id}
                              className="flex items-center px-3 py-1 bg-red-600 text-white rounded-lg text-[10px] font-black uppercase tracking-widest hover:bg-red-700 transition-all disabled:opacity-60"
                            >
                              {withdrawingId === complaint.id
                                ? 'Withdrawing...'
                                : 'Confirm Withdraw'}
                            </button>
                            <button
                              type="button"
                              onClick={() => setConfirmDeleteId(null)}
                              disabled={withdrawingId === complaint.id}
                              className="p-1.5 bg-slate-100 text-slate-400 rounded-lg hover:bg-slate-200 transition-all"
                            >
                              <X className="h-3 w-3" />
                            </button>
                          </div>
                        ) : (
                          <button
                            type="button"
                            onClick={() => setConfirmDeleteId(complaint.id)}
                            className="p-2 text-slate-300 hover:text-red-500 hover:bg-red-50 rounded-full transition-all"
                            title="Withdraw pending grievance"
                          >
                            <Trash2 className="h-4 w-4" />
                          </button>
                        )}
                      </div>
                    )}
                    <span className="text-[10px] font-mono text-slate-400 font-bold ml-auto uppercase tracking-widest">
                      ID #{complaint.id}
                    </span>
                  </div>

                  <div>
                    <h3 className="text-2xl font-black text-slate-900 leading-tight group-hover:text-blue-600 transition-colors">
                      {complaint.title}
                    </h3>
                    <p className="text-slate-500 font-medium text-sm mt-3 leading-relaxed">
                      {complaint.description}
                    </p>
                    {complaint.aiSummary && (
                      <div className="mt-4 p-4 rounded-2xl bg-indigo-50 border border-indigo-100 text-sm text-indigo-900">
                        <p className="text-[10px] font-black uppercase tracking-widest mb-1">AI analysis</p>
                        <p>{complaint.aiSummary}</p>
                        <p className="mt-2 text-xs font-bold">Suggested: {complaint.aiSuggestedCategory?.replace('_', ' ')} · {complaint.aiSuggestedPriority}</p>
                      </div>
                    )}
                    {complaint.imageUrl && (
                      <div className="mt-4 w-full max-w-sm rounded-2xl overflow-hidden border border-slate-100 shadow-sm">
                        <img
                          src={complaint.imageUrl}
                          alt="Evidence"
                          className="w-full h-auto object-cover"
                          referrerPolicy="no-referrer"
                        />
                      </div>
                    )}
                  </div>

                  <div className="flex flex-wrap items-center gap-4 pt-1 text-[10px] font-black text-slate-400 uppercase tracking-widest">
                    <span className="flex items-center">
                      <Clock className="h-3.5 w-3.5 mr-1.5" />{' '}
                      {new Date(complaint.createdAt).toLocaleDateString()}
                    </span>
                    <span className="flex items-center text-blue-600 bg-blue-50 px-3 py-1 rounded-lg">
                      Handler Dept: {complaint.department}
                    </span>
                    <span>Category: {complaint.category.replace('_', ' ')}</span>
                    <span>Tier: {complaint.escalationLevel}</span>
                  </div>

                  <ComplaintHistoryTimeline complaint={complaint} />
                </div>

                <div className="md:w-64 flex flex-col justify-center border-t md:border-t-0 md:border-l border-slate-100 pt-8 md:pt-0 md:pl-10">
                  {complaint.status === ComplaintStatus.RESOLVED ? (
                    <div className="text-center bg-emerald-50 p-6 rounded-[1.5rem] border border-emerald-100">
                      <CheckCircle2 className="h-12 w-12 text-emerald-500 mx-auto mb-3" />
                      <span className="text-emerald-700 font-black text-[11px] block uppercase tracking-[0.2em]">
                        Resolved
                      </span>
                      {complaint.resolvedByRole && (
                        <div className="mt-2 text-[10px] text-slate-400 font-bold italic uppercase tracking-tighter">
                          By {complaint.resolvedByRole}
                        </div>
                      )}
                      {!complaint.feedback && (
                        <button
                          type="button"
                          onClick={() => {
                            setFeedbackComplaint(complaint);
                            setFeedbackError('');
                          }}
                          className="mt-4 px-4 py-2 bg-white text-emerald-600 border border-emerald-200 rounded-xl text-[10px] font-black uppercase tracking-widest hover:bg-emerald-600 hover:text-white transition-all shadow-sm"
                        >
                          Rate Resolution
                        </button>
                      )}
                    </div>
                  ) : (
                    <div className="text-center p-6">
                      <div className="relative inline-block mb-3">
                        <div className="absolute inset-0 bg-blue-600 rounded-full animate-ping opacity-10" />
                        <Clock className="h-10 w-10 text-blue-600 relative" />
                      </div>
                      <span className="text-slate-700 font-black text-[11px] block uppercase tracking-[0.2em]">
                        {complaint.status === ComplaintStatus.IN_PROGRESS
                          ? 'In Progress'
                          : 'Pending Review'}
                      </span>
                      <span className="text-[10px] text-slate-400 font-bold block mt-2 uppercase">
                        Tier: {complaint.escalationLevel}
                      </span>
                    </div>
                  )}
                </div>
              </div>
            ))
          )}
        </div>
      )}
    </div>
  );
};

export default StudentPortal;
