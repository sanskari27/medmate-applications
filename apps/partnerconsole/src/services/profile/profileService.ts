import type { ProfileSaveResult } from "@/libs/utils/profileUtils/model";
import { pharmacyEndpoints, request } from "@/services/http";

export function updateProfile(body: FormData) {
  return request<ProfileSaveResult>(pharmacyEndpoints.profile, { method: "POST", body });
}
