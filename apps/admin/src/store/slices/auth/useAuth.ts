import { useSelector } from "react-redux";
import type { OtpPurpose, Right } from "@/libs/types";
import { can } from "@/libs/utils/portalAccount/portalAccount";
import { problemMessage } from "@/libs/utils/problemMessage";
import { refreshOnce } from "@/services/api";
import { useAppDispatch } from "@/store/hooks";
import { selectAuth } from "./authSelectors";
import { pinLogin, savePin, sendOtp, signOutAccount, verifyOtp } from "./authThunks";

export function useAuthState() {
  return useSelector(selectAuth);
}

/** Asks whether the signed-in person holds a right. The server checks the same map again. */
export function useCan(): (right: Right) => boolean {
  const account = useAuthState().session?.account;
  return (right) => can(account, right);
}

export function useAuthActions() {
  const dispatch = useAppDispatch();

  return {
    async sendCode(phone: string, purpose: OtpPurpose) {
      try {
        const request = sendOtp({ phone, purpose });
        const sent = await dispatch(request).unwrap();
        return { mode: sent.mode, error: null as string | null };
      } catch (error) {
        return { mode: null, error: problemMessage(error, "Could not send OTP") };
      }
    },
    async verifyCode(phone: string, code: string, purpose: OtpPurpose) {
      try {
        await dispatch(verifyOtp({ phone, code, purpose })).unwrap();
        return null;
      } catch (error) {
        return problemMessage(error, "Could not sign in");
      }
    },
    async signInWithPin(phone: string, pin: string) {
      try {
        await dispatch(pinLogin({ phone, pin })).unwrap();
        return null;
      } catch (error) {
        return problemMessage(error, "Could not sign in");
      }
    },
    async savePin(pin: string) {
      try {
        await dispatch(savePin(pin)).unwrap();
        return null;
      } catch (error) {
        return problemMessage(error, "Could not save PIN");
      }
    },
    /** Gets a new session, and with it the rights that the account holds now. */
    async reloadAccount() {
      await refreshOnce();
    },
    async signOut() {
      await dispatch(signOutAccount());
    },
  };
}
