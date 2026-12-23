import type { AccountType, OtpPurpose } from "@/libs/types";

export type { Account, Session } from "@/libs/types";

export type OtpSendRequest = {
  phone: string;
  accountType: AccountType;
  purpose: OtpPurpose;
};

export type OtpSendResponse = {
  mode: "otp" | "pin";
};

export type OtpVerifyRequest = OtpSendRequest & {
  code: string;
};

export type PinRequest = {
  phone: string;
  accountType: AccountType;
  pin: string;
};

export type PinSetRequest = {
  pin: string;
  // Keeps this device signed in when the server ends the other sessions.
  refreshToken?: string;
};

export type SignOutRequest = {
  refreshToken: string;
};

export type FieldFault = {
  field: "phone" | "otp" | "pin";
  message: string;
};
