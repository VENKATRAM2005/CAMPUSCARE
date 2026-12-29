import React from 'react';
import {
  EscalateComplaintPayload,
  UpdateComplaintClassificationPayload,
  UpdateComplaintStatusPayload,
} from '../services/complaintApi';
import { Complaint, EscalationLevel, Role, UserSession } from '../types';
import StaffComplaintBoard from './StaffComplaintBoard';

interface HodPortalProps {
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

const HodPortal: React.FC<HodPortalProps> = ({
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
      title="HOD Governance Console"
      subtitlePrefix="HOD Office"
      session={session}
      viewerRole={Role.HOD}
      expectedLevel={EscalationLevel.HOD}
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

export default HodPortal;
