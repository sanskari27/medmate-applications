import { createSelector } from "@reduxjs/toolkit";
import type { AuthState } from "./authSlice";

export function selectAuth(state: { auth: AuthState }): AuthState {
  return state.auth;
}

export function selectSession(state: { auth: AuthState }) {
  return state.auth.session;
}

/** Owner accounts can read doctors; staff need the doctors:read permission. */
export const selectCanReadDoctors = createSelector(selectSession, (session) => {
  return (
    session?.account.pharmacyRole === "owner" ||
    (session?.account.permissions ?? []).includes("doctors:read")
  );
});

export function selectOtpSend(state: { auth: AuthState }) {
  return state.auth.otpSend;
}

export function selectOtpVerify(state: { auth: AuthState }) {
  return state.auth.otpVerify;
}

export function selectPinLogin(state: { auth: AuthState }) {
  return state.auth.pinLogin;
}

export function selectSetPin(state: { auth: AuthState }) {
  return state.auth.setPin;
}

export function selectSignOut(state: { auth: AuthState }) {
  return state.auth.signOut;
}
