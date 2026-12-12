import type { AsyncState } from "@/libs/types/asyncState";
import type { OtpChallenge, Session } from "@/services/auth/authTypes";

export type AuthState = {
  session: Session | null;
  sendOtp: AsyncState<OtpChallenge>;
  verify: AsyncState<Session>;
  pinLogin: AsyncState<Session>;
  setPin: AsyncState<Session>;
  signOut: AsyncState<null>;
};
