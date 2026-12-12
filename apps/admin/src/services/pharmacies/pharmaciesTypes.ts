import type { OwnerSummary } from "@/libs/types/pharmacy";

export type {
  BlockState,
  InsightCount,
  InsightRank,
  OwnerDetail,
  OwnerSummary,
  PharmacyFleet,
  PharmacyInsights,
} from "@/libs/types/pharmacy";

export type OwnerPage = {
  owners: OwnerSummary[];
  page: number;
  size: number;
  total: number;
};

export type OwnerList = OwnerPage | OwnerSummary[];
