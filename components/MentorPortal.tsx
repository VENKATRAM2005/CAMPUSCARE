import React from 'react';
import {
  EscalateComplaintPayload,
  UpdateComplaintClassificationPayload,
  UpdateComplaintStatusPayload,
} from '../services/complaintApi';
import { Complaint, EscalationLevel, Role, UserSession } from '../types';
import StaffComplaintBoard from './StaffComplaintBoard';

interface MentorPortalProps {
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
  onEscalate: (complaintId: string, payload: EscalateComplaintPayload) => Promise<void>;
}

const MentorPortal: React.FC<MentorPortalProps> = ({
  session,
  complaints,
  isLoading,
  error,
  onRetry,
  onUpdateStatus,
  onUpdateClassification,
  onEscalate,
}) => {
  return (
    <StaffComplaintBoard
      title="Mentor Intelligence Console"
      subtitlePrefix="Office"
      session={session}
      viewerRole={Role.MENTOR}
      expectedLevel={EscalationLevel.MENTOR}
      complaints={complaints}
      isLoading={isLoading}
      error={error}
      onRetry={onRetry}
      onUpdateStatus={onUpdateStatus}
      onUpdateClassification={onUpdateClassification}
      onEscalate={onEscalate}
    />
  );
};

export default MentorPortal;
