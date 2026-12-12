export type {
  Lead,
  LeadFilters,
  LeadPage,
  LeadStatus,
  LeadSummary,
} from "@/libs/utils/leads/model";

export type LeadQuery = {
  page: number;
  size: number;
  status?: string;
  site?: string;
  type?: string;
};
