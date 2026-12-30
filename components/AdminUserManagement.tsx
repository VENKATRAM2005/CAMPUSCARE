import React, { useState } from 'react';
import {
  AlertTriangle,
  Check,
  CheckCircle2,
  Copy,
  Eye,
  EyeOff,
  KeyRound,
  RefreshCw,
  Search,
  ShieldCheck,
  UserPlus,
  Users,
} from 'lucide-react';
import { STUDENT_DEPTS } from '../constants';
import { ApiError } from '../services/apiClient';
import {
  UserLookupResponse,
  lookupUserByLoginId,
  registerUser,
} from '../services/authApi';
import { Department, Role, UserSession } from '../types';

interface AdminUserManagementProps {
  session: UserSession;
}

type CreatableRole = Role.STUDENT | Role.MENTOR | Role.HOD;

type FieldErrors = Partial<
  Record<'role' | 'department' | 'year' | 'name' | 'email' | 'loginId' | 'password', string>
>;

interface CreatedUserSummary {
  loginId: string;
  name: string;
  email: string;
  role: CreatableRole;
  department: string;
  year?: number;
  message: string;
}

const PASSWORD_POLICY_REGEX = /^(?=.*[A-Za-z])(?=.*\d)(?=.*[^A-Za-z0-9]).{8,100}$/;
const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

const ACADEMIC_DEPARTMENTS: string[] = STUDENT_DEPTS;
const OPERATIONAL_DEPARTMENTS: string[] = [
  Department.MAINTENANCE,
  Department.ANTI_RAGGING,
  Department.ADMINISTRATION,
];

const CREATABLE_ROLES: Array<{
  value: CreatableRole;
  label: string;
  description: string;
}> = [
  {
    value: Role.STUDENT,
    label: 'Student',
    description: 'Files and tracks grievances routed by department.',
  },
  {
    value: Role.MENTOR,
    label: 'Mentor',
    description: 'Handles academic, maintenance, anti-ragging, or admin complaints.',
  },
  {
    value: Role.HOD,
    label: 'HOD',
    description: 'Manages academic and mentor-related escalations.',
  },
];

const YEAR_OPTIONS = [1, 2, 3, 4];

const randomIndex = (max: number): number => {
  const limit = Math.floor(0xffffffff / max) * max;
  const buffer = new Uint32Array(1);
  let value: number;
  do {
    window.crypto.getRandomValues(buffer);
    value = buffer[0];
  } while (value >= limit);
  return value % max;
};

const generateSecureTempPassword = (length = 16): string => {
  const upper = 'ABCDEFGHJKLMNPQRSTUVWXYZ';
  const lower = 'abcdefghijkmnopqrstuvwxyz';
  const digits = '23456789';
  const symbols = '!@#$%^&*-_=+?';
  const allChars = upper + lower + digits + symbols;

  const chars: string[] = [
    upper[randomIndex(upper.length)],
    lower[randomIndex(lower.length)],
    digits[randomIndex(digits.length)],
    symbols[randomIndex(symbols.length)],
  ];

  while (chars.length < length) {
    chars.push(allChars[randomIndex(allChars.length)]);
  }

  for (let i = chars.length - 1; i > 0; i--) {
    const j = randomIndex(i + 1);
    const temp = chars[i];
    chars[i] = chars[j];
    chars[j] = temp;
  }

  return chars.join('');
};

const formatDepartmentLabel = (dept: string): string => dept.replace(/_/g, ' ');

const AdminUserManagement: React.FC<AdminUserManagementProps> = ({ session }) => {
  const [role, setRole] = useState<CreatableRole>(Role.STUDENT);
  const [department, setDepartment] = useState<string>(STUDENT_DEPTS[0]);
  const [year, setYear] = useState<string>('1');
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [loginId, setLoginId] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [copied, setCopied] = useState(false);
  const [copyFeedbackError, setCopyFeedbackError] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [formError, setFormError] = useState('');
  const [fieldErrors, setFieldErrors] = useState<FieldErrors>({});
  const [createdSummary, setCreatedSummary] = useState<CreatedUserSummary | null>(null);

  const [lookupId, setLookupId] = useState('');
  const [isLookingUp, setIsLookingUp] = useState(false);
  const [lookupResult, setLookupResult] = useState<{
    loginId: string;
    user: UserLookupResponse;
  } | null>(null);
  const [lookupError, setLookupError] = useState('');
  const [lookupNotFound, setLookupNotFound] = useState(false);

  if (session.role !== Role.ADMIN) {
    return null;
  }

  const handleRoleChange = (nextRole: CreatableRole) => {
    setRole(nextRole);
    setFormError('');
    setFieldErrors({});
    setCreatedSummary(null);

    const allowedForNext =
      nextRole === Role.MENTOR
        ? [...ACADEMIC_DEPARTMENTS, ...OPERATIONAL_DEPARTMENTS]
        : ACADEMIC_DEPARTMENTS;

    if (!allowedForNext.includes(department)) {
      setDepartment('');
    }
    if (nextRole === Role.STUDENT && !year) {
      setYear('1');
    }
  };

  const handleGeneratePassword = () => {
    const generated = generateSecureTempPassword(16);
    setPassword(generated);
    setShowPassword(true);
    setCopied(false);
    setCopyFeedbackError('');
    setFieldErrors((prev) => ({ ...prev, password: undefined }));
  };

  const handleCopyPassword = async () => {
    if (!password) {
      return;
    }
    setCopyFeedbackError('');
    try {
      await navigator.clipboard.writeText(password);
      setCopied(true);
      window.setTimeout(() => setCopied(false), 2500);
    } catch {
      setCopyFeedbackError('Clipboard access was blocked. Copy the temporary password manually.');
    }
  };

  const validateForm = (): FieldErrors => {
    const errors: FieldErrors = {};
    const trimmedName = name.trim();
    const trimmedEmail = email.trim();
    const trimmedLoginId = loginId.trim();
    const trimmedDept = department.trim();

    if (!trimmedDept) {
      errors.department = 'Department is required.';
    }

    if (role === Role.STUDENT) {
      const numericYear = Number(year);
      if (!year || !Number.isInteger(numericYear) || numericYear < 1 || numericYear > 4) {
        errors.year = 'Select a valid student year (1 to 4).';
      }
    }

    if (!trimmedName) {
      errors.name = 'Full name is required.';
    }

    if (!trimmedEmail) {
      errors.email = 'Email is required.';
    } else if (!EMAIL_REGEX.test(trimmedEmail)) {
      errors.email = 'Enter a valid email address.';
    }

    if (!trimmedLoginId) {
      errors.loginId = 'Login ID is required.';
    }

    if (!password) {
      errors.password = 'Temporary password is required.';
    } else if (!PASSWORD_POLICY_REGEX.test(password)) {
      errors.password =
        'Password must be 8–100 characters and include a letter, a digit, and a symbol.';
    }

    return errors;
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (isSubmitting) {
      return;
    }

    setFormError('');
    setCreatedSummary(null);
    setCopyFeedbackError('');

    const clientErrors = validateForm();
    setFieldErrors(clientErrors);
    if (Object.keys(clientErrors).length > 0) {
      return;
    }

    const trimmedLoginId = loginId.trim();
    const trimmedName = name.trim();
    const trimmedEmail = email.trim();
    const trimmedDepartment = department.trim();
    const numericYear = role === Role.STUDENT ? Number(year) : undefined;

    setIsSubmitting(true);
    try {
      const response = await registerUser({
        loginId: trimmedLoginId,
        name: trimmedName,
        email: trimmedEmail,
        password,
        role,
        department: trimmedDepartment,
        ...(numericYear !== undefined ? { year: numericYear } : {}),
      });

      setCreatedSummary({
        loginId: trimmedLoginId,
        name: trimmedName,
        email: trimmedEmail,
        role,
        department: trimmedDepartment,
        year: numericYear,
        message: response.message,
      });

      setLoginId('');
      setName('');
      setEmail('');
      setPassword('');
      setShowPassword(false);
      setCopied(false);
      setFieldErrors({});
    } catch (err) {
      if (err instanceof ApiError) {
        if (err.status === 409) {
          const lowerMessage = err.message.toLowerCase();
          const conflictErrors: FieldErrors = {};
          if (lowerMessage.includes('loginid') || lowerMessage.includes('login id')) {
            conflictErrors.loginId = err.message;
          } else if (lowerMessage.includes('email')) {
            conflictErrors.email = err.message;
          }
          setFieldErrors(conflictErrors);
          setFormError(`Duplicate account: ${err.message}`);
        } else if (err.status === 400 && err.validationErrors) {
          const mappedErrors: FieldErrors = {};
          Object.entries(err.validationErrors).forEach(([key, value]) => {
            if (
              key === 'role' ||
              key === 'department' ||
              key === 'year' ||
              key === 'name' ||
              key === 'email' ||
              key === 'loginId' ||
              key === 'password'
            ) {
              mappedErrors[key] = value;
            }
          });
          setFieldErrors(mappedErrors);
          setFormError(err.message);
        } else if (err.status === 401) {
          setPassword('');
          setFormError(err.message);
        } else {
          setFormError(err.message);
        }
      } else {
        setFormError('Unable to create account right now. Please try again.');
      }
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleLookupSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (isLookingUp) {
      return;
    }

    const trimmedLookupId = lookupId.trim();
    setLookupError('');
    setLookupResult(null);
    setLookupNotFound(false);

    if (!trimmedLookupId) {
      setLookupError('Enter a Login ID to look up.');
      return;
    }

    setIsLookingUp(true);
    try {
      const user = await lookupUserByLoginId(trimmedLookupId);
      setLookupResult({ loginId: trimmedLookupId, user });
    } catch (err) {
      if (err instanceof ApiError) {
        if (err.status === 404) {
          setLookupNotFound(true);
          setLookupError(`No account found for Login ID "${trimmedLookupId}".`);
        } else {
          setLookupError(err.message);
        }
      } else {
        setLookupError('Unable to look up account right now. Please try again.');
      }
    } finally {
      setIsLookingUp(false);
    }
  };

  const passwordMeetsPolicy = PASSWORD_POLICY_REGEX.test(password);

  return (
    <div className="space-y-6">
      <div className="grid gap-6 lg:grid-cols-3">
        <div className="lg:col-span-2 bg-white p-6 sm:p-8 rounded-[2rem] border border-slate-100 shadow-sm space-y-6">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 border-b border-slate-100 pb-5">
            <div className="flex items-center gap-3">
              <div className="bg-violet-50 p-3 rounded-2xl">
                <UserPlus className="h-5 w-5 text-violet-700" />
              </div>
              <div>
                <h3 className="text-xl font-black text-slate-900 tracking-tight uppercase">
                  Create Institutional Account
                </h3>
                <p className="text-xs font-medium text-slate-500 mt-0.5">
                  Provision Student, Mentor, or HOD access with mandatory first-login password change.
                </p>
              </div>
            </div>
            <span className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full bg-violet-50 text-violet-800 text-[10px] font-black uppercase tracking-widest self-start sm:self-center">
              <ShieldCheck className="h-3.5 w-3.5" />
              Admin Only
            </span>
          </div>

          <div className="p-4 bg-amber-50 border border-amber-100 rounded-2xl flex items-start gap-3 text-amber-900 text-xs font-medium">
            <KeyRound className="h-4 w-4 text-amber-600 shrink-0 mt-0.5" />
            <span>
              All newly created accounts require a password change on first login. Copy the temporary
              password before submitting — it is cleared immediately after creation and is never stored
              in the browser.
            </span>
          </div>

          {createdSummary && (
            <div
              role="status"
              className="p-5 bg-emerald-50 border border-emerald-200 rounded-2xl text-emerald-900 space-y-2"
            >
              <div className="flex items-center gap-2 font-black text-sm uppercase tracking-tight">
                <CheckCircle2 className="h-5 w-5 text-emerald-600 shrink-0" />
                <span>Account Created — {createdSummary.message}</span>
              </div>
              <div className="grid sm:grid-cols-2 gap-x-6 gap-y-1 text-xs font-medium pt-1">
                <div>
                  <span className="text-emerald-700 font-bold">Login ID:</span>{' '}
                  {createdSummary.loginId}
                </div>
                <div>
                  <span className="text-emerald-700 font-bold">Role:</span> {createdSummary.role}
                </div>
                <div>
                  <span className="text-emerald-700 font-bold">Name:</span> {createdSummary.name}
                </div>
                <div>
                  <span className="text-emerald-700 font-bold">Department:</span>{' '}
                  {formatDepartmentLabel(createdSummary.department)}
                </div>
                <div className="truncate">
                  <span className="text-emerald-700 font-bold">Email:</span> {createdSummary.email}
                </div>
                {createdSummary.year !== undefined && (
                  <div>
                    <span className="text-emerald-700 font-bold">Year:</span> {createdSummary.year}
                  </div>
                )}
              </div>
              <p className="text-[11px] text-emerald-800 font-semibold pt-1">
                First-login password change is enforced when this user signs in with the temporary password.
              </p>
            </div>
          )}

          {formError && (
            <div
              role="alert"
              className="p-4 bg-red-50 border border-red-200 rounded-2xl text-red-700 text-xs font-bold flex items-start gap-2.5"
            >
              <AlertTriangle className="h-4 w-4 text-red-600 shrink-0 mt-0.5" />
              <span>{formError}</span>
            </div>
          )}

          <form onSubmit={handleSubmit} noValidate className="space-y-5">
            <div className="space-y-2">
              <span className="block text-[10px] font-black text-slate-500 uppercase tracking-widest ml-1">
                Account Role
              </span>
              <div className="grid sm:grid-cols-3 gap-3">
                {CREATABLE_ROLES.map((option) => {
                  const isSelected = role === option.value;
                  return (
                    <button
                      key={option.value}
                      type="button"
                      disabled={isSubmitting}
                      onClick={() => handleRoleChange(option.value)}
                      className={`text-left p-3.5 rounded-2xl border transition-all disabled:opacity-60 ${
                        isSelected
                          ? 'bg-violet-50 border-violet-500 ring-2 ring-violet-500/20'
                          : 'bg-slate-50 border-slate-200 hover:border-slate-300'
                      }`}
                    >
                      <div className="text-xs font-black uppercase tracking-wider text-slate-900">
                        {option.label}
                      </div>
                      <div className="text-[11px] text-slate-500 font-medium mt-1">
                        {option.description}
                      </div>
                    </button>
                  );
                })}
              </div>
              {fieldErrors.role && (
                <p className="text-xs font-bold text-red-600 ml-1">{fieldErrors.role}</p>
              )}
            </div>

            <div className={`grid gap-4 ${role === Role.STUDENT ? 'sm:grid-cols-2' : 'sm:grid-cols-1'}`}>
              <div className="space-y-1.5">
                <label
                  htmlFor="mgmt-department"
                  className="block text-[10px] font-black text-slate-500 uppercase tracking-widest ml-1"
                >
                  Department
                </label>
                <select
                  id="mgmt-department"
                  value={department}
                  onChange={(e) => {
                    setDepartment(e.target.value);
                    setFieldErrors((prev) => ({ ...prev, department: undefined }));
                  }}
                  disabled={isSubmitting}
                  className={`w-full px-4 py-3 bg-slate-50 border rounded-xl text-sm font-bold outline-none focus:ring-2 focus:ring-blue-600 disabled:opacity-60 ${
                    fieldErrors.department ? 'border-red-400' : 'border-slate-200'
                  }`}
                >
                  <option value="">Select department</option>
                  {role === Role.MENTOR ? (
                    <>
                      <optgroup label="Academic Departments">
                        {ACADEMIC_DEPARTMENTS.map((dept) => (
                          <option key={dept} value={dept}>
                            {formatDepartmentLabel(dept)}
                          </option>
                        ))}
                      </optgroup>
                      <optgroup label="Operational Units">
                        {OPERATIONAL_DEPARTMENTS.map((dept) => (
                          <option key={dept} value={dept}>
                            {formatDepartmentLabel(dept)}
                          </option>
                        ))}
                      </optgroup>
                    </>
                  ) : (
                    ACADEMIC_DEPARTMENTS.map((dept) => (
                      <option key={dept} value={dept}>
                        {formatDepartmentLabel(dept)}
                      </option>
                    ))
                  )}
                </select>
                {fieldErrors.department && (
                  <p className="text-xs font-bold text-red-600 ml-1">{fieldErrors.department}</p>
                )}
              </div>

              {role === Role.STUDENT && (
                <div className="space-y-1.5">
                  <label
                    htmlFor="mgmt-year"
                    className="block text-[10px] font-black text-slate-500 uppercase tracking-widest ml-1"
                  >
                    Student Year
                  </label>
                  <select
                    id="mgmt-year"
                    value={year}
                    onChange={(e) => {
                      setYear(e.target.value);
                      setFieldErrors((prev) => ({ ...prev, year: undefined }));
                    }}
                    disabled={isSubmitting}
                    className={`w-full px-4 py-3 bg-slate-50 border rounded-xl text-sm font-bold outline-none focus:ring-2 focus:ring-blue-600 disabled:opacity-60 ${
                      fieldErrors.year ? 'border-red-400' : 'border-slate-200'
                    }`}
                  >
                    <option value="">Select year</option>
                    {YEAR_OPTIONS.map((y) => (
                      <option key={y} value={String(y)}>
                        Year {y}
                      </option>
                    ))}
                  </select>
                  {fieldErrors.year && (
                    <p className="text-xs font-bold text-red-600 ml-1">{fieldErrors.year}</p>
                  )}
                </div>
              )}
            </div>

            <div className="grid gap-4 sm:grid-cols-2">
              <div className="space-y-1.5">
                <label
                  htmlFor="mgmt-name"
                  className="block text-[10px] font-black text-slate-500 uppercase tracking-widest ml-1"
                >
                  Full Name
                </label>
                <input
                  id="mgmt-name"
                  type="text"
                  value={name}
                  onChange={(e) => {
                    setName(e.target.value);
                    setFieldErrors((prev) => ({ ...prev, name: undefined }));
                  }}
                  disabled={isSubmitting}
                  autoComplete="off"
                  placeholder="e.g., Priya Nair"
                  className={`w-full px-4 py-3 bg-slate-50 border rounded-xl text-sm font-bold outline-none focus:ring-2 focus:ring-blue-600 disabled:opacity-60 ${
                    fieldErrors.name ? 'border-red-400' : 'border-slate-200'
                  }`}
                />
                {fieldErrors.name && (
                  <p className="text-xs font-bold text-red-600 ml-1">{fieldErrors.name}</p>
                )}
              </div>

              <div className="space-y-1.5">
                <label
                  htmlFor="mgmt-login-id"
                  className="block text-[10px] font-black text-slate-500 uppercase tracking-widest ml-1"
                >
                  Login ID
                </label>
                <input
                  id="mgmt-login-id"
                  type="text"
                  value={loginId}
                  onChange={(e) => {
                    setLoginId(e.target.value);
                    setFieldErrors((prev) => ({ ...prev, loginId: undefined }));
                  }}
                  disabled={isSubmitting}
                  autoComplete="off"
                  placeholder="e.g., CSE2026-041"
                  className={`w-full px-4 py-3 bg-slate-50 border rounded-xl text-sm font-bold outline-none focus:ring-2 focus:ring-blue-600 disabled:opacity-60 ${
                    fieldErrors.loginId ? 'border-red-400' : 'border-slate-200'
                  }`}
                />
                {fieldErrors.loginId && (
                  <p className="text-xs font-bold text-red-600 ml-1">{fieldErrors.loginId}</p>
                )}
              </div>
            </div>

            <div className="space-y-1.5">
              <label
                htmlFor="mgmt-email"
                className="block text-[10px] font-black text-slate-500 uppercase tracking-widest ml-1"
              >
                Institutional Email
              </label>
              <input
                id="mgmt-email"
                type="email"
                value={email}
                onChange={(e) => {
                  setEmail(e.target.value);
                  setFieldErrors((prev) => ({ ...prev, email: undefined }));
                }}
                disabled={isSubmitting}
                autoComplete="off"
                placeholder="e.g., priya.nair@college.edu"
                className={`w-full px-4 py-3 bg-slate-50 border rounded-xl text-sm font-bold outline-none focus:ring-2 focus:ring-blue-600 disabled:opacity-60 ${
                  fieldErrors.email ? 'border-red-400' : 'border-slate-200'
                }`}
              />
              {fieldErrors.email && (
                <p className="text-xs font-bold text-red-600 ml-1">{fieldErrors.email}</p>
              )}
            </div>

            <div className="space-y-1.5">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <label
                  htmlFor="mgmt-password"
                  className="block text-[10px] font-black text-slate-500 uppercase tracking-widest ml-1"
                >
                  Temporary Password
                </label>
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    onClick={handleGeneratePassword}
                    disabled={isSubmitting}
                    className="inline-flex items-center gap-1.5 px-3 py-1 rounded-lg bg-violet-50 text-violet-700 hover:bg-violet-100 text-[10px] font-black uppercase tracking-wider disabled:opacity-50"
                  >
                    <RefreshCw className="h-3 w-3" />
                    Generate Secure
                  </button>
                  <button
                    type="button"
                    onClick={() => void handleCopyPassword()}
                    disabled={!password || isSubmitting}
                    className="inline-flex items-center gap-1.5 px-3 py-1 rounded-lg bg-slate-100 text-slate-700 hover:bg-slate-200 text-[10px] font-black uppercase tracking-wider disabled:opacity-40"
                  >
                    {copied ? (
                      <>
                        <Check className="h-3 w-3 text-emerald-600" />
                        Copied
                      </>
                    ) : (
                      <>
                        <Copy className="h-3 w-3" />
                        Copy
                      </>
                    )}
                  </button>
                </div>
              </div>
              <div className="relative">
                <input
                  id="mgmt-password"
                  type={showPassword ? 'text' : 'password'}
                  value={password}
                  onChange={(e) => {
                    setPassword(e.target.value);
                    setCopied(false);
                    setCopyFeedbackError('');
                    setFieldErrors((prev) => ({ ...prev, password: undefined }));
                  }}
                  disabled={isSubmitting}
                  autoComplete="new-password"
                  placeholder="Min. 8 chars with letter, digit & symbol"
                  className={`w-full pl-4 pr-12 py-3 bg-slate-50 border rounded-xl text-sm font-bold outline-none focus:ring-2 focus:ring-blue-600 disabled:opacity-60 ${
                    fieldErrors.password ? 'border-red-400' : 'border-slate-200'
                  }`}
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((prev) => !prev)}
                  aria-label={showPassword ? 'Hide temporary password' : 'Show temporary password'}
                  className="absolute right-3 top-2.5 p-1 text-slate-400 hover:text-slate-700 transition-colors"
                >
                  {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                </button>
              </div>
              <p
                className={`text-[11px] font-medium ml-1 ${
                  password
                    ? passwordMeetsPolicy
                      ? 'text-emerald-700'
                      : 'text-amber-700'
                    : 'text-slate-500'
                }`}
              >
                Must be 8–100 characters with at least one letter, one digit, and one symbol.
              </p>
              {copyFeedbackError && (
                <p className="text-xs font-bold text-amber-700 ml-1">{copyFeedbackError}</p>
              )}
              {fieldErrors.password && (
                <p className="text-xs font-bold text-red-600 ml-1">{fieldErrors.password}</p>
              )}
            </div>

            <div className="pt-2">
              <button
                type="submit"
                disabled={isSubmitting}
                className="w-full sm:w-auto px-8 py-3.5 bg-slate-900 text-white rounded-xl font-black uppercase tracking-[0.15em] text-xs hover:bg-slate-800 transition-colors shadow-sm disabled:opacity-60 disabled:cursor-not-allowed inline-flex items-center justify-center gap-2"
              >
                <UserPlus className="h-4 w-4" />
                {isSubmitting ? 'Creating Account...' : `Create ${role} Account`}
              </button>
            </div>
          </form>
        </div>

        <div className="bg-white p-6 rounded-[2rem] border border-slate-100 shadow-sm space-y-5 self-start">
          <div className="flex items-center gap-3 border-b border-slate-100 pb-4">
            <div className="bg-slate-100 p-2.5 rounded-2xl">
              <Users className="h-5 w-5 text-slate-700" />
            </div>
            <div>
              <h3 className="text-base font-black text-slate-900 tracking-tight uppercase">
                Account Lookup
              </h3>
              <p className="text-xs font-medium text-slate-500">
                Verify an existing Login ID.
              </p>
            </div>
          </div>

          <form onSubmit={handleLookupSubmit} noValidate className="space-y-3">
            <label
              htmlFor="mgmt-lookup-id"
              className="block text-[10px] font-black text-slate-500 uppercase tracking-widest ml-1"
            >
              Login ID
            </label>
            <div className="relative">
              <Search className="absolute left-3.5 top-3.5 h-4 w-4 text-slate-400" />
              <input
                id="mgmt-lookup-id"
                type="text"
                value={lookupId}
                onChange={(e) => {
                  setLookupId(e.target.value);
                  setLookupError('');
                  setLookupNotFound(false);
                }}
                disabled={isLookingUp}
                autoComplete="off"
                placeholder="Enter Login ID..."
                className="w-full pl-10 pr-4 py-3 bg-slate-50 border border-slate-200 rounded-xl text-sm font-bold outline-none focus:ring-2 focus:ring-blue-600 disabled:opacity-60"
              />
            </div>
            <button
              type="submit"
              disabled={isLookingUp}
              className="w-full py-3 bg-white border border-slate-300 text-slate-800 rounded-xl text-xs font-black uppercase tracking-widest hover:bg-slate-50 transition-colors disabled:opacity-60"
            >
              {isLookingUp ? 'Looking up...' : 'Look Up Account'}
            </button>
          </form>

          {lookupError && (
            <div
              role="alert"
              className={`p-3.5 rounded-xl border text-xs font-bold flex items-start gap-2 ${
                lookupNotFound
                  ? 'bg-amber-50 border-amber-200 text-amber-800'
                  : 'bg-red-50 border-red-200 text-red-700'
              }`}
            >
              <AlertTriangle className="h-4 w-4 shrink-0 mt-0.5" />
              <span>{lookupError}</span>
            </div>
          )}

          {lookupResult && (
            <div className="p-4 bg-slate-50 border border-slate-200 rounded-2xl space-y-2 text-xs">
              <div className="flex items-center justify-between gap-2 pb-2 border-b border-slate-200">
                <span className="font-black text-slate-900 text-sm truncate">
                  {lookupResult.user.name}
                </span>
                <span className="px-2.5 py-1 rounded-full bg-violet-100 text-violet-800 text-[10px] font-black uppercase tracking-wider shrink-0">
                  {lookupResult.user.role}
                </span>
              </div>
              <div className="flex justify-between gap-2">
                <span className="text-slate-500 font-bold">Login ID</span>
                <span className="font-bold text-slate-800">{lookupResult.loginId}</span>
              </div>
              <div className="flex justify-between gap-2">
                <span className="text-slate-500 font-bold">Department</span>
                <span className="font-bold text-slate-800">
                  {lookupResult.user.department
                    ? formatDepartmentLabel(lookupResult.user.department)
                    : 'Not assigned'}
                </span>
              </div>
              {lookupResult.user.year !== null && (
                <div className="flex justify-between gap-2">
                  <span className="text-slate-500 font-bold">Year</span>
                  <span className="font-bold text-slate-800">{lookupResult.user.year}</span>
                </div>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
};

export default AdminUserManagement;
