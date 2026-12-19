import type { PostedBill } from "@/libs/utils/billingUtils/posted";
import { request } from "@/services/http";

export type Tender = "cash" | "udhaar" | "card" | "upi" | "cod";

export type BillDiscount = { type: "none" | "percent" | "flat"; value: string };

export type BillPayload = {
  patientName: string;
  patientPhone: string;
  prescribedBy: string;
  prescriptionNumber: string;
  tender: Tender;
  tenderReference?: string;
  paid?: string;
  discount: BillDiscount;
  lines: {
    productId: string;
    batchNo: string;
    qty: number;
    discount: BillDiscount;
  }[];
};

export function createBill(body: BillPayload) {
  return request<{ bill: PostedBill }>("/pharmacy/bills", {
    method: "POST",
    body,
    headers: { "Idempotency-Key": crypto.randomUUID() },
  });
}
