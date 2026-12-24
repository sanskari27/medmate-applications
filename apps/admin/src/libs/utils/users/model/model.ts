import type { CodedReason } from "@/libs/types/approvals";
import type { PageQuery, Paged } from "@/libs/types/paged";
import type { Tone } from "@/libs/types/tone";
import { codeLabel } from "@/libs/utils/codeLabel";
import { displayDateTime } from "@/libs/utils/dateUtils";

export const STAFF_ROLES = ["compliance", "finance", "pharmacist", "sales", "support"] as const;

export type StaffRole = (typeof STAFF_ROLES)[number];

export type StaffState = "invited" | "active" | "suspended" | "disabled";

export type RegistrationState = "valid" | "ends_soon" | "ended";

/** One line of the staff list. The phone is masked. */
export type StaffRow = {
  id: string;
  displayName: string | null;
  phone: string;
  accountType: "admin" | "staff";
  roles: string[];
  state: StaffState;
  suspendedUntil: string | null;
  lastSignInAt: string | null;
  createdAt: string;
  createdBy: string | null;
  registration: { state: RegistrationState; validUntil: string } | null;
};

export type StaffPerson = {
  /** When a suspension would end that starts now, by the clock of the server. */
  suspendUntil: string;
  /** Null when the person who is signed in can suspend this admin now. */
  suspendAgainAt: string | null;
  person: StaffRow;
  email: string | null;
  emailConfirmed: boolean;
  work: {
    cases: { id: string; ticket: string; subject: string }[];
    sheets: { id: string; name: string }[];
  };
  /** `current` marks the device that asks. */
  devices: { name: string | null; signedInAt: string | null; current: boolean }[];
  suspension: {
    byId: string;
    by: string | null;
    at: string;
    until: string;
    reason: string;
    note: string | null;
  } | null;
  /** A waiting request to remove this admin. */
  removalId: string | null;
  /** A waiting request to enable this admin. */
  enableId: string | null;
  registration: {
    number: string;
    council: string;
    validUntil: string;
    state: RegistrationState;
    recordedAt: string;
  } | null;
  /** Only for admins. */
  recoveryCodes?: number;
};

export type StaffPage = Paged & { rows: StaffRow[] };

export type StaffQuery = PageQuery & { state: string; role: string };

export type AddPersonBody = {
  phone: string;
  displayName: string;
  email: string;
  subtypes: StaffRole[];
};

export type AddAdminBody = { phone: string; displayName: string; email: string; reason: string };

/** The reason is needed when the roles change. */
export type ChangePersonBody = {
  displayName?: string;
  subtypes?: StaffRole[];
  reason?: string;
};

/** One thing that an admin does to one account. */
export type PersonStep =
  | { kind: "change"; body: ChangePersonBody }
  | { kind: "disable" | "removal" | "suspend"; reason: CodedReason }
  | { kind: "enable" | "enableRequest" | "endSessions" | "lift"; reason: string }
  | { kind: "confirm" }
  | { kind: "registration"; body: FormData };

const ROLE_LABELS: Record<StaffRole, string> = {
  compliance: "Compliance",
  finance: "Finance",
  pharmacist: "Pharmacist",
  sales: "Sales",
  support: "Support",
};

const STATES: Record<StaffState, { label: string; tone: Tone }> = {
  invited: { label: "Invited", tone: "info" },
  active: { label: "Active", tone: "good" },
  suspended: { label: "Suspended", tone: "warn" },
  disabled: { label: "Disabled", tone: "bad" },
};

export const STATE_OPTIONS = [
  ["", "All"],
  ...Object.entries(STATES).map(([value, { label }]) => [value, label] as const),
] as const;

export const ROLE_OPTIONS = [
  ["", "All"],
  ["admin", "Admin"],
  ...Object.entries(ROLE_LABELS),
] as readonly (readonly [string, string])[];

export function isStaffRole(value: string): value is StaffRole {
  return (STAFF_ROLES as readonly string[]).includes(value);
}

export function roleLabels(subtypes: string[]): string {
  const labels = STAFF_ROLES.filter((role) => subtypes.includes(role)).map(
    (role) => ROLE_LABELS[role],
  );
  if (labels.length === 0) return "No role";
  return labels.join(", ");
}

export function roleLabel(role: StaffRole): string {
  return ROLE_LABELS[role];
}

/** "Admin" stands before the roles that an admin also holds. */
export function rolesOf(row: Pick<StaffRow, "accountType" | "roles">): string {
  if (row.accountType !== "admin") return roleLabels(row.roles);
  return row.roles.length ? `Admin, ${roleLabels(row.roles)}` : "Admin";
}

export function nameOf(row: Pick<StaffRow, "displayName">): string {
  return row.displayName || "No name";
}

export function stateView(state: StaffState): { label: string; tone: Tone } {
  return STATES[state] ?? { label: codeLabel(state), tone: "quiet" };
}

/** Nothing to say while a registration is valid for more than 30 days. */
export function registrationWarning(
  registration: StaffRow["registration"],
): { tone: "warn" | "bad"; label: string } | null {
  if (!registration || registration.state === "valid") return null;
  const day = displayDateTime(registration.validUntil);
  return registration.state === "ended"
    ? { tone: "bad", label: `Registration ended on ${day}` }
    : { tone: "warn", label: `Registration ends on ${day}` };
}
