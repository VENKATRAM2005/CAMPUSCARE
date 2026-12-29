import React, { useCallback, useEffect, useState } from 'react';
import {
  ApiError,
  SESSION_STORAGE_KEY,
  clearAuthStorage,
  getAuthToken,
  isTokenExpired,
  registerAuthHandlers,
} from './services/apiClient';
import {
  CreateComplaintPayload,
  EscalateComplaintPayload,
  SubmitFeedbackPayload,
  UpdateComplaintClassificationPayload,
  UpdateComplaintStatusPayload,
  createComplaint,
  deleteComplaint,
  escalateComplaint,
  fetchComplaints,
  submitComplaintFeedback,
  updateComplaintClassification,
  updateComplaintStatus,
} from './services/complaintApi';
import { Complaint, Role, UserSession } from './types';
import AdminPortal from './components/AdminPortal';
import ChangePasswordPage from './components/ChangePasswordPage';
import HodPortal from './components/HodPortal';
import LandingPage from './components/LandingPage';
import Layout from './components/Layout';
import MentorPortal from './components/MentorPortal';
import StudentPortal from './components/StudentPortal';
import ComplaintDashboard from './components/ComplaintDashboard';
import { ComplaintStatistics, fetchComplaintStatistics } from './services/statisticsApi';

const App: React.FC = () => {
  const [session, setSession] = useState<UserSession | null>(null);
  const [authNotice, setAuthNotice] = useState<string>('');
  const [complaints, setComplaints] = useState<Complaint[]>([]);
  const [complaintsLoading, setComplaintsLoading] = useState<boolean>(false);
  const [complaintsError, setComplaintsError] = useState<string>('');
  const [statistics, setStatistics] = useState<ComplaintStatistics | null>(null);
  const [statisticsLoading, setStatisticsLoading] = useState(false);
  const [statisticsError, setStatisticsError] = useState('');

  const loadComplaints = useCallback(async () => {
    setComplaintsLoading(true);
    setComplaintsError('');
    setStatisticsLoading(true);
    setStatisticsError('');
    const [complaintResult, statisticsResult] = await Promise.allSettled([
      fetchComplaints(), fetchComplaintStatistics(),
    ]);
    if (complaintResult.status === 'fulfilled') {
      setComplaints(complaintResult.value);
    } else {
      const error = complaintResult.reason;
      setComplaintsError(error instanceof ApiError ? error.message : 'Failed to load complaints from the backend.');
      setComplaints([]);
    }
    if (statisticsResult.status === 'fulfilled') {
      setStatistics(statisticsResult.value);
    } else {
      const error = statisticsResult.reason;
      setStatistics(null);
      setStatisticsError(error instanceof ApiError ? error.message : 'Failed to load complaint statistics.');
    }
    setComplaintsLoading(false);
    setStatisticsLoading(false);
  }, []);

  useEffect(() => {
    const savedSession = localStorage.getItem(SESSION_STORAGE_KEY);
    const token = getAuthToken();

    if (savedSession && token && !isTokenExpired(token)) {
      try {
        setSession(JSON.parse(savedSession) as UserSession);
      } catch {
        clearAuthStorage();
      }
    } else if (savedSession || token) {
      clearAuthStorage();
    }
  }, []);

  useEffect(() => {
    registerAuthHandlers({
      onUnauthorized: (message) => {
        setSession(null);
        setComplaints([]);
        setComplaintsError('');
        setAuthNotice(message);
      },
      onPasswordChangeRequired: () => {
        setSession((prev) => {
          if (!prev) {
            return null;
          }
          const updated: UserSession = { ...prev, firstLogin: true };
          localStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify(updated));
          return updated;
        });
      },
    });
  }, []);

  useEffect(() => {
    if (session && !session.firstLogin) {
      void loadComplaints();
    } else {
      setComplaints([]);
      setComplaintsError('');
    }
  }, [session?.id, session?.firstLogin, loadComplaints]);

  const handleLogin = (user: UserSession) => {
    setAuthNotice('');
    setSession(user);
    localStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify(user));
  };

  const handlePasswordChanged = () => {
    setSession((prev) => {
      if (!prev) {
        return null;
      }
      const updated: UserSession = { ...prev, firstLogin: false };
      localStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify(updated));
      return updated;
    });
  };

  const handleLogout = () => {
    clearAuthStorage();
    setSession(null);
    setComplaints([]);
    setComplaintsError('');
    setAuthNotice('');
  };

  const handleAddComplaint = async (payload: CreateComplaintPayload) => {
    await createComplaint(payload);
    await loadComplaints();
  };

  const handleUpdateStatus = async (
    complaintId: string,
    payload: UpdateComplaintStatusPayload
  ) => {
    await updateComplaintStatus(complaintId, payload);
    await loadComplaints();
  };

  const handleUpdateClassification = async (
    complaintId: string,
    payload: UpdateComplaintClassificationPayload
  ) => {
    await updateComplaintClassification(complaintId, payload);
    await loadComplaints();
  };

  const handleSubmitFeedback = async (
    complaintId: string,
    payload: SubmitFeedbackPayload
  ) => {
    await submitComplaintFeedback(complaintId, payload);
    await loadComplaints();
  };

  const handleDeleteComplaint = async (complaintId: string) => {
    await deleteComplaint(complaintId);
    await loadComplaints();
  };

  const handleEscalateComplaint = async (
    complaintId: string,
    payload: EscalateComplaintPayload
  ) => {
    await escalateComplaint(complaintId, payload);
    await loadComplaints();
  };

  return (
    <Layout session={session} onLogout={handleLogout}>
      {!session ? (
        <LandingPage onLogin={handleLogin} notice={authNotice} />
      ) : session.firstLogin ? (
        <ChangePasswordPage
          loginId={session.id}
          userName={session.name}
          onPasswordChanged={handlePasswordChanged}
        />
      ) : (
        <>
          <ComplaintDashboard statistics={statistics} loading={statisticsLoading} error={statisticsError} onRetry={() => void loadComplaints()} />
          {session.role === Role.STUDENT && (
            <div className="space-y-8">
              <StudentPortal
                session={session}
                complaints={complaints}
                isLoading={complaintsLoading}
                error={complaintsError}
                onRetry={() => void loadComplaints()}
                onAddComplaint={handleAddComplaint}
                onSubmitFeedback={handleSubmitFeedback}
                onDeleteComplaint={handleDeleteComplaint}
              />
            </div>
          )}
          {session.role === Role.MENTOR && (
            <div className="space-y-8">
              <MentorPortal
                session={session}
                complaints={complaints}
                isLoading={complaintsLoading}
                error={complaintsError}
                onRetry={() => void loadComplaints()}
                onUpdateStatus={handleUpdateStatus}
                onUpdateClassification={handleUpdateClassification}
                onEscalate={handleEscalateComplaint}
              />
            </div>
          )}
          {session.role === Role.HOD && (
            <div className="space-y-8">
              <HodPortal
                session={session}
                complaints={complaints}
                isLoading={complaintsLoading}
                error={complaintsError}
                onRetry={() => void loadComplaints()}
                onUpdateStatus={handleUpdateStatus}
                onUpdateClassification={handleUpdateClassification}
                onEscalate={handleEscalateComplaint}
              />
            </div>
          )}
          {session.role === Role.ADMIN && (
            <div className="space-y-8">
              <AdminPortal
                session={session}
                complaints={complaints}
                isLoading={complaintsLoading}
                error={complaintsError}
                onRetry={() => void loadComplaints()}
                onUpdateStatus={handleUpdateStatus}
                onUpdateClassification={handleUpdateClassification}
              />
            </div>
          )}
        </>
      )}
    </Layout>
  );
};

export default App;
