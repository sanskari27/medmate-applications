import { createAsyncThunk } from "@reduxjs/toolkit";
import { AUTH_SESSION_CLEARED, AUTH_SESSION_STARTED } from "@/libs/constants";
import { problemMessage } from "@/libs/utils/problemMessage";
import type { OtpPurpose } from "@/libs/types";
import { RequestError } from "@/services/api";
import { loginAccountType } from "@/libs/utils/auth/loginAccountType";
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
      accountType: loginAccountType(window.location.hostname),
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
      accountType: loginAccountType(window.location.hostname),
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
      accountType: loginAccountType(window.location.hostname),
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
  async (_, { dispatch, getState, requestId }) => {
    const auth = () => (getState() as Tree).auth;
    const refreshToken = auth().session?.refreshToken;
    let unheard = false;
    if (refreshToken) {
      try {
        await authService.signOut({ refreshToken });
      } catch (error) {
        // A failed revoke still ends the local session. After a 401 the server has none left.
        unheard = !(error instanceof RequestError && error.status === 401);
      }
    }
    // The session can have ended while the answer was on its way, and another one can have begun.
    // A refresh keeps this request in the state, the end of a session does not.
    if (auth().signOut.requestId === requestId) {
      dispatch({ type: AUTH_SESSION_CLEARED, payload: unheard });
    }
    return null;
  },
);
