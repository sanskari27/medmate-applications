export type Role = "master" | "admin" | "reception" | "nurse" | "lab" | "accounts" | null;

export type Account = {
  id: string;
  accountType: "admin" | "user";
  role: Role;
  phone: string;
  email: string;
  displayName: string;
  masterId: string | null;
  pinConfigured: boolean;
};

export type Session = {
  accessToken: string;
  tokenType: "Bearer";
  expiresIn: number;
  refreshToken: string;
  refreshExpiresIn: number;
  account: Account;
};

export type OtpChallenge = {
  phone: string;
  purpose: "signup" | "login";
  expiresIn: number;
  pinConfigured: boolean;
};

export type SignupRequest = {
  displayName: string;
  email: string;
  phone: string;
};

export type VerifyRequest = {
  phone: string;
  code: string;
  purpose: "signup" | "login";
};
