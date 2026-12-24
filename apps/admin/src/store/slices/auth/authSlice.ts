import { createSlice, type PayloadAction } from "@reduxjs/toolkit";
import { AUTH_SESSION_CLEARED, AUTH_SESSION_STARTED } from "@/libs/constants";
import { idle, markFailed, markPending } from "@/libs/types/asyncState";
import type { Session } from "@/libs/types";
import { bindAsync } from "@/store/bindAsync";
import { authInitialState, type AuthState } from "./authTypes";
import { pinLogin, savePin, sendOtp, signOutAccount, verifyOtp } from "./authThunks";

const authSlice = createSlice({
  name: "auth",
  initialState: authInitialState,
  reducers: {
    sessionStarted(state, action: PayloadAction<{ session: Session; pinReset: boolean }>) {
      state.session = action.payload.session;
      state.pinReset = action.payload.pinReset;
    },
    pinSaved(state) {
      state.pinReset = false;
      if (state.session) state.session.account.pinSetupRequired = false;
    },
    emailConfirmed(state) {
      if (state.session) state.session.account.emailConfirmed = true;
    },
    /** The payload is true when the server could not be told. */
    sessionCleared(state, action: PayloadAction<boolean | undefined>) {
      state.session = null;
      state.pinReset = false;
      state.otp = idle();
      state.pin = idle();
      state.setPin = idle();
      state.signOut = idle();
      state.signOutUnheard = action.payload ?? false;
    },
  },
  extraReducers: (builder) => {
    bindAsync(builder, sendOtp, (state) => state.otp, "Could not send OTP");
    builder
      .addCase(verifyOtp.pending, (state) => {
        markPending(state.otp);
      })
      .addCase(verifyOtp.fulfilled, (state) => {
        state.otp.status = "succeeded";
        state.otp.error = null;
      })
      .addCase(verifyOtp.rejected, (state, action) => {
        markFailed(
          state.otp,
          typeof action.payload === "string" ? action.payload : "Could not sign in",
        );
      });
    bindAsync(builder, pinLogin, (state) => state.pin, "Could not sign in");
    bindAsync(builder, savePin, (state) => state.setPin, "Could not save PIN");
    bindAsync(builder, signOutAccount, (state) => state.signOut, "Could not sign out");
  },
});

type AuthActionName = "sessionStarted" | "sessionCleared";

function expectAuthAction<Name extends AuthActionName>(_name: Name, type: `auth/${Name}`) {
  return type;
}

void expectAuthAction("sessionStarted", AUTH_SESSION_STARTED);
void expectAuthAction("sessionCleared", AUTH_SESSION_CLEARED);

export const { sessionStarted, pinSaved, emailConfirmed, sessionCleared } = authSlice.actions;
export const authReducer = authSlice.reducer;
export type { AuthState };
