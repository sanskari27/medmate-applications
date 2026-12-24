import type { Account } from "@/libs/types";
import { can } from "@/libs/utils/portalAccount/portalAccount";

export type FleetSections = {
  status: boolean;
  money: boolean;
  support: boolean;
  growth: boolean;
  compliance: boolean;
  clinical: boolean;
};

const NONE: FleetSections = {
  status: false,
  money: false,
  support: false,
  growth: false,
  compliance: false,
  clinical: false,
};

const ALL: FleetSections = {
  status: true,
  money: true,
  support: true,
  growth: true,
  compliance: true,
  clinical: true,
};

export function fleetSections(
  account: Pick<Account, "accountType" | "subtypes" | "rights">,
): FleetSections {
  if (account.accountType === "admin") return ALL;
  const subtypes = account.subtypes;
  if (subtypes.length === 0) return { ...NONE, status: true };
  return {
    status:
      subtypes.includes("finance") ||
      subtypes.includes("support") ||
      subtypes.includes("compliance"),
    money: can(account, "pharmacy-trading:read"),
    support: subtypes.includes("support"),
    growth: subtypes.includes("sales") || subtypes.includes("pharmacist"),
    compliance: subtypes.includes("compliance"),
    clinical: subtypes.includes("pharmacist"),
  };
}
