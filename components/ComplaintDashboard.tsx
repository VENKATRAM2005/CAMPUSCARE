import React from 'react';
import { AlertTriangle, BarChart3, RefreshCw } from 'lucide-react';
import { ComplaintStatistics } from '../services/statisticsApi';

interface Props {
  statistics: ComplaintStatistics | null;
  loading: boolean;
  error: string;
  onRetry: () => void;
}

const Distribution: React.FC<{ title: string; values: Record<string, number> }> = ({ title, values }) => {
  const entries = Object.entries(values);
  return <section className="bg-white rounded-2xl border border-slate-100 p-5 shadow-sm">
    <h3 className="text-xs font-black uppercase tracking-widest text-slate-500 mb-4">{title}</h3>
    {entries.length === 0 ? <p className="text-xs font-semibold text-slate-400">No complaints yet</p> : <div className="space-y-3">{entries.map(([label, count]) => <div key={label} className="flex items-center gap-3 text-xs">
      <span className="flex-1 font-bold text-slate-600">{label.replace('_', ' ')}</span><span className="font-black text-slate-900">{count}</span>
    </div>)}</div>}
  </section>;
};

const ComplaintDashboard: React.FC<Props> = ({ statistics, loading, error, onRetry }) => (
  <section className="space-y-4" aria-label="Complaint dashboard">
    <div className="flex items-center gap-2 text-slate-500"><BarChart3 className="w-4 h-4 text-blue-600" /><h2 className="text-xs font-black uppercase tracking-widest">Complaint overview</h2></div>
    {loading ? <div className="rounded-2xl bg-white border border-slate-100 p-8 flex justify-center"><RefreshCw className="w-5 h-5 animate-spin text-blue-500" /></div> : error ? <div role="alert" className="rounded-2xl bg-red-50 border border-red-100 p-4 text-sm font-bold text-red-700 flex items-center justify-between"><span className="flex items-center gap-2"><AlertTriangle className="w-4 h-4" />{error}</span><button onClick={onRetry} className="underline">Retry</button></div> : statistics && <>
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-3">{[['Total', statistics.total], ['Pending', statistics.pending], ['In progress', statistics.inProgress], ['Resolved', statistics.resolved]].map(([label, count]) => <div key={label} className="bg-white rounded-2xl border border-slate-100 p-4 shadow-sm"><p className="text-[10px] font-black uppercase tracking-widest text-slate-400">{label}</p><p className="text-2xl font-black text-slate-900 mt-1">{count}</p></div>)}</div>
      {statistics.total === 0 ? <p className="text-xs font-semibold text-slate-400 px-1">No complaints to summarize yet.</p> : <div className="grid md:grid-cols-3 gap-3"><Distribution title="By category" values={statistics.categories} /><Distribution title="By priority" values={statistics.priorities} />{statistics.sentiments && <Distribution title="Sentiment" values={statistics.sentiments} />}</div>}
    </>}
  </section>
);

export default ComplaintDashboard;
