export const authEndpoints = {
  sendOtp: "/auth/otp/send",
  verifyOtp: "/auth/otp/verify",
  pin: "/auth/pin",
  setPin: "/auth/pin/set",
  refresh: "/auth/refresh",
  recovery: "/auth/recovery",
  signOut: "/auth/sign-out",
} as const;
