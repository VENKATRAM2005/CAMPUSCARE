import { apiFetch } from './apiClient';

export interface ComplaintStatistics {
  total: number;
  pending: number;
  inProgress: number;
  resolved: number;
  categories: Record<string, number>;
  priorities: Record<string, number>;
  sentiments: Record<string, number> | null;
}

export const fetchComplaintStatistics = () =>
  apiFetch<ComplaintStatistics>('/api/complaints/statistics', { method: 'GET' });
