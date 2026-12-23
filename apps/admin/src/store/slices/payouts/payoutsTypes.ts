import { idle, type AsyncState } from "@/libs/types/asyncState";
import type { PaidPayouts, PayoutPage, PayoutQuery } from "@/libs/types/payouts";
import type { OwnerSummary } from "@/libs/types/pharmacy";

export type PayoutsState = {
  list: AsyncState<PayoutPage>;
  listArgs: PayoutQuery | null;
  shops: AsyncState<OwnerSummary[]>;
  pay: AsyncState<PaidPayouts>;
  csv: AsyncState<string>;
};

export const payoutsInitialState: PayoutsState = {
  list: idle(),
  listArgs: null,
  shops: idle(),
  pay: idle(),
  csv: idle(),
};
