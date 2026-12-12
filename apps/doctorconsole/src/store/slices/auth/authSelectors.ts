import { createSelector } from "@reduxjs/toolkit";
import type { Session } from "@/services/auth/authTypes";
import type { AuthState } from "./authTypes";

type AuthRoot = { auth: AuthState };

export const selectSession = (state: AuthRoot): Session | null => state.auth.session;

export const selectPinConfigured = createSelector(selectSession, (session) =>
  Boolean(session?.account.pinConfigured),
);
