import type { Account, Right } from "@/libs/types";

const STAFF_ROLES = ["compliance", "finance", "pharmacist", "sales", "support"] as const;

const ROLE_LABELS: Record<(typeof STAFF_ROLES)[number], string> = {
  compliance: "Compliance",
  finance: "Finance",
  pharmacist: "Pharmacist",
  sales: "Sales",
  support: "Support",
};

function isStaffRole(value: string): value is (typeof STAFF_ROLES)[number] {
  return (STAFF_ROLES as readonly string[]).includes(value);
}

export function can(account: Pick<Account, "rights"> | null | undefined, right: Right): boolean {
  return account?.rights?.includes(right) ?? false;
}

export function canUseAdminPortal(account: Account): boolean {
  if (account.accountType === "admin") return true;
  return (
    account.accountType === "staff" && account.subtypes.some((subtype) => isStaffRole(subtype))
  );
}

/** Role line for the signed-in account. Several staff roles stay in a fixed order. */
export function accountRoleLabel(account: Account): string {
  if (account.accountType === "admin") return "Platform admin";
  const labels = STAFF_ROLES.filter((role) => account.subtypes.includes(role)).map(
    (role) => ROLE_LABELS[role],
  );
  if (labels.length === 0) return "Staff";
  return labels.join(", ");
}
