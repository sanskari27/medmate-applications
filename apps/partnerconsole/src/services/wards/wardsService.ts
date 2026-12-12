import type {
  AdmissionList,
  AdmissionOne,
  PayMode,
  WardList,
  WardOne,
  WardPayload,
} from "@/libs/utils/wardsUtils/model";
import { request } from "@/services/http";

export type AdmitBody = {
  name: string;
  uhid: string;
  phone: string | null;
  age: number | null;
  gender: "Male" | "Female" | "Other";
  wardId: string;
  bed: string;
  doctor: string | null;
  diagnosis: string | null;
  payerType: "self" | "insurance";
  insurer: string | null;
  policyNo: string | null;
};

export function listWards() {
  return request<WardList>("/pharmacy/wards");
}

export function createWard(body: WardPayload) {
  return request<WardOne>("/pharmacy/wards", { method: "POST", body });
}

export function updateWard(id: string, body: Partial<WardPayload>) {
  return request<WardOne>(`/pharmacy/wards/${id}`, { method: "PATCH", body });
}

export function listAdmissions() {
  return request<AdmissionList>("/pharmacy/admissions");
}

export function admitPatient(body: AdmitBody) {
  return request<AdmissionOne>("/pharmacy/admissions", { method: "POST", body });
}

export function transferPatient(id: string, wardId: string, bed: string) {
  return request<AdmissionOne>(`/pharmacy/admissions/${id}/transfer`, {
    method: "POST",
    body: { wardId, bed },
  });
}

export function dischargePatient(id: string, payMode: PayMode | null) {
  return request<AdmissionOne>(`/pharmacy/admissions/${id}/discharge`, {
    method: "POST",
    body: payMode ? { payMode } : {},
  });
}
