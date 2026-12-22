import type { Account, VerificationStatus } from "@/libs/types";
import { pharmacyEndpoints, request } from "@/services/http";

export type Verification = {
  pharmacyId: string;
  status: VerificationStatus;
  rejection: Account["rejection"];
  pinSetupRequired: boolean;
};

export function readApplication<T>() {
  return request<T>(pharmacyEndpoints.application);
}

export function readVerification() {
  return request<Verification>(pharmacyEndpoints.verification);
}

export function submitApplication<T>(body: FormData) {
  return request<T>(pharmacyEndpoints.application, { method: "POST", body });
}
