import React from 'react';
import { AlertTriangle, BarChart3, CheckCircle2, Clock3, Layers3, RefreshCw } from 'lucide-react';
import { ComplaintStatistics } from '../services/statisticsApi';

interface Props { statistics: ComplaintStatistics | null; loading: boolean; error: string; onRetry: () => void; }

const distributionColors: Record<string, string> = {
  HIGH: 'bg-red-500', MEDIUM: 'bg-amber-500', LOW: 'bg-emerald-500',
  POSITIVE: 'bg-emerald-500', NEUTRAL: 'bg-slate-400', NEGATIVE: 'bg-rose-500',
  ACADEMIC: 'bg-blue-500', FACILITIES: 'bg-violet-500', ADMINISTRATIVE: 'bg-amber-500',
};

const Distribution: React.FC<{ title: string; values: Record<string, number> }> = ({ title, values }) => {
  const entries = Object.entries(values);
  const max = Math.max(1, ...entries.map(([, count]) => count));
  return <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
    <h3 className="mb-4 text-sm font-semibold text-slate-800">{title}</h3>
    {entries.length === 0 ? <p className="text-sm text-slate-500">{title === 'Sentiment' ? 'No sentiment data available' : 'No complaints yet'}</p> : <div className="space-y-3">{entries.map(([label, count]) => <div key={label}>
      <div className="mb-1 flex items-center justify-between gap-3 text-xs"><span className="truncate font-medium text-slate-600">{label.replaceAll('_', ' ')}</span><span className="font-semibold tabular-nums text-slate-800">{count}</span></div>
      <div className="h-1.5 overflow-hidden rounded-full bg-slate-100"><div className={`h-full rounded-full ${distributionColors[label] ?? 'bg-blue-500'}`} style={{ width: `${(count / max) * 100}%` }} /></div>
    </div>)}</div>}
  </section>;
};

const ComplaintDashboard: React.FC<Props> = ({ statistics, loading, error, onRetry }) => {
  const cards = statistics ? [
    { label: 'Total complaints', count: statistics.total, icon: Layers3, tone: 'blue' },
    { label: 'Pending', count: statistics.pending, icon: Clock3, tone: 'amber' },
    { label: 'In progress', count: statistics.inProgress, icon: BarChart3, tone: 'violet' },
    { label: 'Resolved', count: statistics.resolved, icon: CheckCircle2, tone: 'emerald' },
  ] : [];
  const tones: Record<string, string> = { blue: 'text-blue-700 bg-blue-50 border-blue-100', amber: 'text-amber-700 bg-amber-50 border-amber-100', violet: 'text-violet-700 bg-violet-50 border-violet-100', emerald: 'text-emerald-700 bg-emerald-50 border-emerald-100' };
  return <section className="mb-8 space-y-4" aria-label="Complaint dashboard">
    <div className="flex items-center gap-2"><BarChart3 className="h-4 w-4 text-blue-600" /><h2 className="text-sm font-semibold text-slate-800">Complaint overview</h2></div>
    {loading ? <div role="status" className="rounded-2xl border border-slate-200 bg-white p-8 text-center text-sm text-slate-500"><RefreshCw className="mx-auto mb-2 h-5 w-5 animate-spin text-blue-600" />Loading statistics…</div> : error ? <div role="alert" className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-red-200 bg-red-50 p-4 text-sm text-red-800"><span className="flex items-center gap-2"><AlertTriangle className="h-4 w-4" />{error}</span><button onClick={onRetry} className="rounded-lg px-3 py-2 font-semibold underline underline-offset-2">Retry</button></div> : statistics && <>
      <div className="grid grid-cols-2 gap-3 xl:grid-cols-4">{cards.map(({ label, count, icon: Icon, tone }) => <article key={label} className="relative overflow-hidden rounded-2xl border border-slate-200 bg-white p-4 shadow-sm"><div className={`mb-3 flex h-9 w-9 items-center justify-center rounded-xl border ${tones[tone]}`}><Icon className="h-4 w-4" /></div><p className="text-2xl font-bold tabular-nums text-slate-900">{count}</p><p className="mt-1 text-sm text-slate-600">{label}</p><span className={`absolute inset-x-0 bottom-0 h-1 ${tone === 'blue' ? 'bg-blue-500' : tone === 'amber' ? 'bg-amber-500' : tone === 'violet' ? 'bg-violet-500' : 'bg-emerald-500'}`} /></article>)}</div>
      {statistics.total === 0 ? <div className="rounded-2xl border border-dashed border-slate-300 bg-white px-5 py-6 text-center text-sm text-slate-500">Your dashboard will show complaint distributions when complaints are available.</div> : <div className="grid gap-3 md:grid-cols-3"><Distribution title="By category" values={statistics.categories} /><Distribution title="By priority" values={statistics.priorities} />{statistics.sentiments && <Distribution title="Sentiment" values={statistics.sentiments} />}</div>}
    </>}
  </section>;
};
export default ComplaintDashboard;