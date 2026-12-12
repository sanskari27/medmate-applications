import { request } from "../http";
import type { Account, OtpChallenge, Session, SignupRequest, VerifyRequest } from "./authTypes";
import { clearSession, readSession, writeSession } from "./session";

export { clearSession, readSession, writeSession };

export async function sendSignupOtp(input: SignupRequest): Promise<OtpChallenge> {
  const sent = await request<OtpChallenge>("/auth/signup/otp", input, null);
  return sent.value;
}

export async function sendLoginOtp(phone: string): Promise<OtpChallenge> {
  const sent = await request<OtpChallenge>("/auth/login/otp", { phone }, null);
  return sent.value;
}

export async function verifyOtp(input: VerifyRequest): Promise<Session> {
  const path = input.purpose === "signup" ? "/auth/signup/verify" : "/auth/login/verify";
  const next = await request<Session>(path, { phone: input.phone, code: input.code }, null);
  writeSession(next.value);
  return next.value;
}

export async function loginWithPin(phone: string, pin: string): Promise<Session> {
  const next = await request<Session>("/auth/login/pin", { phone, pin }, null);
  writeSession(next.value);
  return next.value;
}

export async function setPin(pin: string, session: Session): Promise<Session> {
  const saved = await request<Account>("/auth/pin", { pin }, session);
  const next = { ...(saved.session ?? session), account: saved.value };
  writeSession(next);
  return next;
}

export async function signOut(session: Session | null): Promise<void> {
  if (session) {
    await request<unknown>("/auth/sign-out", { refreshToken: session.refreshToken }, null).catch(
      () => undefined,
    );
  }
  clearSession();
}
