import { createAsyncThunk } from "@reduxjs/toolkit";
import type {
  OtpSendRequest,
  OtpVerifyRequest,
  PinRequest,
  PinSetRequest,
  SignOutRequest,
} from "@/libs/utils/authUtils/auth.types";
import { AUTH_SESSION_CLEARED } from "@/libs/constants";
import { RequestError } from "@/services/http";
import { attempt } from "@/store/attempt";
import {
  pinLogin as pinLoginRequest,
  sendOtp as sendOtpRequest,
  setPin as setPinRequest,
  signOut as signOutRequestCall,
  verifyOtp as verifyOtpRequest,
} from "@/services/auth/authService";
import type { ActionReducerMapBuilder } from "@reduxjs/toolkit";
import { beginTask, fail, rejectedText, succeed, succeedTask } from "@/libs/types/asyncState";
import type { AuthState } from "./authSlice";

export const sendOtp = createAsyncThunk(
  "auth/sendOtp",
  (body: OtpSendRequest, { rejectWithValue }) =>
    attempt(() => sendOtpRequest(body), "Could not send OTP", rejectWithValue),
);

export const verifyOtp = createAsyncThunk(
  "auth/verifyOtp",
  (body: OtpVerifyRequest, { rejectWithValue }) =>
    attempt(() => verifyOtpRequest(body), "Could not sign in", rejectWithValue),
);

export const pinLogin = createAsyncThunk("auth/pinLogin", (body: PinRequest, { rejectWithValue }) =>
  attempt(() => pinLoginRequest(body), "Could not sign in", rejectWithValue),
);

export const setPin = createAsyncThunk("auth/setPin", (body: PinSetRequest, { rejectWithValue }) =>
  attempt(() => setPinRequest(body), "Could not save PIN", rejectWithValue),
);

export const signOutRequest = createAsyncThunk(
  "auth/signOut",
  (body: SignOutRequest, { rejectWithValue }) =>
    attempt(() => signOutRequestCall(body), "Could not sign out", rejectWithValue),
);

/** Ends the session of this browser, and tells the server first. */
export const signOutAccount = createAsyncThunk(
  "auth/signOutAccount",
  async (_, { dispatch, getState }) => {
    const auth = () => (getState() as { auth: AuthState }).auth;
    const refreshToken = auth().session?.refreshToken;
    let unheard = false;
    if (refreshToken) {
      try {
        await signOutRequestCall({ refreshToken });
      } catch (error) {
        // A failed revoke still ends the local session. After a 401 the server has none left.
        unheard = !(error instanceof RequestError && error.status === 401);
      }
    }
    // The session can have ended while the answer was on its way, and another one can have begun.
    // A refresh keeps this request in the state, the end of a session does not.
    if (auth().signOut.status === "loading") {
      dispatch({ type: AUTH_SESSION_CLEARED, payload: unheard });
    }
  },
);

export function bindAuth(builder: ActionReducerMapBuilder<AuthState>) {
  builder
    .addCase(sendOtp.pending, (state) => beginTask(state.otpSend))
    .addCase(sendOtp.fulfilled, (state, action) => succeed(state.otpSend, action.payload))
    .addCase(sendOtp.rejected, (state, action) =>
      fail(state.otpSend, rejectedText(action.payload, "Could not send OTP")),
    )
    .addCase(verifyOtp.pending, (state) => beginTask(state.otpVerify))
    .addCase(verifyOtp.fulfilled, (state, action) => succeed(state.otpVerify, action.payload))
    .addCase(verifyOtp.rejected, (state, action) =>
      fail(state.otpVerify, rejectedText(action.payload, "Could not sign in")),
    )
    .addCase(pinLogin.pending, (state) => beginTask(state.pinLogin))
    .addCase(pinLogin.fulfilled, (state, action) => succeed(state.pinLogin, action.payload))
    .addCase(pinLogin.rejected, (state, action) =>
      fail(state.pinLogin, rejectedText(action.payload, "Could not sign in")),
    )
    .addCase(setPin.pending, (state) => beginTask(state.setPin))
    .addCase(setPin.fulfilled, (state, action) => succeed(state.setPin, action.payload))
    .addCase(setPin.rejected, (state, action) =>
      fail(state.setPin, rejectedText(action.payload, "Could not save PIN")),
    )
    .addCase(signOutAccount.pending, (state) => beginTask(state.signOut))
    .addCase(signOutRequest.pending, (state) => beginTask(state.signOut))
    .addCase(signOutRequest.fulfilled, (state) => succeedTask(state.signOut))
    .addCase(signOutRequest.rejected, (state, action) =>
      fail(state.signOut, rejectedText(action.payload, "Could not sign out")),
    );
}
