import type { OwnerDetail, PharmacyFleet, PharmacyInsights } from "@/libs/types/pharmacy";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import type { OwnerList } from "@/services/pharmacies";

export type PharmaciesState = {
  list: AsyncState<OwnerList>;
  listArgs: { page: number; size: number } | null;
  detail: AsyncState<OwnerDetail>;
  fleet: AsyncState<PharmacyFleet>;
  insights: AsyncState<PharmacyInsights>;
  block: AsyncState<OwnerDetail>;
};

export const pharmaciesInitialState: PharmaciesState = {
  list: idle(),
  listArgs: null,
  detail: idle(),
  fleet: idle(),
  insights: idle(),
  block: idle(),
};
