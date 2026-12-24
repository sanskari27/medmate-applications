import type { AlertEmail, RecoveryStatus } from "@/libs/types/account";
import { request } from "@/services/api";

export const accountService = {
  email() {
    return request<AlertEmail>("/staff/me/email");
  },
  /** Sends a code to the address. */
  sendCode(email: string) {
    return request<AlertEmail>("/staff/me/email", { method: "POST", body: { email } });
  },
  confirm(code: string) {
    return request<AlertEmail>("/staff/me/email/confirm", { method: "POST", body: { code } });
  },
  recoveryStatus() {
    return request<RecoveryStatus>("/staff/me/recovery-codes");
  },
  /** Ends the old codes. The new ones are shown once: never put them in the store. */
  createRecoveryCodes() {
    return request<{ codes: string[] }>("/staff/me/recovery-codes", { method: "POST" });
  },
};
