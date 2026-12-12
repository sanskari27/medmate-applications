import type { PrescriptionSummary } from "@/libs/types/prescriptions";

export type {
  DecisionBody,
  PrescriptionDetail,
  PrescriptionStatus,
  StockedMedicine,
} from "@/libs/types/prescriptions";

export type PrescriptionPage = { uploads: PrescriptionSummary[] };
