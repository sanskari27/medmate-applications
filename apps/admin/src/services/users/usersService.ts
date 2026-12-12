import { request } from "@/services/api";
import type { PlatformStaff } from "@/libs/utils/users/model";
import type { CreateStaffBody, UpdateStaffBody } from "./usersTypes";

export const usersService = {
  list() {
    return request<PlatformStaff[]>("/staff");
  },
  create(body: CreateStaffBody) {
    return request<PlatformStaff>("/staff", { method: "POST", body });
  },
  update(id: string, body: UpdateStaffBody) {
    return request<PlatformStaff>(`/staff/${id}`, { method: "PATCH", body });
  },
};
