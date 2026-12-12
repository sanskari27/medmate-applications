import type { StaffDraft, StaffMember } from "@/libs/utils/usersUtils/catalog";
import { request } from "@/services/http";

export function listStaff() {
  return request<StaffMember[]>("/pharmacy/staff");
}

export function createStaff(body: StaffDraft) {
  return request<StaffMember>("/pharmacy/staff", { method: "POST", body });
}

export function updateStaff(id: string, body: Partial<StaffDraft> & { disabled?: boolean }) {
  return request<StaffMember>(`/pharmacy/staff/${id}`, { method: "PATCH", body });
}
