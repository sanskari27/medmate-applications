import { useDispatch, useSelector } from "react-redux";
import { ACCOUNT_TYPE } from "@/libs/constants";
import { roleMismatch } from "@/libs/utils/authUtils/accountRole";
import { problemMessage } from "@/libs/utils/problemMessage";
import type { OtpPurpose, PharmacyPortalRole } from "@/libs/types";
import type { AppDispatch } from "@/store/store";
import { pinSaved, sessionCleared, sessionStarted, type AuthState } from "../authSlice";
import { selectAuth } from "../authSelectors";
import { pinLogin, sendOtp, setPin, signOutRequest, verifyOtp } from "../authThunks";

export function useAuthState(): AuthState {
  return useSelector(selectAuth);
}

export function useAuthActions() {
  const dispatch = useDispatch<AppDispatch>();
  const session = useAuthState().session;

  return {
    async sendCode(phone: string, purpose: OtpPurpose) {
      try {
        const sent = await dispatch(
          sendOtp({ phone, accountType: ACCOUNT_TYPE, purpose }),
        ).unwrap();
        return { mode: sent.mode, error: null };
      } catch (error) {
        return { mode: null, error: problemMessage(error, "Could not send OTP") };
      }
    },
    async verifyCode(
      phone: string,
      code: string,
      purpose: OtpPurpose,
      expectedRole: PharmacyPortalRole,
    ) {
      try {
        const next = await dispatch(
          verifyOtp({ phone, accountType: ACCOUNT_TYPE, purpose, code }),
        ).unwrap();
        const mismatch = roleMismatch(next.account, expectedRole);
        if (mismatch) {
          try {
            await dispatch(signOutRequest({ refreshToken: next.refreshToken })).unwrap();
          } catch {
            // The local session is not stored when the role does not match.
          }
          return mismatch;
        }
        dispatch(sessionStarted({ session: next, pinReset: purpose === "pin_reset" }));
        return null;
      } catch (error) {
        return problemMessage(error, "Could not sign in");
      }
    },
    async signInWithPin(phone: string, pin: string, expectedRole: PharmacyPortalRole) {
      try {
        const next = await dispatch(pinLogin({ phone, accountType: ACCOUNT_TYPE, pin })).unwrap();
        const mismatch = roleMismatch(next.account, expectedRole);
        if (mismatch) {
          try {
            await dispatch(signOutRequest({ refreshToken: next.refreshToken })).unwrap();
          } catch {
            // The local session is not stored when the role does not match.
          }
          return mismatch;
        }
        dispatch(sessionStarted({ session: next, pinReset: false }));
        return null;
      } catch (error) {
        return problemMessage(error, "Could not sign in");
      }
    },
    async savePin(pin: string) {
      try {
        const account = await dispatch(
          setPin({ pin, refreshToken: session?.refreshToken }),
        ).unwrap();
        dispatch(pinSaved(account));
        return null;
      } catch (error) {
        return problemMessage(error, "Could not save PIN");
      }
    },
    async signOut() {
      const refreshToken = session?.refreshToken;
      if (refreshToken) {
        try {
          await dispatch(signOutRequest({ refreshToken })).unwrap();
        } catch {
          // A failed revoke still ends the local session.
        }
      }
      dispatch(sessionCleared());
    },
  };
}
