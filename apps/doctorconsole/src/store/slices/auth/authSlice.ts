import { createSlice } from "@reduxjs/toolkit";
import { idleState, type AsyncState } from "@/libs/types/asyncState";
import type { OtpChallenge, Session } from "@/services/auth/authTypes";
import type { AuthState } from "./authTypes";
import {
  loginWithPin,
  sendLoginOtp,
  sendSignupOtp,
  setPin,
  signOut,
  verifyOtp,
} from "./authThunks";

const UNREADABLE = "Could not reach the clinic server. Check your connection and try again.";

export function initialAuthState(session: Session | null = null): AuthState {
  return {
    session,
    sendOtp: idleState<OtpChallenge>(),
    verify: idleState<Session>(),
    pinLogin: idleState<Session>(),
    setPin: idleState<Session>(),
    signOut: idleState<null>(),
  };
}

function onPending<T>(slot: AsyncState<T>) {
  slot.data = null;
  slot.status = "loading";
  slot.error = null;
}

function onSuccess<T>(slot: AsyncState<T>, data: T) {
  slot.data = data;
  slot.status = "succeeded";
  slot.error = null;
}

function onFailure<T>(slot: AsyncState<T>, payload: unknown) {
  slot.data = null;
  slot.status = "failed";
  slot.error = typeof payload === "string" && payload.trim().length > 0 ? payload : UNREADABLE;
}

const authSlice = createSlice({
  name: "auth",
  initialState: initialAuthState(),
  reducers: {
    clearErrors(state) {
      state.sendOtp.error = null;
      state.verify.error = null;
      state.pinLogin.error = null;
      state.setPin.error = null;
      state.signOut.error = null;
    },
  },
  extraReducers: (builder) => {
    builder
      .addCase(sendSignupOtp.pending, (state) => onPending(state.sendOtp))
      .addCase(sendSignupOtp.fulfilled, (state, action) => onSuccess(state.sendOtp, action.payload))
      .addCase(sendSignupOtp.rejected, (state, action) => onFailure(state.sendOtp, action.payload))
      .addCase(sendLoginOtp.pending, (state) => onPending(state.sendOtp))
      .addCase(sendLoginOtp.fulfilled, (state, action) => onSuccess(state.sendOtp, action.payload))
      .addCase(sendLoginOtp.rejected, (state, action) => onFailure(state.sendOtp, action.payload))
      .addCase(verifyOtp.pending, (state) => onPending(state.verify))
      .addCase(verifyOtp.fulfilled, (state, action) => {
        onSuccess(state.verify, action.payload);
        state.session = action.payload;
      })
      .addCase(verifyOtp.rejected, (state, action) => onFailure(state.verify, action.payload))
      .addCase(loginWithPin.pending, (state) => onPending(state.pinLogin))
      .addCase(loginWithPin.fulfilled, (state, action) => {
        onSuccess(state.pinLogin, action.payload);
        state.session = action.payload;
      })
      .addCase(loginWithPin.rejected, (state, action) => onFailure(state.pinLogin, action.payload))
      .addCase(setPin.pending, (state) => onPending(state.setPin))
      .addCase(setPin.fulfilled, (state, action) => {
        onSuccess(state.setPin, action.payload);
        state.session = action.payload;
      })
      .addCase(setPin.rejected, (state, action) => onFailure(state.setPin, action.payload))
      .addCase(signOut.pending, (state) => onPending(state.signOut))
      .addCase(signOut.fulfilled, (state) => {
        onSuccess(state.signOut, null);
        state.session = null;
      })
      .addCase(signOut.rejected, (state, action) => onFailure(state.signOut, action.payload));
  },
});

export const authReducer = authSlice.reducer;
export const { clearErrors } = authSlice.actions;
