import { request } from "@/services/api";
import type {
  OtpSendRequest,
  OtpSendResponse,
  OtpVerifyRequest,
  PinRequest,
  PinSetRequest,
  SignOutRequest,
} from "@/libs/types/auth";
import type { Account, Session } from "@/libs/types";
import { authEndpoints } from "@/services/api";

export const authService = {
  sendOtp(body: OtpSendRequest) {
    return request<OtpSendResponse>(authEndpoints.sendOtp, { method: "POST", body });
  },
  verifyOtp(body: OtpVerifyRequest) {
    return request<Session>(authEndpoints.verifyOtp, { method: "POST", body });
  },
  /** A recovery code in place of the SMS code, for an admin. */
  recovery(body: { phone: string; code: string }) {
    return request<Session>(authEndpoints.recovery, { method: "POST", body });
  },
  pinLogin(body: PinRequest) {
    return request<Session>(authEndpoints.pin, { method: "POST", body });
  },
  setPin(body: PinSetRequest) {
    return request<Account>(authEndpoints.setPin, { method: "POST", body });
  },
  signOut(body: SignOutRequest) {
    return request<void>(authEndpoints.signOut, { method: "POST", body });
  },
};
