export const ACCOUNT_TYPE = "clinic";

export type ClinicRole = "owner" | "staff";

export type Account = {
  id: string;
  accountType: string;
  phone: string;
  displayName: string | null;
  clinicId: string | null;
  clinicRole: ClinicRole | null;
  verificationStatus: string | null;
  pinSetupRequired: boolean;
  disabled?: boolean;
};

export type Session = {
  accessToken: string;
  refreshToken: string;
  expiresIn: number;
  account: Account;
};

export type OtpPurpose = "login" | "signup" | "pin_reset";

const SESSION_KEY = "doctorconsole.session";

export function apiBase(): string {
  const env = import.meta.env;
  if (env?.DEV) return "";
  const configured = env?.VITE_API_BASE_URL;
  return typeof configured === "string" ? configured.replace(/\/$/, "") : "";
}

export function roleMismatch(
  account: Account,
  expected: ClinicRole,
): string | null {
  if (account.accountType !== ACCOUNT_TYPE) {
    return "This number is not a clinic account.";
  }
  if (account.clinicRole === expected) return null;
  if (account.clinicRole === "owner") {
    return "This number is a clinic owner. Choose Clinic owner to sign in.";
  }
  if (account.clinicRole === "staff") {
    return "This number is a staff account. Choose Staff to sign in.";
  }
  return "This number is not a clinic account.";
}

export function homePath(
  account: Account,
  pinReset: boolean,
): "/pin" | "/home" {
  if (account.pinSetupRequired || pinReset) return "/pin";
  return "/home";
}

export function roleLabel(role: string | null | undefined): string {
  if (role === "owner") return "Clinic owner";
  if (role === "staff") return "Clinic staff";
  return "Clinic";
}

export function readSession(): Session | null {
  const raw = sessionStorage.getItem(SESSION_KEY);
  if (!raw) return null;
  try {
    const parsed: unknown = JSON.parse(raw);
    if (!isSession(parsed)) return null;
    return parsed;
  } catch {
    return null;
  }
}

export function writeSession(session: Session) {
  sessionStorage.setItem(SESSION_KEY, JSON.stringify(session));
}

export function clearSession() {
  sessionStorage.removeItem(SESSION_KEY);
}

function isSession(value: unknown): value is Session {
  if (!value || typeof value !== "object") return false;
  const session = value as {
    accessToken?: unknown;
    refreshToken?: unknown;
    account?: unknown;
  };
  return (
    typeof session.accessToken === "string" &&
    typeof session.refreshToken === "string" &&
    !!session.account &&
    typeof session.account === "object"
  );
}

export async function problemMessage(
  response: Response,
  fallback: string,
): Promise<string> {
  try {
    const body = (await response.json()) as { detail?: unknown };
    if (typeof body.detail === "string" && body.detail.length > 0)
      return body.detail;
  } catch {
    // The body was not a problem document.
  }
  return fallback;
}

export async function postJson<T>(
  path: string,
  body: unknown,
  token?: string,
): Promise<T> {
  const headers: Record<string, string> = {
    "content-type": "application/json",
  };
  if (token) headers.authorization = `Bearer ${token}`;
  const response = await fetch(`${apiBase()}${path}`, {
    method: "POST",
    headers,
    body: JSON.stringify(body),
  });
  if (!response.ok)
    throw new Error(await problemMessage(response, "Request failed"));
  if (response.status === 204) return undefined as T;
  return (await response.json()) as T;
}
