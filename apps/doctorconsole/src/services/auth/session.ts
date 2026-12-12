import type { Session } from "./authTypes";

// Separate from authService so HTTP refresh can save a session without an import cycle.
const SESSION_KEY = "doctorconsole.session";

function browserSession(): Storage | null {
  if (typeof sessionStorage === "undefined") return null;
  return sessionStorage;
}

export function isSession(value: unknown): value is Session {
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

export function readSession(): Session | null {
  const raw = browserSession()?.getItem(SESSION_KEY);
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
  browserSession()?.setItem(SESSION_KEY, JSON.stringify(session));
}

export function clearSession() {
  browserSession()?.removeItem(SESSION_KEY);
}
