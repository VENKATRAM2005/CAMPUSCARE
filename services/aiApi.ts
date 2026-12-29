import { ComplaintCategory, Priority } from '../types';
import { apiFetch } from './apiClient';

export interface ComplaintAnalysis {
  analysisId: number;
  suggestedCategory: ComplaintCategory;
  suggestedPriority: Priority;
  suggestedDepartment: string;
  summary: string;
  createdAt: string;
}

export const analyzeComplaint = (title: string, description: string): Promise<ComplaintAnalysis> =>
  apiFetch<ComplaintAnalysis>('/api/ai/analyze', {
    method: 'POST',
    body: JSON.stringify({ title, description }),
  });
