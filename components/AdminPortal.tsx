import React, { useState } from 'react';
import {
  AlertTriangle,
  BarChart3,
  Filter,
  RefreshCw,
  Search,
  ShieldAlert,
  Users,
} from 'lucide-react';
import { COMPLAINT_CATEGORIES, PRIORITY_LEVELS } from '../constants';
import {
  UpdateComplaintClassificationPayload,
  UpdateComplaintStatusPayload,
} from '../services/complaintApi';
import {
  Complaint,
  ComplaintStatus,
  Department,
  EscalationLevel,
  Priority,
  Role,
  UserSession,
} from '../types';
import StaffComplaintCard from './StaffComplaintCard';
import AdminUserManagement from './AdminUserManagement';

interface AdminPortalProps {
  session: UserSession;
  complaints: Complaint[];
  isLoading: boolean;
  error: string;
  onRetry: () => void;
  onUpdateStatus: (complaintId: string, payload: UpdateComplaintStatusPayload) => Promise<void>;
  onUpdateClassification: (
    complaintId: string,
    payload: UpdateComplaintClassificationPayload
  ) => Promise<void>;
}

const AdminPortal: React.FC<AdminPortalProps> = ({
  session,
  complaints,
  isLoading,
  error,
  onRetry,
  onUpdateStatus,
  onUpdateClassification,
}) => {
  const [view, setView] = useState<'ALL' | 'ESCALATIONS' | 'USERS'>('ALL');
  const [searchTerm, setSearchTerm] = useState('');
  const [filterCategory, setFilterCategory] = useState<string>('ALL');
  const [filterStatus, setFilterStatus] = useState<string>('ALL');
  const [filterPriority, setFilterPriority] = useState<string>('ALL');
  const [filterDepartment, setFilterDepartment] = useState<string>('ALL');

  const filterComplaints = (list: Complaint[]) => {
    const query = searchTerm.trim().toLowerCase();
    return list.filter((c) => {
      const matchesSearch =
        !query ||
        c.title.toLowerCase().includes(query) ||
        c.description.toLowerCase().includes(query) ||
        c.studentId.toLowerCase().includes(query) ||
        c.category.toLowerCase().includes(query);

      const matchesCategory = filterCategory === 'ALL' || c.category === filterCategory;
      const matchesStatus = filterStatus === 'ALL' || c.status === filterStatus;
      const matchesPriority = filterPriority === 'ALL' || c.priority === filterPriority;
      const matchesDepartment = filterDepartment === 'ALL' || c.department === filterDepartment;

      return (
        matchesSearch &&
        matchesCategory &&
        matchesStatus &&
        matchesPriority &&
        matchesDepartment
      );
    });
  };

  const sortByPriority = (list: Complaint[]) => {
    return [...list].sort((a, b) => {
      const aVal = PRIORITY_LEVELS[a.priority as Priority] || 0;
      const bVal = PRIORITY_LEVELS[b.priority as Priority] || 0;
      if (bVal !== aVal) return bVal - aVal;
      return new Date(b.createdAt).getTime() - new Date(a.createdAt).getTime();
    });
  };

  const adminActionable = sortByPriority(
    filterComplaints(
      complaints.filter(
        (c) =>
          c.escalationLevel === EscalationLevel.ADMIN && c.status !== ComplaintStatus.RESOLVED
      )
    )
  );
  const allComplaints = sortByPriority(filterComplaints(complaints));
  const displayedComplaints = view === 'ESCALATIONS' ? adminActionable : allComplaints;

  return (
    <div className="role-board role-admin space-y-6 sm:space-y-8">
      <div className="flex flex-col md:flex-row justify-between items-start md:items-center gap-4">
        <div>
          <h2 className="text-2xl md:text-3xl font-bold text-slate-900">
            Governance Command
          </h2>
          <p className="text-slate-500 font-bold uppercase text-xs tracking-widest mt-1">
            Principal Office &bull; Institution Redressal Authority
          </p>
        </div>
        <div className="flex items-center gap-3 flex-wrap">
          <div className="flex bg-slate-200 p-1 rounded-2xl shadow-inner flex-wrap">
            <button
              type="button"
              onClick={() => setView('ALL')}
              className={`flex items-center space-x-2 px-5 py-3 rounded-xl text-xs font-black uppercase tracking-widest transition-all ${
                view === 'ALL'
                  ? 'bg-white text-slate-900 shadow-md'
                  : 'text-slate-500 hover:text-slate-700'
              }`}
            >
              <BarChart3 className="h-4 w-4" />
              <span>Master Inventory</span>
            </button>
            <button
              type="button"
              onClick={() => setView('ESCALATIONS')}
              className={`flex items-center space-x-2 px-5 py-3 rounded-xl text-xs font-black uppercase tracking-widest transition-all ${
                view === 'ESCALATIONS'
                  ? 'bg-white text-red-600 shadow-md'
                  : 'text-slate-500 hover:text-slate-700'
              }`}
            >
              <ShieldAlert className="h-4 w-4" />
              <span>Admin Queue</span>
              {adminActionable.length > 0 && (
                <span className="bg-red-600 text-white text-[9px] w-5 h-5 flex items-center justify-center rounded-full ml-1 animate-pulse">
                  {adminActionable.length}
                </span>
              )}
            </button>
            {session.role === Role.ADMIN && (
              <button
                type="button"
                onClick={() => setView('USERS')}
                className={`flex items-center space-x-2 px-5 py-3 rounded-xl text-xs font-black uppercase tracking-widest transition-all ${
                  view === 'USERS'
                    ? 'bg-white text-violet-700 shadow-md'
                    : 'text-slate-500 hover:text-slate-700'
                }`}
              >
                <Users className="h-4 w-4" />
                <span>User Management</span>
              </button>
            )}
          </div>
          {view !== 'USERS' && (
            <button
              type="button"
              onClick={onRetry}
              disabled={isLoading}
              title="Refresh complaints"
              className="p-3 bg-white border border-slate-200 rounded-2xl text-slate-500 hover:text-slate-900 transition-colors disabled:opacity-50"
            >
              <RefreshCw className={`h-4 w-4 ${isLoading ? 'animate-spin' : ''}`} />
            </button>
          )}
        </div>
      </div>

      {view === 'USERS' && session.role === Role.ADMIN ? (
        <AdminUserManagement session={session} />
      ) : (
        <>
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

      <div className="space-y-6">
        <div className="bg-white p-6 rounded-[2rem] border border-slate-100 shadow-sm space-y-6">
          <div className="flex flex-col md:flex-row md:items-center justify-between gap-4 border-b pb-6">
            <h3 className="text-2xl font-black text-slate-800 tracking-tighter uppercase">
              {view === 'ESCALATIONS' ? 'Admin Action Queue' : 'Full Institutional Audit'}
            </h3>
            <div className="relative w-full md:w-96">
              <Search className="absolute left-4 top-3.5 h-4 w-4 text-slate-400" />
              <input
                type="text"
                placeholder="Search by Title, ID, or Category..."
                value={searchTerm}
                onChange={(e) => setSearchTerm(e.target.value)}
                className="w-full pl-12 pr-4 py-3 bg-slate-100 border border-slate-200 rounded-xl text-sm font-bold focus:ring-2 focus:ring-blue-600 outline-none transition-all"
              />
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-4">
            <div className="flex items-center space-x-2">
              <Filter className="h-4 w-4 text-slate-400" />
              <span className="text-[10px] font-black text-slate-400 uppercase tracking-widest">
                Filters:
              </span>
            </div>

            <select
              aria-label="Filter by category"
              value={filterCategory}
              onChange={(e) => setFilterCategory(e.target.value)}
              className="bg-slate-50 border border-slate-200 rounded-lg px-3 py-1.5 text-[10px] font-black uppercase tracking-widest outline-none focus:ring-2 focus:ring-blue-600"
            >
              <option value="ALL">All Categories</option>
              {COMPLAINT_CATEGORIES.map((cat) => (
                <option key={cat} value={cat}>
                  {cat.replace('_', ' ')}
                </option>
              ))}
            </select>

            <select
              aria-label="Filter by status"
              value={filterStatus}
              onChange={(e) => setFilterStatus(e.target.value)}
              className="bg-slate-50 border border-slate-200 rounded-lg px-3 py-1.5 text-[10px] font-black uppercase tracking-widest outline-none focus:ring-2 focus:ring-blue-600"
            >
              <option value="ALL">All Statuses</option>
              {Object.values(ComplaintStatus).map((status) => (
                <option key={status} value={status}>
                  {status}
                </option>
              ))}
            </select>

            <select
              aria-label="Filter by priority"
              value={filterPriority}
              onChange={(e) => setFilterPriority(e.target.value)}
              className="bg-slate-50 border border-slate-200 rounded-lg px-3 py-1.5 text-[10px] font-black uppercase tracking-widest outline-none focus:ring-2 focus:ring-blue-600"
            >
              <option value="ALL">All Priorities</option>
              {Object.values(Priority).map((p) => (
                <option key={p} value={p}>
                  {p}
                </option>
              ))}
            </select>

            <select
              aria-label="Filter by department"
              value={filterDepartment}
              onChange={(e) => setFilterDepartment(e.target.value)}
              className="bg-slate-50 border border-slate-200 rounded-lg px-3 py-1.5 text-[10px] font-black uppercase tracking-widest outline-none focus:ring-2 focus:ring-blue-600"
            >
              <option value="ALL">All Departments</option>
              {Object.values(Department).map((dept) => (
                <option key={dept} value={dept}>
                  {dept}
                </option>
              ))}
            </select>

            <button
              type="button"
              onClick={() => {
                setFilterCategory('ALL');
                setFilterStatus('ALL');
                setFilterPriority('ALL');
                setFilterDepartment('ALL');
                setSearchTerm('');
              }}
              className="text-[10px] font-black text-blue-600 uppercase tracking-widest hover:underline"
            >
              Reset All
            </button>
          </div>
        </div>

        {isLoading ? (
          <div className="bg-white rounded-2xl p-8 sm:p-12 text-center border border-slate-100 shadow-sm">
            <RefreshCw className="h-10 w-10 text-blue-500 mx-auto mb-4 animate-spin" />
            <p className="text-slate-500 font-bold text-sm uppercase tracking-widest">
              Loading institutional complaints...
            </p>
          </div>
        ) : displayedComplaints.length === 0 ? (
          <div className="bg-white rounded-2xl p-8 sm:p-12 text-center border-2 border-dashed border-slate-200">
            <Search className="h-14 w-14 text-slate-200 mx-auto mb-4" />
            <p className="text-slate-400 font-black text-xl tracking-tighter uppercase">
              No Matching Complaints Found
            </p>
          </div>
        ) : (
          <div className="grid gap-4 sm:gap-5">
            {displayedComplaints.map((complaint) => {
              const canModify =
                complaint.escalationLevel === EscalationLevel.ADMIN &&
                complaint.status !== ComplaintStatus.RESOLVED;

              const readOnlyNotice =
                complaint.status !== ComplaintStatus.RESOLVED &&
                complaint.escalationLevel !== EscalationLevel.ADMIN
                  ? `Managed at ${complaint.escalationLevel} tier (read-only for Admin before escalation).`
                  : undefined;

              return (
                <StaffComplaintCard
                  key={complaint.id}
                  complaint={complaint}
                  viewerRole={Role.ADMIN}
                  canModify={canModify}
                  readOnlyNotice={readOnlyNotice}
                  onUpdateStatus={onUpdateStatus}
                  onUpdateClassification={onUpdateClassification}
                />
              );
            })}
          </div>
        )}
      </div>
        </>
      )}
    </div>
  );
};

export default AdminPortal;
