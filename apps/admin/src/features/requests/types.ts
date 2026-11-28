export type RequestStatus = "pending" | "completed" | "rejected" | "cancelled";

export type MedicineRequestSummary = {
  id: string;
  customerPhone: string;
  name: string;
  qty: number;
  prescription: "required" | "not_required" | "unsure";
  timing: "asap" | "scheduled";
  neededAt: string | null;
  status: RequestStatus;
  createdAt: string;
  reviewedAt: string | null;
};

export type MedicineRequestDetail = MedicineRequestSummary & {
  accountId: string;
  details: string | null;
  prescriptionUploadId: string | null;
  addressId: string | null;
  addressLine: string;
  phone: string;
  note: string | null;
  rejectionReason: string | null;
};

export type RequestDecision = { decision: "complete" } | { decision: "reject"; reason: string };
