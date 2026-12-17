import { isValidMobile } from "@/libs/utils/phoneUtils";

export type HospitalRow = {
  id: string;
  name: string;
  phone: string;
  contactName: string;
  outstanding: string;
};

export type HospitalTxn = {
  kind: "sale" | "return" | "repayment";
  number: string;
  billNumber: string | null;
  amount: string;
  mode: string | null;
  note: string | null;
  at: string;
};

export type HospitalDetail = {
  hospital: HospitalRow;
  transactions: HospitalTxn[];
};

export type HospitalList = {
  hospitals: HospitalRow[];
};

export type HospitalDraft = {
  name: string;
  phone: string;
  contactName: string;
};

export function canOpenHospitals(
  role: string | null | undefined,
  permissions: string[] | undefined,
) {
  return role === "owner" || (permissions ?? []).includes("hospitals:read");
}

export function canUpdateHospitals(
  role: string | null | undefined,
  permissions: string[] | undefined,
) {
  return role === "owner" || (permissions ?? []).includes("hospitals:update");
}

export function canCreateHospitals(
  role: string | null | undefined,
  permissions: string[] | undefined,
) {
  return role === "owner" || (permissions ?? []).includes("hospitals:create");
}

export function hospitalDraftProblem(draft: HospitalDraft): string | null {
  if (!draft.name.trim()) return "Name is required";
  if (!isValidMobile(draft.phone)) return "Enter a 10-digit phone";
  return null;
}
