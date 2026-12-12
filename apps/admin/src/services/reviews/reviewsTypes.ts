import type { ApplicationSummary } from "@/libs/types/reviews";

export type { ApplicationDetail, ApplicationSummary, DecisionBody } from "@/libs/types/reviews";
export type { DecisionRoute } from "@/libs/utils/reviews/reviewModel";

export type ApplicationPage = {
  applications: ApplicationSummary[];
  page: number;
  size: number;
  total: number;
};
