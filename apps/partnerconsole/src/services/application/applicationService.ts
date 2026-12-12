import { pharmacyEndpoints, request } from "@/services/http";

export function readApplication<T>() {
  return request<T>(pharmacyEndpoints.application);
}

export function submitApplication<T>(body: FormData) {
  return request<T>(pharmacyEndpoints.application, { method: "POST", body });
}
