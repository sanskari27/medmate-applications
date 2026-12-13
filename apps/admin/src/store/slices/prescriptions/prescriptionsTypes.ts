import type { PrescriptionDetail, PrescriptionStatus } from "@/libs/types/prescriptions";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import type { PrescriptionPage } from "@/services/prescriptions";

export type PrescriptionsState = {
  list: AsyncState<PrescriptionPage>;
  listArgs: PrescriptionStatus | "all" | null;
  detail: AsyncState<PrescriptionDetail>;
  decide: AsyncState<PrescriptionDetail>;
};
export const prescriptionsInitialState: PrescriptionsState = {
  list: idle(),
  listArgs: null,
  detail: idle(),
  decide: idle(),
};
