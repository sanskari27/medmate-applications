import { createSlice, type PayloadAction } from "@reduxjs/toolkit";
import type { Account, Session, VerificationStatus } from "@/libs/types";
import type { OtpSendResponse } from "@/libs/utils/authUtils/auth.types";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import { bindAuth } from "./authThunks";

export type AuthState = {
  session: Session | null;
  pinReset: boolean;
  otpSend: AsyncState<OtpSendResponse>;
  otpVerify: AsyncState<Session>;
  pinLogin: AsyncState<Session>;
  setPin: AsyncState<Account>;
  signOut: AsyncState<null>;
  /** The browser is signed out, but the server was not told. The sign-in page says so. */
  signOutUnheard: boolean;
};

export const initialAuthState: AuthState = {
  session: null,
  pinReset: false,
  otpSend: idle(),
  otpVerify: idle(),
  pinLogin: idle(),
  setPin: idle(),
  signOut: idle(),
  signOutUnheard: false,
};

const authSlice = createSlice({
  name: "auth",
  initialState: initialAuthState,
  reducers: {
    sessionStarted(state, action: PayloadAction<{ session: Session; pinReset: boolean }>) {
      state.session = action.payload.session;
      state.pinReset = action.payload.pinReset;
    },
    pinSaved(state, action: PayloadAction<Account>) {
      state.pinReset = false;
      if (state.session) state.session.account = action.payload;
    },
    /** The payload is true when the server could not be told. */
    sessionCleared(state, action: PayloadAction<boolean | undefined>) {
      state.session = null;
      state.pinReset = false;
      state.signOut = idle();
      state.signOutUnheard = action.payload ?? false;
    },
    applicationSubmitted(
      state,
      action: PayloadAction<{
        status: VerificationStatus;
        rejection: Account["rejection"];
        pinSetupRequired: boolean;
        displayName: string | null;
      }>,
    ) {
      if (!state.session) return;
      state.session.account.verificationStatus = action.payload.status;
      state.session.account.rejection = action.payload.rejection;
      state.session.account.pinSetupRequired = action.payload.pinSetupRequired;
      if (action.payload.displayName) {
        state.session.account.displayName = action.payload.displayName;
      }
    },
  },
  extraReducers: (builder) => {
    bindAuth(builder);
  },
});

export const { sessionStarted, pinSaved, sessionCleared, applicationSubmitted } = authSlice.actions;
export const authReducer = authSlice.reducer;
