import { createAsyncThunk } from "@reduxjs/toolkit";
import { AUTH_SESSION_CLEARED, AUTH_SESSION_STARTED } from "@/libs/constants";
import { problemMessage } from "@/libs/utils/problemMessage";
import type { OtpPurpose } from "@/libs/types";
import { authService } from "@/services/auth";
import type { AuthState } from "./authTypes";

type Tree = { auth: AuthState };

export const sendOtp = createAsyncThunk<
  Awaited<ReturnType<typeof authService.sendOtp>>,
  { phone: string; purpose: OtpPurpose },
  { rejectValue: string }
>("auth/sendOtp", async (body, { rejectWithValue }) => {
  try {
    return await authService.sendOtp({
      phone: body.phone,
      accountType: "platform",
      purpose: body.purpose,
    });
  } catch (error) {
    return rejectWithValue(problemMessage(error, "Could not send OTP"));
  }
});

export const verifyOtp = createAsyncThunk<
  Awaited<ReturnType<typeof authService.verifyOtp>>,
  { phone: string; code: string; purpose: OtpPurpose },
  { rejectValue: string }
>("auth/verifyOtp", async (body, { dispatch, rejectWithValue }) => {
  try {
    const session = await authService.verifyOtp({
      phone: body.phone,
      accountType: "platform",
      purpose: body.purpose,
      code: body.code,
    });
    dispatch({
      type: AUTH_SESSION_STARTED,
      payload: { session, pinReset: body.purpose === "pin_reset" },
    });
    return session;
  } catch (error) {
    return rejectWithValue(problemMessage(error, "Could not sign in"));
  }
});

export const pinLogin = createAsyncThunk<
  Awaited<ReturnType<typeof authService.pinLogin>>,
  { phone: string; pin: string },
  { rejectValue: string }
>("auth/pinLogin", async (body, { dispatch, rejectWithValue }) => {
  try {
    const session = await authService.pinLogin({
      phone: body.phone,
      accountType: "platform",
      pin: body.pin,
    });
    dispatch({ type: AUTH_SESSION_STARTED, payload: { session, pinReset: false } });
    return session;
  } catch (error) {
    return rejectWithValue(problemMessage(error, "Could not sign in"));
  }
});

export const savePin = createAsyncThunk<
  Awaited<ReturnType<typeof authService.setPin>>,
  string,
  { rejectValue: string }
>("auth/savePin", async (pin, { dispatch, getState, rejectWithValue }) => {
  try {
    // Without the token the server also signs this session out.
    const refreshToken = (getState() as Tree).auth.session?.refreshToken;
    const account = await authService.setPin({ pin, refreshToken });
    dispatch({ type: "auth/pinSaved" });
    return account;
  } catch (error) {
    return rejectWithValue(problemMessage(error, "Could not save PIN"));
  }
});

export const signOutAccount = createAsyncThunk<null, void>(
  "auth/signOut",
  async (_, { dispatch, getState }) => {
    const refreshToken = (getState() as Tree).auth.session?.refreshToken;
    if (refreshToken) {
      try {
        await authService.signOut({ refreshToken });
      } catch {
        // A failed revoke still ends the local session.
      }
    }
    dispatch({ type: AUTH_SESSION_CLEARED });
    return null;
  },
);
