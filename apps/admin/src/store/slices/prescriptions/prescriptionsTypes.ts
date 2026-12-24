import type { PrescriptionDetail } from "@/libs/types/prescriptions";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import type { PrescriptionPage } from "@/services/prescriptions";

export type PrescriptionsState = {
  list: AsyncState<PrescriptionPage>;
  detail: AsyncState<PrescriptionDetail>;
  decide: AsyncState<PrescriptionDetail>;
};
export const prescriptionsInitialState: PrescriptionsState = {
  list: idle(),
  detail: idle(),
  decide: idle(),
};
