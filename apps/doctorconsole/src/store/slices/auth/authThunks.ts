import { createAsyncThunk } from "@reduxjs/toolkit";
import type {
  OtpChallenge,
  Session,
  SignupRequest,
  VerifyRequest,
} from "@/services/auth/authTypes";
import * as authService from "@/services/auth";
import { faultText } from "@/services/http";
import type { AuthState } from "./authTypes";

type RejectConfig = { rejectValue: string };
type StatefulConfig = RejectConfig & { state: { auth: AuthState } };

export const sendSignupOtp = createAsyncThunk<OtpChallenge, SignupRequest, RejectConfig>(
  "auth/sendSignupOtp",
  async (input, { rejectWithValue }) => {
    try {
      return await authService.sendSignupOtp(input);
    } catch (error) {
      return rejectWithValue(faultText(error));
    }
  },
);

export const sendLoginOtp = createAsyncThunk<OtpChallenge, string, RejectConfig>(
  "auth/sendLoginOtp",
  async (phone, { rejectWithValue }) => {
    try {
      return await authService.sendLoginOtp(phone);
    } catch (error) {
      return rejectWithValue(faultText(error));
    }
  },
);

export const verifyOtp = createAsyncThunk<Session, VerifyRequest, RejectConfig>(
  "auth/verifyOtp",
  async (input, { rejectWithValue }) => {
    try {
      return await authService.verifyOtp(input);
    } catch (error) {
      return rejectWithValue(faultText(error));
    }
  },
);

export const loginWithPin = createAsyncThunk<Session, { phone: string; pin: string }, RejectConfig>(
  "auth/loginWithPin",
  async (input, { rejectWithValue }) => {
    try {
      return await authService.loginWithPin(input.phone, input.pin);
    } catch (error) {
      return rejectWithValue(faultText(error));
    }
  },
);

export const setPin = createAsyncThunk<Session, string, StatefulConfig>(
  "auth/setPin",
  async (pin, { getState, rejectWithValue }) => {
    const session = getState().auth.session;
    if (!session) {
      return rejectWithValue("Sign in again. This session was not accepted.");
    }
    try {
      return await authService.setPin(pin, session);
    } catch (error) {
      return rejectWithValue(faultText(error));
    }
  },
);

export const signOut = createAsyncThunk<void, void, StatefulConfig>(
  "auth/signOut",
  async (_unused, { getState, rejectWithValue }) => {
    try {
      await authService.signOut(getState().auth.session);
    } catch (error) {
      return rejectWithValue(faultText(error));
    }
  },
);
