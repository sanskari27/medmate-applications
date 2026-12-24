import { idle, type AsyncState } from "@/libs/types/asyncState";
import type { AuditDetail, AuditPage, SensitiveViewPage } from "@/libs/types/audit";

export type AuditState = {
  list: AsyncState<AuditPage>;
  detail: AsyncState<AuditDetail>;
  history: AsyncState<AuditPage>;
  views: AsyncState<SensitiveViewPage>;
};

export const auditInitialState: AuditState = {
  list: idle(),
  detail: idle(),
  history: idle(),
  views: idle(),
};
