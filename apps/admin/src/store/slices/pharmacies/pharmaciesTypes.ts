import type { OwnerDetail, PharmacyFleet, PharmacyInsights } from "@/libs/types/pharmacy";
import { idle, type AsyncState } from "@/libs/types/asyncState";
import type { OwnerPage } from "@/services/pharmacies";

export type PharmaciesState = {
  list: AsyncState<OwnerPage>;
  detail: AsyncState<OwnerDetail>;
  fleet: AsyncState<PharmacyFleet>;
  insights: AsyncState<PharmacyInsights>;
  block: AsyncState<OwnerDetail>;
};

export const pharmaciesInitialState: PharmaciesState = {
  list: idle(),
  detail: idle(),
  fleet: idle(),
  insights: idle(),
  block: idle(),
};
