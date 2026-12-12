import type { DoctorList, DoctorOne, DoctorPayload } from "@/libs/utils/doctorsUtils/model";
import { request } from "@/services/http";

export function listDoctors() {
  return request<DoctorList>("/pharmacy/doctors");
}

export function createDoctor(body: DoctorPayload | FormData) {
  return request<DoctorOne>("/pharmacy/doctors", { method: "POST", body });
}

export function updateDoctor(id: string, body: DoctorPayload | FormData) {
  return request<DoctorOne>(`/pharmacy/doctors/${id}`, { method: "PATCH", body });
}
