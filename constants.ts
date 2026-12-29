
import { ComplaintCategory, Department, StudentDept } from './types';

export const HIGH_PRIORITY_KEYWORDS = [
  'urgent', 'immediately', 'danger', 'life threatening', 'unsafe', 'fire',
  'electrical', 'short circuit', 'injury', 'bleeding', 'harassment',
  'ragging', 'violence', 'abuse', 'threat', 'collapsed', 'no water',
  'water leakage', 'broken', 'damaged', 'gas leak', 'emergency',
  'security issue', 'accident', 'critical', 'severe', 'mental trauma',
  'suicidal', 'panic', 'explosion', 'assault', 'bullying'
];

export const CATEGORY_ROUTING: Record<ComplaintCategory, (studentDept: StudentDept) => Department> = {
  [ComplaintCategory.INFRASTRUCTURE]: () => Department.MAINTENANCE,
  [ComplaintCategory.ACADEMICS]: (studentDept) => studentDept as unknown as Department,
  [ComplaintCategory.RAGGING]: () => Department.ANTI_RAGGING,
  [ComplaintCategory.MENTOR_RELATED]: (studentDept) => studentDept as unknown as Department,
  [ComplaintCategory.OTHERS]: () => Department.ADMINISTRATION,
};

export const STUDENT_DEPTS = Object.values(StudentDept);
export const COMPLAINT_CATEGORIES = Object.values(ComplaintCategory);

export const STATUS_COLORS = {
  PENDING: 'bg-yellow-100 text-yellow-800',
  IN_PROGRESS: 'bg-blue-100 text-blue-800',
  RESOLVED: 'bg-green-100 text-green-800',
  ESCALATED: 'bg-red-100 text-red-800'
};

export const PRIORITY_COLORS = {
  LOW: 'bg-slate-100 text-slate-800',
  MEDIUM: 'bg-orange-100 text-orange-800',
  HIGH: 'bg-red-600 text-white animate-pulse'
};

export const PRIORITY_LEVELS = {
  LOW: 1,
  MEDIUM: 2,
  HIGH: 3
};
