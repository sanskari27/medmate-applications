export type {
  RiderDetail,
  RiderPage,
  RiderStatus,
  RiderWorkRates,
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
