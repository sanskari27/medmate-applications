import { useSelector } from "react-redux";
import type { OtpPurpose } from "@/libs/types";
import { problemMessage } from "@/libs/utils/problemMessage";
import { useAppDispatch } from "@/store/hooks";
import { selectAuth } from "./authSelectors";
import { pinLogin, savePin, sendOtp, signOutAccount, verifyOtp } from "./authThunks";

export function useAuthState() {
  return useSelector(selectAuth);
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
    async signOut() {
      await dispatch(signOutAccount());
    },
  };
}
