import type { Account, Session } from "@/libs/types";
import type { OtpSendResponse } from "@/libs/types/auth";
import { idle, type AsyncState } from "@/libs/types/asyncState";

export type AuthState = {
  session: Session | null;
  pinReset: boolean;
  otp: AsyncState<OtpSendResponse>;
  pin: AsyncState<Session>;
  setPin: AsyncState<Account>;
  signOut: AsyncState<null>;
};

export const authInitialState: AuthState = {
  session: null,
  pinReset: false,
  otp: idle(),
  pin: idle(),
  setPin: idle(),
  signOut: idle(),
};
