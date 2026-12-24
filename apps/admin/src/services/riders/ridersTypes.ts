export type {
  RiderDetail,
  RiderFilter,
  RiderPage,
  RiderStatus,
  RiderWorkRates,
  StaffWorkRates,
} from "@/libs/utils/riders/model";

export type ReviewBody = {
  decision: "approve" | "reject";
  comment?: string;
};

export type RiderReview = {
  accountId: string;
  verificationStatus: string;
  reviewComment: string | null;
  online: boolean;
};

export type RiderNumber =
  | "accountNumber"
  | "upiId"
  | "newAccountNumber"
  | "newUpiId"
  | "aadhaarNumber"
  | "panNumber"
  | "drivingLicenceNumber"
  | "registrationCertificateNumber";
