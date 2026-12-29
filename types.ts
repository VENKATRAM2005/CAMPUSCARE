
export enum Role {
  STUDENT = 'STUDENT',
  MENTOR = 'MENTOR',
  HOD = 'HOD',
  ADMIN = 'ADMIN'
}

export enum ComplaintStatus {
  PENDING = 'PENDING',
  IN_PROGRESS = 'IN_PROGRESS',
  RESOLVED = 'RESOLVED'
}

export enum EscalationLevel {
  MENTOR = 'MENTOR',
  HOD = 'HOD',
  ADMIN = 'ADMIN'
}

export enum ComplaintCategory {
  INFRASTRUCTURE = 'INFRASTRUCTURE',
  ACADEMICS = 'ACADEMICS',
  RAGGING = 'RAGGING',
  MENTOR_RELATED = 'MENTOR_RELATED',
  OTHERS = 'OTHERS'
}

export enum Priority {
  LOW = 'LOW',
  MEDIUM = 'MEDIUM',
  HIGH = 'HIGH'
}

export enum Department {
  MAINTENANCE = 'MAINTENANCE',
  ANTI_RAGGING = 'ANTI_RAGGING',
  ADMINISTRATION = 'ADMINISTRATION',
  CSE = 'CSE',
  ECE = 'ECE',
  EEE = 'EEE',
  MECH = 'MECH',
  CIVIL = 'CIVIL',
  AIDS = 'AIDS',
  CSBS = 'CSBS',
  IT = 'IT'
}

export enum StudentDept {
  CSE = 'CSE',
  ECE = 'ECE',
  EEE = 'EEE',
  MECH = 'MECH',
  CIVIL = 'CIVIL',
  AIDS = 'AIDS',
  CSBS = 'CSBS',
  IT = 'IT'
}

export interface StatusUpdate {
  status: ComplaintStatus;
  timestamp: string;
  updatedBy: string;
  remarks?: string;
}

export interface EscalationHistoryEntry {
  id: string;
  complaintId: string;
  previousLevel: EscalationLevel;
  newLevel: EscalationLevel;
  escalatedBy: string;
  reason: string;
  escalatedAt: string;
}

export interface Feedback {
  rating: number;
  comment: string;
}

export interface Complaint {
  id: string;
  studentId: string;
  studentName: string;
  studentDept?: StudentDept | string;
  title: string;
  description: string;
  category: ComplaintCategory;
  priority: Priority;
  status: ComplaintStatus;
  department: Department | string;
  escalationLevel: EscalationLevel;
  createdAt: string;
  updatedAt: string;
  escalatedToAdmin: boolean;
  escalatedToHOD: boolean;
  resolvedByRole?: Role | string;
  feedback?: Feedback;
  adminRemarks?: string;
  hodRemarks?: string;
  mentorRemarks?: string;
  imageUrl?: string;
  statusHistory: StatusUpdate[];
  aiAnalysisId?: number;
  aiSuggestedCategory?: ComplaintCategory;
  aiSuggestedPriority?: Priority;
  aiSummary?: string;
  sentiment?: 'POSITIVE' | 'NEUTRAL' | 'NEGATIVE';
  sentimentAnalyzedAt?: string;
}

export interface UserSession {
  id: string;
  name: string;
  role: Role;
  department?: Department;
  year?: number | null;
  firstLogin?: boolean;
}
