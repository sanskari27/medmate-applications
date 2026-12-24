/** The email address for alerts of the signed-in person. */
export type AlertEmail = {
  /** The confirmed address. It gets the alerts until a new one is confirmed. */
  email: string | null;
  /** An address that waits for its code. */
  waiting: { email: string; expiresAt: string } | null;
  /** The address that an admin typed when adding this person. It is not confirmed. */
  proposed?: string | null;
};

/** The recovery codes of the signed-in admin. Never the codes themselves. */
export type RecoveryStatus = { left: number; createdAt: string | null };
