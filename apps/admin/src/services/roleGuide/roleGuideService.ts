import { request } from "@/services/api";
import type { RoleGuide } from "@/libs/types/roleGuide";

export const roleGuideService = {
  get() {
    return request<RoleGuide>("/staff/role-guide");
  },
};
