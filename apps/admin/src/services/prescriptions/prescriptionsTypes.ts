import type { Paged, StatusQuery } from "@/libs/types/paged";
import type { PrescriptionStatus, PrescriptionSummary } from "@/libs/types/prescriptions";

export type {
  DecisionBody,
  PrescriptionDetail,
  PrescriptionStatus,
  StockedMedicine,
} from "@/libs/types/prescriptions";

export type PrescriptionPage = Paged & { uploads: PrescriptionSummary[] };
export type PrescriptionQuery = StatusQuery<PrescriptionStatus>;
