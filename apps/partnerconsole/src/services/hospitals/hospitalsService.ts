import type { BillPayload } from "@/services/billing";
import type { PostedBill } from "@/libs/utils/billingUtils/posted";
import type {
  HospitalDetail,
  HospitalDraft,
  HospitalList,
  HospitalRow,
} from "@/libs/utils/hospitalsUtils/model";
import { request, withQuery } from "@/services/http";

export function listHospitals(q: string) {
  return request<HospitalList>(withQuery("/pharmacy/hospitals", { q: q || undefined }));
}

export function readHospital(id: string) {
  return request<HospitalDetail>(`/pharmacy/hospitals/${id}`);
}

export function createHospital(body: HospitalDraft) {
  return request<{ hospital: HospitalRow }>("/pharmacy/hospitals", { method: "POST", body });
}

export function updateHospital(id: string, body: HospitalDraft) {
  return request<{ hospital: HospitalRow }>(`/pharmacy/hospitals/${id}`, {
    method: "PATCH",
    body,
  });
}

export function repayHospital(
  id: string,
  body: { amount: string; mode: "cash" | "upi" | "card"; note?: string },
) {
  return request<{ repayment: { code: string; outstanding: string } }>(
    `/pharmacy/hospitals/${id}/repayments`,
    {
      method: "POST",
      body,
      headers: { "Idempotency-Key": crypto.randomUUID() },
    },
  );
}

export function createHospitalBill(id: string, body: BillPayload) {
  return request<{ bill: PostedBill }>(`/pharmacy/hospitals/${id}/bills`, {
    method: "POST",
    body,
    headers: { "Idempotency-Key": crypto.randomUUID() },
  });
}
