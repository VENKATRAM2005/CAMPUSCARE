import {
  Complaint,
  ComplaintCategory,
  ComplaintStatus,
  Department,
  EscalationHistoryEntry,
  EscalationLevel,
  Priority,
} from '../types';
import { apiFetch } from './apiClient';

const COMPLAINTS_PATH = '/api/complaints';

export interface CreateComplaintPayload {
  title: string;
  description: string;
  category: ComplaintCategory;
  priority?: Priority;
  imageUrl?: string;
  analysisId?: number;
}

export interface UpdateComplaintStatusPayload {
  status: ComplaintStatus;
  remarks?: string;
}

export interface UpdateComplaintClassificationPayload {
  category: ComplaintCategory;
  priority?: Priority;
}

export interface SubmitFeedbackPayload {
  rating: number;
  comment?: string;
}

export interface EscalateComplaintPayload {
  reason: string;
}

const normalizeStatus = (rawStatus?: string): ComplaintStatus => {
  if (rawStatus === 'ESCALATED' || rawStatus === ComplaintStatus.IN_PROGRESS) {
    return ComplaintStatus.IN_PROGRESS;
  }
  if (rawStatus === ComplaintStatus.RESOLVED) {
    return ComplaintStatus.RESOLVED;
  }
  return ComplaintStatus.PENDING;
};

const inferEscalationLevel = (complaint: Partial<Complaint>): EscalationLevel => {
  if (complaint.escalationLevel) {
    return complaint.escalationLevel;
  }
  if (complaint.escalatedToAdmin) {
    return EscalationLevel.ADMIN;
  }
  if (
    complaint.category === ComplaintCategory.INFRASTRUCTURE ||
    complaint.category === ComplaintCategory.RAGGING ||
    complaint.category === ComplaintCategory.OTHERS
  ) {
    return EscalationLevel.ADMIN;
  }
  if (complaint.escalatedToHOD || complaint.category === ComplaintCategory.MENTOR_RELATED) {
    return EscalationLevel.HOD;
  }
  return EscalationLevel.MENTOR;
};

const normalizeComplaint = (complaint: Partial<Complaint>): Complaint => ({
  id: String(complaint.id ?? ''),
  studentId: complaint.studentId ?? '',
  studentName: complaint.studentName ?? '',
  studentDept: complaint.studentDept ?? undefined,
  title: complaint.title ?? '',
  description: complaint.description ?? '',
  category: complaint.category ?? ComplaintCategory.OTHERS,
  priority: complaint.priority ?? Priority.MEDIUM,
  status: normalizeStatus(complaint.status),
  department: complaint.department ?? Department.ADMINISTRATION,
  escalationLevel: inferEscalationLevel(complaint),
  createdAt: complaint.createdAt ?? new Date().toISOString(),
  updatedAt: complaint.updatedAt ?? complaint.createdAt ?? new Date().toISOString(),
  escalatedToAdmin: complaint.escalatedToAdmin ?? false,
  escalatedToHOD: complaint.escalatedToHOD ?? false,
  resolvedByRole: complaint.resolvedByRole ?? undefined,
  feedback: complaint.feedback ?? undefined,
  adminRemarks: complaint.adminRemarks ?? undefined,
  hodRemarks: complaint.hodRemarks ?? undefined,
  mentorRemarks: complaint.mentorRemarks ?? undefined,
  imageUrl: complaint.imageUrl ?? undefined,
  aiAnalysisId: complaint.aiAnalysisId,
  aiSuggestedCategory: complaint.aiSuggestedCategory,
  aiSuggestedPriority: complaint.aiSuggestedPriority,
  aiSummary: complaint.aiSummary,
  sentiment: complaint.sentiment,
  sentimentAnalyzedAt: complaint.sentimentAnalyzedAt,
  statusHistory: complaint.statusHistory ?? [],
});

export const fetchComplaints = async (): Promise<Complaint[]> => {
  const data = await apiFetch<Partial<Complaint>[]>(COMPLAINTS_PATH, {
    method: 'GET',
  });
  return data.map(normalizeComplaint);
};

export const fetchComplaintById = async (complaintId: string): Promise<Complaint> => {
  const data = await apiFetch<Partial<Complaint>>(`${COMPLAINTS_PATH}/${complaintId}`, {
    method: 'GET',
  });
  return normalizeComplaint(data);
};

export const createComplaint = async (payload: CreateComplaintPayload): Promise<Complaint> => {
  const body: CreateComplaintPayload = {
    title: payload.title,
    description: payload.description,
    category: payload.category,
    ...(payload.priority ? { priority: payload.priority } : {}),
    ...(payload.imageUrl ? { imageUrl: payload.imageUrl } : {}),
    ...(payload.analysisId ? { analysisId: payload.analysisId } : {}),
  };

  const data = await apiFetch<Partial<Complaint>>(COMPLAINTS_PATH, {
    method: 'POST',
    body: JSON.stringify(body),
  });

  return normalizeComplaint(data);
};

export const updateComplaintStatus = async (
  complaintId: string,
  payload: UpdateComplaintStatusPayload
): Promise<Complaint> => {
  const body: UpdateComplaintStatusPayload = {
    status: payload.status,
    ...(payload.remarks && payload.remarks.trim() ? { remarks: payload.remarks.trim() } : {}),
  };

  const data = await apiFetch<Partial<Complaint>>(`${COMPLAINTS_PATH}/${complaintId}/status`, {
    method: 'PATCH',
    body: JSON.stringify(body),
  });

  return normalizeComplaint(data);
};

export const updateComplaintClassification = async (
  complaintId: string,
  payload: UpdateComplaintClassificationPayload
): Promise<Complaint> => {
  const body: UpdateComplaintClassificationPayload = {
    category: payload.category,
    ...(payload.priority ? { priority: payload.priority } : {}),
  };

  const data = await apiFetch<Partial<Complaint>>(
    `${COMPLAINTS_PATH}/${complaintId}/classification`,
    {
      method: 'PATCH',
      body: JSON.stringify(body),
    }
  );

  return normalizeComplaint(data);
};

export const submitComplaintFeedback = async (
  complaintId: string,
  payload: SubmitFeedbackPayload
): Promise<Complaint> => {
  const body: SubmitFeedbackPayload = {
    rating: payload.rating,
    ...(payload.comment !== undefined ? { comment: payload.comment.trim() } : {}),
  };

  const data = await apiFetch<Partial<Complaint>>(`${COMPLAINTS_PATH}/${complaintId}/feedback`, {
    method: 'PUT',
    body: JSON.stringify(body),
  });

  return normalizeComplaint(data);
};

export const deleteComplaint = async (complaintId: string): Promise<void> => {
  await apiFetch<void>(`${COMPLAINTS_PATH}/${complaintId}`, {
    method: 'DELETE',
  });
};

const normalizeEscalationHistoryEntry = (
  entry: Partial<EscalationHistoryEntry>
): EscalationHistoryEntry => ({
  id: String(entry.id ?? ''),
  complaintId: String(entry.complaintId ?? ''),
  previousLevel: entry.previousLevel ?? EscalationLevel.MENTOR,
  newLevel: entry.newLevel ?? EscalationLevel.HOD,
  escalatedBy: entry.escalatedBy ?? '',
  reason: entry.reason ?? '',
  escalatedAt: entry.escalatedAt ?? new Date().toISOString(),
});

export const escalateComplaint = async (
  complaintId: string,
  payload: EscalateComplaintPayload
): Promise<Complaint> => {
  const body: EscalateComplaintPayload = {
    reason: payload.reason.trim(),
  };

  const data = await apiFetch<Partial<Complaint>>(
    `${COMPLAINTS_PATH}/${complaintId}/escalate`,
    {
      method: 'POST',
      body: JSON.stringify(body),
    }
  );

  return normalizeComplaint(data);
};

export const fetchComplaintEscalationHistory = async (
  complaintId: string
): Promise<EscalationHistoryEntry[]> => {
  const data = await apiFetch<Partial<EscalationHistoryEntry>[]>(
    `${COMPLAINTS_PATH}/${complaintId}/escalation-history`,
    {
      method: 'GET',
    }
  );

  return data.map(normalizeEscalationHistoryEntry);
};
