import type { PostedBill } from "@/libs/utils/billingUtils/posted";
import { request } from "@/services/http";

export type BillPayload = {
  patientName: string;
  patientPhone: string;
  prescribedBy: string;
  prescriptionNumber: string;
  payMode: "cash" | "credit";
  discount: { type: "none" | "percent" | "flat"; value: number };
  lines: {
    productId: string;
    batchNo: string;
    qty: number;
    discount: { type: "none" | "percent" | "flat"; value: number };
  }[];
};

export function createBill(body: BillPayload) {
  return request<{ bill: PostedBill }>("/pharmacy/bills", { method: "POST", body });
}
