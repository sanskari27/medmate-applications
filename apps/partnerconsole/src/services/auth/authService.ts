import { request } from "@/services/http";
import { authEndpoints } from "@/services/http";
import type { Account, Session } from "@/libs/types";
import type {
  OtpSendRequest,
  OtpSendResponse,
  OtpVerifyRequest,
  PinRequest,
  PinSetRequest,
  SignOutRequest,
} from "@/libs/utils/authUtils/auth.types";

export function sendOtp(body: OtpSendRequest) {
  return request<OtpSendResponse>(authEndpoints.sendOtp, { method: "POST", body });
}

export function verifyOtp(body: OtpVerifyRequest) {
  return request<Session>(authEndpoints.verifyOtp, { method: "POST", body });
}

export function pinLogin(body: PinRequest) {
  return request<Session>(authEndpoints.pin, { method: "POST", body });
}

export function setPin(body: PinSetRequest) {
  return request<Account>(authEndpoints.setPin, { method: "POST", body });
}

export function signOut(body: SignOutRequest) {
  return request<void>(authEndpoints.signOut, { method: "POST", body });
}
