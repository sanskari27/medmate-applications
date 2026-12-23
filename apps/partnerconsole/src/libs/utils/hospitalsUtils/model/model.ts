import { isValidGstin } from "@/libs/utils/distributorsUtils/model";

export type HospitalRow = {
  id: string;
  name: string;
  phone: string;
  contactName: string;
  gstin?: string | null;
  outstanding: string;
  advance: string;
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
  gstin: string;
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
  if (!draft.name.trim()) return "Enter the hospital's name.";
  if (!/^[6-9]\d{9}$/.test(draft.phone.replace(/\D/g, ""))) {
    return "Enter a 10-digit Indian mobile number starting with 6–9.";
  }
  if (draft.gstin.trim() && !isValidGstin(draft.gstin)) {
    return "Enter a 15-character GSTIN, or leave it blank.";
  }
  return null;
}
