import type { Lead, LeadPage } from "@/libs/utils/leads/model";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import type { LeadQuery } from "@/services/leads";
export type LeadsState = {
  list: AsyncState<LeadPage>;
  listArgs: LeadQuery | null;
  detail: AsyncState<{ lead: Lead }>;
  mark: AsyncState<{ lead: Lead }>;
};
export const leadsInitialState: LeadsState = {
  list: idle(),
  listArgs: null,
  detail: idle(),
  mark: idle(),
};
