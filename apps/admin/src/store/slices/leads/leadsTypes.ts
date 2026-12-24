import type { Lead, LeadPage } from "@/libs/utils/leads/model";
import { idle, type AsyncState } from "@/libs/types/asyncState";
export type LeadsState = {
  list: AsyncState<LeadPage>;
  detail: AsyncState<{ lead: Lead }>;
  mark: AsyncState<{ lead: Lead }>;
};
export const leadsInitialState: LeadsState = {
  list: idle(),
  detail: idle(),
  mark: idle(),
};
