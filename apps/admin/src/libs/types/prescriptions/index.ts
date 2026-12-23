export type PrescriptionStatus = "pending" | "approved" | "rejected";

export type PrescriptionPageFile = {
  index: number;
  fileName: string;
  contentType: string;
};

export type PrescriptionSummary = {
  id: string;
  customerPhone: string;
  fileName: string;
  contentType: string;
  status: PrescriptionStatus;
  createdAt: string;
  reviewedAt: string | null;
  pages?: PrescriptionPageFile[];
};

export type PrescriptionLine = {
  productId: string;
  name: string;
  qty: number;
};

export type PrescriptionDetail = PrescriptionSummary & {
  accountId: string;
  rejectionReason: string | null;
  lines: PrescriptionLine[];
};

export type StockedMedicine = {
  productId: string;
  name: string;
};

export type DecisionBody =
  | { decision: "reject"; reason: string }
  | {
      decision: "approve";
      expiresOn: string;
      prescribedBy: string;
      lines: { productId: string; qty: number }[];
    };
